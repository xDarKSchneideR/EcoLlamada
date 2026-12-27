package es.dashgaming.ecollamada;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import java.util.concurrent.Executor;

/**
 * Servicio de accesibilidad con una única misión: que Android no silencie
 * el micrófono de EcoLlamada durante una llamada (ver RecordingEngine) y
 * detectar cuándo la llamada se descuelga y cuándo cuelga.
 *
 * No lee la pantalla (canRetrieveWindowContent=false en su configuración),
 * no procesa eventos de accesibilidad y no tiene acceso a internet.
 */
public final class CallAccessibilityService extends AccessibilityService
        implements RecordingEngine.Listener {

    private static final String TAG = "EcoLlamada";
    public static final String ACTION_STOP_RECORDING =
            "es.dashgaming.ecollamada.action.STOP_RECORDING";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TelephonyManager telephonyManager;
    private CallStateCallback callStateCallback;
    private BroadcastReceiver phoneStateReceiver;
    private BroadcastReceiver stopReceiver;
    private boolean registered;

    private int lastState = TelephonyManager.CALL_STATE_IDLE;
    private boolean ringingSeen;
    private String pendingNumber = "";
    private long callStartedAt;
    private boolean speakerWasOn;
    private boolean speakerForcedByUs;
    private static volatile CallAccessibilityService instance;

    /** Si el usuario concede permisos después de activar la accesibilidad,
     *  el servicio ya en marcha reintenta registrar el estado telefónico. */
    public static void refreshRegistrationIfRunning() {
        final CallAccessibilityService service = instance;
        if (service != null) {
            service.handler.post(new Runnable() {
                @Override public void run() { service.registerTelephony(); }
            });
        }
    }

    private static final class CallStateCallback extends TelephonyCallback
            implements TelephonyCallback.CallStateListener {
        private final CallAccessibilityService service;
        CallStateCallback(CallAccessibilityService service) { this.service = service; }
        @Override public void onCallStateChanged(int state) {
            service.handleCallState(state, null);
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        RecordingEngine.get().addListener(this);
        registerTelephony();
        registerReceivers();
        // Limpieza de retención en segundo plano, sin tocar favoritas.
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    RecordingStore store = RecordingStore.get(CallAccessibilityService.this);
                    store.pruneMissingFiles();
                    store.pruneRetention(new Prefs(CallAccessibilityService.this).retentionDays());
                } catch (Exception e) {
                    Log.w(TAG, "Limpieza inicial falló", e);
                }
            }
        }, "ecollamada-cleanup").start();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Deliberadamente vacío: no nos interesa el contenido de la pantalla.
    }

    @Override
    public void onInterrupt() {
        // Nada que interrumpir.
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanup();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        if (instance == this) instance = null;
        RecordingEngine.get().removeListener(this);
        if (telephonyManager != null && callStateCallback != null) {
            try { telephonyManager.unregisterTelephonyCallback(callStateCallback); }
            catch (Exception ignored) {}
        }
        if (phoneStateReceiver != null) {
            try { unregisterReceiver(phoneStateReceiver); } catch (Exception ignored) {}
            phoneStateReceiver = null;
        }
        if (stopReceiver != null) {
            try { unregisterReceiver(stopReceiver); } catch (Exception ignored) {}
            stopReceiver = null;
        }
        registered = false;
        cancelRecordingNotification();
    }

    private void registerTelephony() {
        if (registered) return;
        telephonyManager = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
        if (telephonyManager == null) return;
        if (!Util.hasPermission(this, Manifest.permission.READ_PHONE_STATE)) {
            Log.w(TAG, "Sin permiso READ_PHONE_STATE: no se detectarán llamadas.");
            return;
        }
        callStateCallback = new CallStateCallback(this);
        Executor executor = new Executor() {
            @Override public void execute(Runnable command) { handler.post(command); }
        };
        try {
            telephonyManager.registerTelephonyCallback(executor, callStateCallback);
            registered = true;
        } catch (SecurityException e) {
            Log.w(TAG, "No se pudo registrar el estado telefónico", e);
        }
    }

    private void registerReceivers() {
        // El broadcast PHONE_STATE es la vía pública para conocer el número
        // (exige READ_CALL_LOG + READ_PHONE_STATE). El estado en sí lo da
        // TelephonyCallback; aquí solo recogemos el número cuando viene.
        phoneStateReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
                String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
                String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
                if (number != null && !number.trim().isEmpty()) {
                    pendingNumber = number.trim();
                    if (RecordingEngine.get().isCallRecording()) {
                        RecordingEngine.get().updateCurrentMetadata(pendingNumber, null, null);
                    }
                }
                if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
                    handleCallState(TelephonyManager.CALL_STATE_RINGING, number);
                } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
                    handleCallState(TelephonyManager.CALL_STATE_OFFHOOK, number);
                } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
                    handleCallState(TelephonyManager.CALL_STATE_IDLE, number);
                }
            }
        };
        IntentFilter phoneFilter = new IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(phoneStateReceiver, phoneFilter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(phoneStateReceiver, phoneFilter);
        }

        stopReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (ACTION_STOP_RECORDING.equals(intent.getAction())) {
                    RecordingEngine.get().stop();
                }
            }
        };
        IntentFilter stopFilter = new IntentFilter(ACTION_STOP_RECORDING);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stopReceiver, stopFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stopReceiver, stopFilter);
        }
    }

    private synchronized void handleCallState(int state, String numberFromBroadcast) {
        if (numberFromBroadcast != null && !numberFromBroadcast.trim().isEmpty()) {
            pendingNumber = numberFromBroadcast.trim();
        }
        if (state == lastState && state != TelephonyManager.CALL_STATE_OFFHOOK) {
            // El broadcast y el callback pueden duplicar estados.
            if (state == TelephonyManager.CALL_STATE_IDLE) resetCallTracking();
            return;
        }
        int previous = lastState;
        lastState = state;

        if (state == TelephonyManager.CALL_STATE_RINGING) {
            ringingSeen = true;
            return;
        }

        if (state == TelephonyManager.CALL_STATE_OFFHOOK) {
            if (previous == TelephonyManager.CALL_STATE_OFFHOOK) return; // llamada en espera, etc.
            callStartedAt = System.currentTimeMillis();
            String direction = ringingSeen
                    ? Recording.DIR_INCOMING : Recording.DIR_OUTGOING;
            Prefs prefs = new Prefs(this);
            boolean allowed = prefs.autoRecord()
                    && (Recording.DIR_INCOMING.equals(direction)
                            ? prefs.recordIncoming() : prefs.recordOutgoing());
            if (!allowed) return;
            if (RecordingEngine.get().isRecording()) return;

            if (prefs.autoSpeaker()) forceSpeakerOn();
            boolean started = RecordingEngine.get().start(
                    this, true, direction, pendingNumber, "");
            if (started) {
                showRecordingNotification(direction, pendingNumber);
            } else {
                restoreSpeaker();
                Util.notifyInfo(this, "EcoLlamada no pudo grabar la llamada",
                        RecordingEngine.get().lastError());
            }
            return;
        }

        if (state == TelephonyManager.CALL_STATE_IDLE) {
            if (RecordingEngine.get().isCallRecording()) {
                RecordingEngine.get().stop();
            }
            restoreSpeaker();
            resetCallTracking();
        }
    }

    private void resetCallTracking() {
        ringingSeen = false;
        pendingNumber = "";
    }

    private void forceSpeakerOn() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            speakerWasOn = am.isSpeakerphoneOn();
            if (!speakerWasOn) {
                am.setSpeakerphoneOn(true);
                speakerForcedByUs = true;
            }
        } catch (Exception e) {
            Log.w(TAG, "No se pudo activar el altavoz", e);
        }
    }

    private void restoreSpeaker() {
        if (!speakerForcedByUs) return;
        speakerForcedByUs = false;
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null) am.setSpeakerphoneOn(speakerWasOn);
        } catch (Exception ignored) {
        }
    }

    private void showRecordingNotification(String direction, String number) {
        Intent stopIntent = new Intent(ACTION_STOP_RECORDING);
        stopIntent.setPackage(getPackageName());
        PendingIntent stopPending = PendingIntent.getBroadcast(
                this, 20, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String who = number == null || number.trim().isEmpty()
                ? "número desconocido" : number.trim();
        String label = Recording.DIR_INCOMING.equals(direction)
                ? "Llamada entrante · " : "Llamada saliente · ";
        Notification notification = Util.recordingNotification(this, label + who, stopPending);
        try {
            // Estado de proceso "foreground service": es lo que la política
            // de audio exige, junto a la accesibilidad, para no silenciar
            // la captura VOICE_RECOGNITION durante la llamada.
            startForeground(Util.NOTIF_RECORDING_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } catch (Exception e) {
            // Algunos fabricantes/Android recientes pueden rechazarlo desde
            // segundo plano: se sigue grabando con notificación normal.
            Log.w(TAG, "No se pudo pasar a primer plano; se graba igualmente", e);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try { nm.notify(Util.NOTIF_RECORDING_ID, notification); }
                catch (SecurityException ignored) {}
            }
        }
    }

    private void cancelRecordingNotification() {
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Exception ignored) {}
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(Util.NOTIF_RECORDING_ID);
    }

    // ---------- RecordingEngine.Listener ----------

    @Override
    public void onRecordingStateChanged() {
        if (!RecordingEngine.get().isRecording()) cancelRecordingNotification();
    }

    @Override
    public void onRecordingFinished(final Recording recording, boolean discarded, String error) {
        cancelRecordingNotification();
        restoreSpeaker();
        if (recording == null) return;
        if (Recording.DIR_MANUAL.equals(recording.direction)
                || Recording.DIR_IMPORTED.equals(recording.direction)) return;
        // El registro de llamadas tarda un poco en escribir la fila:
        // se reintenta a los 1,5 s, 4 s y 8 s para completar nombre/número.
        final long[] delays = {1500L, 4000L, 8000L};
        for (final long delay : delays) {
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    enrichFromCallLog(recording.id, recording.startedAt, recording.endedAt);
                }
            }, delay);
        }
    }

    private void enrichFromCallLog(long recordingId, long startedAt, long endedAt) {
        if (!Util.hasPermission(this, Manifest.permission.READ_CALL_LOG)) return;
        Cursor cursor = null;
        try {
            String[] projection = {
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
            };
            // En entrantes, DATE es cuando empezó a sonar (antes de descolgar);
            // en salientes, cuando se marcó. Ventana amplia y se elige la fila
            // cuyo intervalo [DATE, DATE+DURATION] mejor encaja con la grabación.
            long from = startedAt - 5L * 60L * 1000L;
            long to = Math.max(endedAt, startedAt) + 60L * 1000L;
            cursor = getContentResolver().query(
                    CallLog.Calls.CONTENT_URI, projection,
                    CallLog.Calls.DATE + " BETWEEN ? AND ?",
                    new String[]{String.valueOf(from), String.valueOf(to)},
                    CallLog.Calls.DATE + " DESC");
            if (cursor == null) return;
            String bestNumber = null;
            String bestName = null;
            String bestDirection = null;
            long bestScore = Long.MAX_VALUE;
            while (cursor.moveToNext()) {
                String number = cursor.getString(0);
                String name = cursor.getString(1);
                int type = cursor.getInt(2);
                long date = cursor.getLong(3);
                long durationSec = cursor.getLong(4);
                long callEnd = date + durationSec * 1000L;
                long score = Math.abs(callEnd - endedAt) + Math.abs(date - startedAt) / 4L;
                if (score < bestScore) {
                    bestScore = score;
                    bestNumber = number;
                    bestName = name;
                    if (type == CallLog.Calls.INCOMING_TYPE) bestDirection = Recording.DIR_INCOMING;
                    else if (type == CallLog.Calls.OUTGOING_TYPE) bestDirection = Recording.DIR_OUTGOING;
                }
            }
            if (bestNumber != null || bestName != null || bestDirection != null) {
                RecordingStore.get(this).enrichMetadata(
                        recordingId, bestNumber, bestName, bestDirection);
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Sin permiso para leer el registro de llamadas", e);
        } finally {
            if (cursor != null) cursor.close();
        }
    }
}
