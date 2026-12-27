package es.dashgaming.ecollamada;

import android.Manifest;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.StatFs;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Motor de grabación: AudioRecord (PCM 16 kHz mono) -> nivelación automática
 * de volumen -> AAC-LC en contenedor M4A con MediaCodec/MediaMuxer.
 * Todo son APIs del propio Android: cero dependencias externas.
 *
 * Fuente de audio: VOICE_RECOGNITION. Es la clave en Android moderno:
 *  - VOICE_CALL / VOICE_DOWNLINK exigen CAPTURE_AUDIO_OUTPUT, un permiso
 *    reservado a apps del sistema que ninguna app instalable puede obtener.
 *  - MIC / VOICE_COMMUNICATION se silencian durante una llamada para apps
 *    normales.
 *  - VOICE_RECOGNITION no se silencia si la app tiene un servicio de
 *    accesibilidad activado y su proceso está en primer plano (excepción de
 *    la política de audio de AOSP pensada para accesibilidad).
 * Lo que se captura es el micrófono: tu voz clara y la del interlocutor tal
 * como llega al micrófono (fuerte con altavoz, débil por el auricular,
 * casi nula con auriculares). La nivelación automática sube la parte floja.
 */
public final class RecordingEngine {
    private static final String TAG = "EcoLlamada";
    public static final int SAMPLE_RATE = 16000;

    public interface Listener {
        void onRecordingStateChanged();
        /** recording != null si se guardó; discarded=true si se descartó por corta. */
        void onRecordingFinished(Recording recording, boolean discarded, String error);
    }

    private static final RecordingEngine INSTANCE = new RecordingEngine();
    public static RecordingEngine get() { return INSTANCE; }
    private RecordingEngine() {}

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private volatile boolean recording;
    private volatile boolean stopRequested;
    private volatile long startedAt;
    private volatile String currentDirection = Recording.DIR_UNKNOWN;
    private volatile String currentNumber = "";
    private volatile String currentContactName = "";
    private volatile boolean currentIsCall;
    private volatile double currentLevelDb = -90.0;
    private volatile boolean currentlySilenced;
    private volatile boolean wasSilenced;
    private volatile String lastError = "";

    private Thread worker;
    private PowerManager.WakeLock wakeLock;

    public void addListener(Listener l) { if (l != null && !listeners.contains(l)) listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public boolean isRecording() { return recording; }
    public boolean isCallRecording() { return recording && currentIsCall; }
    public long startedAt() { return startedAt; }
    public String currentDirection() { return currentDirection; }
    public String currentNumber() { return currentNumber; }
    public String currentContactName() { return currentContactName; }
    public double currentLevelDb() { return currentLevelDb; }
    public boolean isCurrentlySilenced() { return currentlySilenced; }
    public String lastError() { return lastError; }

    public long elapsedMs() {
        return recording ? Math.max(0, System.currentTimeMillis() - startedAt) : 0;
    }

    /** Permite completar número/nombre cuando se conocen después de empezar. */
    public void updateCurrentMetadata(String number, String contactName, String direction) {
        if (number != null && !number.trim().isEmpty()) currentNumber = number.trim();
        if (contactName != null && !contactName.trim().isEmpty()) currentContactName = contactName.trim();
        if (direction != null && !direction.isEmpty()) currentDirection = direction;
        notifyStateChanged();
    }

    public synchronized boolean start(Context context, boolean isCall,
                                      String direction, String number, String contactName) {
        if (recording) return false;
        Context ctx = context.getApplicationContext();
        lastError = "";
        if (!Util.hasPermission(ctx, Manifest.permission.RECORD_AUDIO)) {
            lastError = "Falta el permiso de micrófono.";
            notifyFinished(null, false, lastError);
            return false;
        }
        try {
            StatFs stat = new StatFs(ctx.getFilesDir().getAbsolutePath());
            if (stat.getAvailableBytes() < 50L * 1024L * 1024L) {
                lastError = "Queda muy poco espacio libre en el móvil.";
                notifyFinished(null, false, lastError);
                return false;
            }
        } catch (Exception ignored) {
        }

        currentIsCall = isCall;
        currentDirection = direction == null ? Recording.DIR_UNKNOWN : direction;
        currentNumber = number == null ? "" : number.trim();
        currentContactName = contactName == null ? "" : contactName.trim();
        startedAt = System.currentTimeMillis();
        stopRequested = false;
        wasSilenced = false;
        currentlySilenced = false;
        currentLevelDb = -90.0;
        recording = true;

        acquireWakeLock(ctx);
        final Prefs prefs = new Prefs(ctx);
        worker = new Thread(new Runnable() {
            @Override public void run() {
                runRecording(ctx, prefs);
            }
        }, "ecollamada-recorder");
        worker.start();
        notifyStateChanged();
        return true;
    }

    public void stop() {
        if (!recording) return;
        stopRequested = true;
    }

    private void acquireWakeLock(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EcoLlamada:grabando");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(4L * 60L * 60L * 1000L); // máximo 4 h por seguridad
        } catch (Exception ignored) {
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) {
        }
        wakeLock = null;
    }

    private void runRecording(final Context ctx, Prefs prefs) {
        RecordingStore store = RecordingStore.get(ctx);
        long start = startedAt;
        File folder = store.folderForDate(start);
        String baseName = RecordingStore.autoBaseName(
                start, currentDirection, currentContactName, currentNumber);
        File finalFile = Util.uniqueFile(folder, baseName, "m4a");
        // Se escribe a .part y se renombra al terminar: un .m4a presente
        // siempre es una grabación cerrada correctamente.
        File partFile = new File(finalFile.getAbsolutePath() + ".part");

        AudioRecord audioRecord = null;
        MediaCodec codec = null;
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        int trackIndex = -1;
        double peak = 0.0;
        long totalSamples = 0;
        String error = null;

        try {
            int minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBuffer <= 0) throw new IOException("El micrófono no admite 16 kHz mono.");
            int bufferBytes = Math.max(minBuffer * 2, SAMPLE_RATE); // ~0,5 s

            audioRecord = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes);
            if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IOException("No se pudo inicializar el micrófono.");
            }
            registerSilenceCallback(ctx, audioRecord);

            MediaFormat format = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE,
                    MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, prefs.bitrate());
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();

            muxer = new MediaMuxer(partFile.getAbsolutePath(),
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            audioRecord.startRecording();
            if (audioRecord.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IOException("El micrófono no empezó a grabar.");
            }

            final boolean gainEnabled = prefs.gainEnabled();
            final double maxGain = prefs.maxGainLinear();
            double currentGain = 1.0;
            final double targetRms = 0.12; // ≈ -18 dBFS de media

            short[] pcm = new short[1024]; // 64 ms por bloque
            byte[] pcmBytes = new byte[pcm.length * 2];
            MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;

            while (!outputDone) {
                if (!inputDone) {
                    int read = stopRequested ? 0 : audioRecord.read(pcm, 0, pcm.length);
                    if (read < 0) throw new IOException("Error leyendo el micrófono (" + read + ").");
                    if (stopRequested || read == 0) {
                        int inIndex = codec.dequeueInputBuffer(10000);
                        if (inIndex >= 0) {
                            codec.queueInputBuffer(inIndex, 0, 0,
                                    totalSamples * 1000000L / SAMPLE_RATE,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        }
                    } else {
                        // Nivel y nivelación automática
                        double sumSquares = 0.0;
                        int blockPeak = 0;
                        for (int i = 0; i < read; i++) {
                            int v = pcm[i];
                            sumSquares += (double) v * (double) v;
                            int a = Math.abs(v);
                            if (a > blockPeak) blockPeak = a;
                        }
                        double rms = Math.sqrt(sumSquares / read) / 32768.0;
                        currentLevelDb = rms > 0.00001 ? 20.0 * Math.log10(rms) : -90.0;

                        if (gainEnabled) {
                            double desired;
                            if (rms < 0.002) {
                                desired = currentGain; // silencio/ruido: no subir
                            } else {
                                desired = targetRms / rms;
                                if (desired < 1.0) desired = 1.0;
                                if (desired > maxGain) desired = maxGain;
                            }
                            // Bajar ganancia rápido (evita saturar con tu voz),
                            // subirla despacio (evita bombeo entre frases).
                            double coeff = desired < currentGain ? 0.35 : 0.03;
                            currentGain += (desired - currentGain) * coeff;
                        } else {
                            currentGain = 1.0;
                        }

                        ByteBuffer bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN);
                        for (int i = 0; i < read; i++) {
                            double v = (pcm[i] / 32768.0) * currentGain;
                            // Limitador suave
                            if (v > 0.85) v = 0.85 + (v - 0.85) * 0.25;
                            else if (v < -0.85) v = -0.85 + (v + 0.85) * 0.25;
                            if (v > 0.99) v = 0.99;
                            if (v < -0.99) v = -0.99;
                            double av = Math.abs(v);
                            if (av > peak) peak = av;
                            bb.putShort((short) Math.round(v * 32767.0));
                        }

                        int inIndex = codec.dequeueInputBuffer(10000);
                        if (inIndex >= 0) {
                            ByteBuffer inBuf = codec.getInputBuffer(inIndex);
                            inBuf.clear();
                            inBuf.put(pcmBytes, 0, read * 2);
                            codec.queueInputBuffer(inIndex, 0, read * 2,
                                    totalSamples * 1000000L / SAMPLE_RATE, 0);
                            totalSamples += read;
                        }
                        // Si el codificador no da hueco se pierde ese bloque
                        // (64 ms); es preferible a bloquear la captura.
                    }
                }

                // Vaciar salida del codificador
                while (true) {
                    int outIndex = codec.dequeueOutputBuffer(bufferInfo, inputDone ? 10000 : 0);
                    if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) break;
                    if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (muxerStarted) throw new IOException("Formato de audio cambiado dos veces.");
                        trackIndex = muxer.addTrack(codec.getOutputFormat());
                        muxer.start();
                        muxerStarted = true;
                        continue;
                    }
                    if (outIndex < 0) continue;
                    ByteBuffer outBuf = codec.getOutputBuffer(outIndex);
                    if (outBuf != null && bufferInfo.size > 0
                            && (bufferInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        if (!muxerStarted) throw new IOException("Audio antes de iniciar el contenedor.");
                        outBuf.position(bufferInfo.offset);
                        outBuf.limit(bufferInfo.offset + bufferInfo.size);
                        muxer.writeSampleData(trackIndex, outBuf, bufferInfo);
                    }
                    boolean eos = (bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    codec.releaseOutputBuffer(outIndex, false);
                    if (eos) {
                        outputDone = true;
                        break;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error grabando", e);
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally {
            try { if (audioRecord != null) audioRecord.stop(); } catch (Exception ignored) {}
            try { if (audioRecord != null) audioRecord.release(); } catch (Exception ignored) {}
            try { if (codec != null) codec.stop(); } catch (Exception ignored) {}
            try { if (codec != null) codec.release(); } catch (Exception ignored) {}
            try { if (muxer != null && muxerStarted) muxer.stop(); } catch (Exception e) {
                if (error == null) error = "No se pudo cerrar el archivo de audio.";
            }
            try { if (muxer != null) muxer.release(); } catch (Exception ignored) {}
        }

        long endedAt = System.currentTimeMillis();
        long durationMs = totalSamples > 0
                ? totalSamples * 1000L / SAMPLE_RATE
                : Math.max(0, endedAt - start);
        Recording saved = null;
        boolean discarded = false;

        if (error == null && partFile.exists() && partFile.length() > 1024 && durationMs > 0) {
            boolean tooShort = currentIsCall
                    && durationMs < prefs.minDurationSec() * 1000L;
            if (tooShort) {
                partFile.delete();
                discarded = true;
            } else if (partFile.renameTo(finalFile)) {
                Recording r = new Recording();
                r.relativePath = store.relativePathOf(finalFile);
                r.direction = currentDirection;
                r.number = currentNumber;
                r.contactName = currentContactName;
                r.title = RecordingStore.autoTitle(r.direction, r.contactName, r.number);
                if (Recording.DIR_MANUAL.equals(r.direction)) {
                    r.title = "Grabación manual · " + Util.formatDateTime(start);
                }
                r.autoTitle = true;
                r.startedAt = start;
                r.endedAt = endedAt;
                r.durationMs = durationMs;
                r.sizeBytes = finalFile.length();
                r.peakDb = peak > 0.00001 ? 20.0 * Math.log10(peak) : -90.0;
                r.wasSilenced = wasSilenced;
                try {
                    store.insert(r);
                    saved = r;
                } catch (Exception e) {
                    error = "Se grabó el audio pero no se pudo guardar en la lista: " + e.getMessage();
                }
            } else {
                error = "No se pudo renombrar el archivo grabado.";
                partFile.delete();
            }
        } else {
            if (partFile.exists()) partFile.delete();
            if (error == null) error = "La grabación quedó vacía.";
        }

        recording = false;
        stopRequested = false;
        currentLevelDb = -90.0;
        currentlySilenced = false;
        releaseWakeLock();
        lastError = error == null ? "" : error;

        if (saved != null && prefs.notifyOnFinish()) {
            Util.notifyInfo(ctx, "Grabación guardada",
                    saved.title + " · " + Util.formatDuration(saved.durationMs)
                            + (saved.wasSilenced
                            ? "\nAviso: Android silenció parte de la captura."
                            : ""));
        } else if (error != null) {
            Util.notifyInfo(ctx, "EcoLlamada no pudo grabar", error);
        }
        notifyFinished(saved, discarded, error);
        notifyStateChanged();
    }

    private void registerSilenceCallback(Context ctx, final AudioRecord audioRecord) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            final int sessionId = audioRecord.getAudioSessionId();
            audioRecord.registerAudioRecordingCallback(
                    new java.util.concurrent.Executor() {
                        @Override public void execute(Runnable command) { command.run(); }
                    },
                    new AudioManager.AudioRecordingCallback() {
                        @Override
                        public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) {
                            for (AudioRecordingConfiguration config : configs) {
                                if (config.getClientAudioSessionId() == sessionId) {
                                    currentlySilenced = config.isClientSilenced();
                                    if (currentlySilenced) wasSilenced = true;
                                }
                            }
                        }
                    });
        } catch (Exception ignored) {
            // El diagnóstico de silencio es opcional; grabar es lo importante.
        }
    }

    private void notifyStateChanged() {
        mainHandler.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onRecordingStateChanged();
            }
        });
    }

    private void notifyFinished(final Recording rec, final boolean discarded, final String error) {
        mainHandler.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onRecordingFinished(rec, discarded, error);
            }
        });
    }
}
