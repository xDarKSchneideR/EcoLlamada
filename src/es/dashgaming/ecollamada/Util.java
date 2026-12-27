package es.dashgaming.ecollamada;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Util {
    public static final String CHANNEL_RECORDING = "grabando";
    public static final String CHANNEL_INFO = "avisos";
    public static final int NOTIF_RECORDING_ID = 1001;
    public static final int NOTIF_INFO_ID = 1002;

    private Util() {}

    public static boolean hasPermission(Context ctx, String permission) {
        return ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isAccessibilityEnabled(Context ctx) {
        String enabled = Settings.Secure.getString(
                ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName expected = new ComponentName(ctx, CallAccessibilityService.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        while (splitter.hasNext()) {
            ComponentName cn = ComponentName.unflattenFromString(splitter.next());
            if (cn != null && expected.equals(cn)) return true;
        }
        return false;
    }

    public static void ensureChannels(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel rec = new NotificationChannel(
                CHANNEL_RECORDING, "Grabación en curso", NotificationManager.IMPORTANCE_LOW);
        rec.setDescription("Aviso visible mientras EcoLlamada graba");
        rec.setShowBadge(false);
        nm.createNotificationChannel(rec);
        NotificationChannel info = new NotificationChannel(
                CHANNEL_INFO, "Avisos de EcoLlamada", NotificationManager.IMPORTANCE_DEFAULT);
        info.setDescription("Grabación guardada y avisos importantes");
        nm.createNotificationChannel(info);
    }

    public static PendingIntent openAppIntent(Context ctx, int requestCode) {
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static Notification recordingNotification(Context ctx, String text, PendingIntent stopIntent) {
        ensureChannels(ctx);
        Notification.Builder b = new Notification.Builder(ctx, CHANNEL_RECORDING)
                .setSmallIcon(android.R.drawable.presence_audio_online)
                .setContentTitle("EcoLlamada está grabando")
                .setContentText(text)
                .setContentIntent(openAppIntent(ctx, 10))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        if (stopIntent != null) {
            b.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_media_pause, "Detener", stopIntent).build());
        }
        return b.build();
    }

    public static void notifyInfo(Context ctx, String title, String text) {
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification n = new Notification.Builder(ctx, CHANNEL_INFO)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openAppIntent(ctx, 11))
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(NOTIF_INFO_ID, n);
        } catch (SecurityException ignored) {
            // Sin permiso de notificaciones: la grabación queda igualmente en la lista.
        }
    }

    public static String formatDuration(long ms) {
        long totalSec = Math.max(0, ms / 1000);
        long h = totalSec / 3600;
        long m = (totalSec % 3600) / 60;
        long s = totalSec % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.ROOT, "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.ROOT, "%.1f MB", mb);
        return String.format(Locale.ROOT, "%.2f GB", mb / 1024.0);
    }

    public static String formatDateTime(long epochMs) {
        return new SimpleDateFormat("d MMM yyyy · HH:mm", new Locale("es", "ES"))
                .format(new Date(epochMs));
    }

    public static String fileTimestamp(long epochMs) {
        return new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
                .format(new Date(epochMs));
    }

    /** Nombre de archivo seguro y legible. */
    public static String sanitizeFileName(String raw) {
        if (raw == null) raw = "";
        String s = raw.trim()
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (s.isEmpty()) s = "Grabación";
        if (s.length() > 90) s = s.substring(0, 90).trim();
        return s;
    }

    public static String extensionOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String baseNameOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public static String mimeForExtension(String ext) {
        if ("m4a".equals(ext) || "mp4".equals(ext) || "aac".equals(ext)) return "audio/mp4";
        if ("mp3".equals(ext)) return "audio/mpeg";
        if ("wav".equals(ext)) return "audio/wav";
        if ("ogg".equals(ext) || "opus".equals(ext)) return "audio/ogg";
        if ("amr".equals(ext)) return "audio/amr";
        if ("3gp".equals(ext)) return "audio/3gpp";
        if ("flac".equals(ext)) return "audio/flac";
        return "audio/*";
    }

    public static File uniqueFile(File dir, String baseName, String extension) {
        String safeBase = sanitizeFileName(baseName);
        File candidate = new File(dir, safeBase + "." + extension);
        int i = 2;
        while (candidate.exists()) {
            candidate = new File(dir, safeBase + " (" + i + ")." + extension);
            i++;
        }
        return candidate;
    }

    public static String androidVersionLabel() {
        return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · "
                + Build.MANUFACTURER + " " + Build.MODEL;
    }
}
