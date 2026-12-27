package es.dashgaming.ecollamada;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/**
 * Servicio en primer plano para grabaciones manuales/pruebas iniciadas
 * desde la pantalla de la app (la vía que Android sí permite sin más).
 * Las llamadas las gestiona CallAccessibilityService.
 */
public final class ManualRecordingService extends Service
        implements RecordingEngine.Listener {

    public static final String ACTION_START =
            "es.dashgaming.ecollamada.action.START_MANUAL";
    public static final String ACTION_STOP =
            "es.dashgaming.ecollamada.action.STOP_MANUAL";

    @Override
    public void onCreate() {
        super.onCreate();
        RecordingEngine.get().addListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            RecordingEngine.get().stop();
            return START_NOT_STICKY;
        }
        Intent stopIntent = new Intent(this, ManualRecordingService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(
                this, 30, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = Util.recordingNotification(
                this, "Grabación manual en curso", stopPending);
        startForeground(Util.NOTIF_RECORDING_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);

        boolean started = RecordingEngine.get().start(
                this, false, Recording.DIR_MANUAL, "", "");
        if (!started) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        RecordingEngine.get().removeListener(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onRecordingStateChanged() {
        if (!RecordingEngine.get().isRecording()) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    @Override
    public void onRecordingFinished(Recording recording, boolean discarded, String error) {
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
}
