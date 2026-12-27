package es.dashgaming.ecollamada;

/** Una grabación guardada (fila de la base de datos local). */
public final class Recording {
    public static final String DIR_INCOMING = "entrante";
    public static final String DIR_OUTGOING = "saliente";
    public static final String DIR_MANUAL = "manual";
    public static final String DIR_IMPORTED = "importada";
    public static final String DIR_UNKNOWN = "desconocida";

    public long id;
    /** Ruta relativa al espacio privado de la app, p. ej. recordings/2026/12/...m4a */
    public String relativePath = "";
    public String title = "";
    public String number = "";
    public String contactName = "";
    public String direction = DIR_UNKNOWN;
    public long startedAt;
    public long endedAt;
    public long durationMs;
    public long sizeBytes;
    public boolean favorite;
    public String notes = "";
    /** true si el título lo generó la app y aún no lo ha cambiado el usuario. */
    public boolean autoTitle = true;
    /** Pico de nivel en dBFS (0 = máximo digital). */
    public double peakDb = -90.0;
    /** true si Android silenció la captura en algún momento de la grabación. */
    public boolean wasSilenced;

    public String directionLabel() {
        if (DIR_INCOMING.equals(direction)) return "Entrante";
        if (DIR_OUTGOING.equals(direction)) return "Saliente";
        if (DIR_MANUAL.equals(direction)) return "Manual";
        if (DIR_IMPORTED.equals(direction)) return "Importada";
        return "Llamada";
    }

    public String whoLabel() {
        if (contactName != null && !contactName.trim().isEmpty()
                && number != null && !number.trim().isEmpty()) {
            return contactName.trim() + " · " + number.trim();
        }
        if (contactName != null && !contactName.trim().isEmpty()) return contactName.trim();
        if (number != null && !number.trim().isEmpty()) return number.trim();
        return "Número desconocido";
    }
}
