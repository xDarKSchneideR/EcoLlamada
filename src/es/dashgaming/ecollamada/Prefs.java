package es.dashgaming.ecollamada;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes locales. Sin cuentas, sin nube, sin analítica. */
public final class Prefs {
    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext()
                .getSharedPreferences("ecollamada", Context.MODE_PRIVATE);
    }

    public boolean autoRecord() { return sp.getBoolean("auto_record", true); }
    public void setAutoRecord(boolean v) { sp.edit().putBoolean("auto_record", v).apply(); }

    public boolean recordIncoming() { return sp.getBoolean("record_incoming", true); }
    public void setRecordIncoming(boolean v) { sp.edit().putBoolean("record_incoming", v).apply(); }

    public boolean recordOutgoing() { return sp.getBoolean("record_outgoing", true); }
    public void setRecordOutgoing(boolean v) { sp.edit().putBoolean("record_outgoing", v).apply(); }

    /** Grabaciones de llamada más cortas que esto se descartan (0 = guardar todas). */
    public int minDurationSec() { return sp.getInt("min_duration_sec", 2); }
    public void setMinDurationSec(int v) { sp.edit().putInt("min_duration_sec", v).apply(); }

    /** Bitrate AAC en bits/s: 24000, 32000, 48000 o 64000. */
    public int bitrate() { return sp.getInt("bitrate", 48000); }
    public void setBitrate(int v) { sp.edit().putInt("bitrate", v).apply(); }

    public boolean gainEnabled() { return sp.getBoolean("gain_enabled", true); }
    public void setGainEnabled(boolean v) { sp.edit().putBoolean("gain_enabled", v).apply(); }

    /** 1 = suave, 2 = normal, 3 = fuerte. */
    public int gainStrength() { return sp.getInt("gain_strength", 2); }
    public void setGainStrength(int v) { sp.edit().putInt("gain_strength", v).apply(); }

    public double maxGainLinear() {
        switch (gainStrength()) {
            case 1: return 6.0;    // ≈ +15,6 dB
            case 3: return 24.0;   // ≈ +27,6 dB
            default: return 12.0;  // ≈ +21,6 dB
        }
    }

    /** Activar el altavoz automáticamente al grabar. Desactivado por defecto:
     *  mejora mucho la voz del interlocutor, pero cambia cómo suena la llamada. */
    public boolean autoSpeaker() { return sp.getBoolean("auto_speaker", false); }
    public void setAutoSpeaker(boolean v) { sp.edit().putBoolean("auto_speaker", v).apply(); }

    public boolean notifyOnFinish() { return sp.getBoolean("notify_finish", true); }
    public void setNotifyOnFinish(boolean v) { sp.edit().putBoolean("notify_finish", v).apply(); }

    /** 0 = conservar siempre. Las favoritas nunca se borran automáticamente. */
    public int retentionDays() { return sp.getInt("retention_days", 0); }
    public void setRetentionDays(int v) { sp.edit().putInt("retention_days", v).apply(); }

    public int filterMode() { return sp.getInt("filter_mode", 0); }
    public void setFilterMode(int v) { sp.edit().putInt("filter_mode", v).apply(); }

    public int sortMode() { return sp.getInt("sort_mode", 0); }
    public void setSortMode(int v) { sp.edit().putInt("sort_mode", v).apply(); }

    public boolean legalNoticeSeen() { return sp.getBoolean("legal_notice_seen", false); }
    public void setLegalNoticeSeen() { sp.edit().putBoolean("legal_notice_seen", true).apply(); }

    /** 0 = seguir el sistema, 1 = oscuro dorado, 2 = claro suave. */
    public int themeMode() { return sp.getInt("theme_mode", 1); }
    public void setThemeMode(int v) { sp.edit().putInt("theme_mode", v).apply(); }
}
