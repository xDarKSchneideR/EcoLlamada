package es.dashgaming.ecollamada;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Almacén local: SQLite del propio Android + archivos en el espacio privado
 * de la app, organizados por año/mes. Ninguna dependencia externa.
 */
public final class RecordingStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "ecollamada.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "recordings";

    public static final int FILTER_ALL = 0;
    public static final int FILTER_FAVORITES = 1;
    public static final int FILTER_INCOMING = 2;
    public static final int FILTER_OUTGOING = 3;
    public static final int FILTER_MANUAL = 4;
    public static final int FILTER_WITH_NOTES = 5;

    public static final int SORT_NEWEST = 0;
    public static final int SORT_OLDEST = 1;
    public static final int SORT_NAME = 2;
    public static final int SORT_DURATION = 3;
    public static final int SORT_SIZE = 4;

    private final Context appContext;
    private static RecordingStore instance;

    public static synchronized RecordingStore get(Context context) {
        if (instance == null) instance = new RecordingStore(context.getApplicationContext());
        return instance;
    }

    private RecordingStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        appContext = context;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "relative_path TEXT NOT NULL,"
                + "title TEXT NOT NULL,"
                + "number TEXT,"
                + "contact_name TEXT,"
                + "direction TEXT,"
                + "started_at INTEGER NOT NULL,"
                + "ended_at INTEGER,"
                + "duration_ms INTEGER,"
                + "size_bytes INTEGER,"
                + "favorite INTEGER NOT NULL DEFAULT 0,"
                + "notes TEXT,"
                + "auto_title INTEGER NOT NULL DEFAULT 1,"
                + "peak_db REAL,"
                + "was_silenced INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_recordings_started ON " + TABLE + "(started_at DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Versión 1: todavía no hay migraciones.
    }

    // ---------- Archivos ----------

    public File filesRoot() {
        return appContext.getFilesDir();
    }

    /** Carpeta recordings/AAAA/MM para una fecha dada (se crea si no existe). */
    public File folderForDate(long epochMs) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(epochMs);
        File dir = new File(filesRoot(),
                "recordings/" + cal.get(Calendar.YEAR) + "/"
                        + String.format(Locale.ROOT, "%02d", cal.get(Calendar.MONTH) + 1));
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public File importedFolder(long epochMs) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(epochMs);
        File dir = new File(filesRoot(),
                "recordings/importadas/" + cal.get(Calendar.YEAR) + "/"
                        + String.format(Locale.ROOT, "%02d", cal.get(Calendar.MONTH) + 1));
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public File fileFor(Recording rec) {
        return new File(filesRoot(), rec.relativePath);
    }

    public String relativePathOf(File file) {
        String root = filesRoot().getAbsolutePath();
        String path = file.getAbsolutePath();
        if (path.startsWith(root)) {
            String rel = path.substring(root.length());
            if (rel.startsWith("/") || rel.startsWith(File.separator)) rel = rel.substring(1);
            return rel;
        }
        return file.getName();
    }

    /** Nombre automático: 2026-12-26_15-30-00_Entrante_María_600123123.m4a */
    public static String autoBaseName(long startedAt, String direction,
                                      String contactName, String number) {
        StringBuilder sb = new StringBuilder();
        sb.append(Util.fileTimestamp(startedAt));
        if (Recording.DIR_INCOMING.equals(direction)) sb.append("_Entrante");
        else if (Recording.DIR_OUTGOING.equals(direction)) sb.append("_Saliente");
        else if (Recording.DIR_MANUAL.equals(direction)) sb.append("_Manual");
        else sb.append("_Llamada");
        if (contactName != null && !contactName.trim().isEmpty()) {
            sb.append("_").append(contactName.trim());
        }
        if (number != null && !number.trim().isEmpty()) {
            sb.append("_").append(number.trim());
        }
        if ((contactName == null || contactName.trim().isEmpty())
                && (number == null || number.trim().isEmpty())
                && !Recording.DIR_MANUAL.equals(direction)) {
            sb.append("_Desconocido");
        }
        return Util.sanitizeFileName(sb.toString().replace(' ', '_'));
    }

    public static String autoTitle(String direction, String contactName, String number) {
        boolean hasName = contactName != null && !contactName.trim().isEmpty();
        boolean hasNumber = number != null && !number.trim().isEmpty();
        if (hasName && hasNumber) return contactName.trim() + " (" + number.trim() + ")";
        if (hasName) return contactName.trim();
        if (hasNumber) return number.trim();
        if (Recording.DIR_MANUAL.equals(direction)) return "Grabación manual";
        if (Recording.DIR_INCOMING.equals(direction)) return "Llamada entrante · número desconocido";
        if (Recording.DIR_OUTGOING.equals(direction)) return "Llamada saliente · número desconocido";
        return "Llamada · número desconocido";
    }

    // ---------- CRUD ----------

    private ContentValues valuesOf(Recording r) {
        ContentValues v = new ContentValues();
        v.put("relative_path", r.relativePath);
        v.put("title", r.title);
        v.put("number", r.number == null ? "" : r.number);
        v.put("contact_name", r.contactName == null ? "" : r.contactName);
        v.put("direction", r.direction);
        v.put("started_at", r.startedAt);
        v.put("ended_at", r.endedAt);
        v.put("duration_ms", r.durationMs);
        v.put("size_bytes", r.sizeBytes);
        v.put("favorite", r.favorite ? 1 : 0);
        v.put("notes", r.notes == null ? "" : r.notes);
        v.put("auto_title", r.autoTitle ? 1 : 0);
        v.put("peak_db", r.peakDb);
        v.put("was_silenced", r.wasSilenced ? 1 : 0);
        return v;
    }

    public synchronized long insert(Recording r) {
        SQLiteDatabase db = getWritableDatabase();
        r.id = db.insertOrThrow(TABLE, null, valuesOf(r));
        return r.id;
    }

    public synchronized void update(Recording r) {
        SQLiteDatabase db = getWritableDatabase();
        db.update(TABLE, valuesOf(r), "id=?", new String[]{String.valueOf(r.id)});
    }

    public synchronized Recording getById(long id) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE, null, "id=?", new String[]{String.valueOf(id)},
                null, null, null, "1");
        try {
            if (c.moveToFirst()) return fromCursor(c);
            return null;
        } finally {
            c.close();
        }
    }

    /** Borra la fila y el archivo. Devuelve true si la fila existía. */
    public synchronized boolean delete(long id) {
        Recording r = getById(id);
        if (r == null) return false;
        File f = fileFor(r);
        if (f.exists()) f.delete();
        SQLiteDatabase db = getWritableDatabase();
        return db.delete(TABLE, "id=?", new String[]{String.valueOf(id)}) > 0;
    }

    public synchronized List<Recording> list(String search, int filter, int sort) {
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        if (search != null && !search.trim().isEmpty()) {
            String like = "%" + search.trim() + "%";
            where.append(" AND (title LIKE ? OR number LIKE ? OR contact_name LIKE ? OR notes LIKE ?)");
            args.add(like); args.add(like); args.add(like); args.add(like);
        }
        switch (filter) {
            case FILTER_FAVORITES: where.append(" AND favorite=1"); break;
            case FILTER_INCOMING: where.append(" AND direction='").append(Recording.DIR_INCOMING).append("'"); break;
            case FILTER_OUTGOING: where.append(" AND direction='").append(Recording.DIR_OUTGOING).append("'"); break;
            case FILTER_MANUAL:
                where.append(" AND direction IN ('").append(Recording.DIR_MANUAL)
                        .append("','").append(Recording.DIR_IMPORTED).append("')");
                break;
            case FILTER_WITH_NOTES: where.append(" AND notes IS NOT NULL AND TRIM(notes)<>''"); break;
            default: break;
        }
        String order;
        switch (sort) {
            case SORT_OLDEST: order = "started_at ASC"; break;
            case SORT_NAME: order = "title COLLATE NOCASE ASC, started_at DESC"; break;
            case SORT_DURATION: order = "duration_ms DESC, started_at DESC"; break;
            case SORT_SIZE: order = "size_bytes DESC, started_at DESC"; break;
            default: order = "started_at DESC"; break;
        }
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE, null, where.toString(),
                args.toArray(new String[0]), null, null, order);
        List<Recording> out = new ArrayList<>();
        try {
            while (c.moveToNext()) out.add(fromCursor(c));
        } finally {
            c.close();
        }
        return out;
    }

    public synchronized int count() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE, null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    public synchronized long totalSizeBytes() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COALESCE(SUM(size_bytes),0) FROM " + TABLE, null);
        try {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } finally {
            c.close();
        }
    }

    /**
     * Renombra título y archivo. Si el nuevo nombre de archivo ya existe,
     * se añade (2), (3)... Devuelve el Recording actualizado o null si falla.
     */
    public synchronized Recording rename(long id, String newTitle) {
        Recording r = getById(id);
        if (r == null) return null;
        String title = newTitle == null ? "" : newTitle.trim();
        if (title.isEmpty()) return null;
        File oldFile = fileFor(r);
        String ext = Util.extensionOf(oldFile.getName());
        if (ext.isEmpty()) ext = "m4a";
        File parent = oldFile.getParentFile();
        if (parent == null) parent = folderForDate(r.startedAt);
        File newFile = Util.uniqueFile(parent, title, ext);
        if (oldFile.exists() && !oldFile.getAbsolutePath().equals(newFile.getAbsolutePath())) {
            if (!oldFile.renameTo(newFile)) return null;
            r.relativePath = relativePathOf(newFile);
        }
        r.title = title;
        r.autoTitle = false;
        update(r);
        return r;
    }

    /**
     * Completa número/nombre/dirección tras consultar el registro de llamadas.
     * Si el título y el nombre de archivo eran automáticos, se regeneran.
     */
    public synchronized Recording enrichMetadata(long id, String number,
                                                 String contactName, String direction) {
        Recording r = getById(id);
        if (r == null) return null;
        boolean changed = false;
        if (number != null && !number.trim().isEmpty() && !number.trim().equals(r.number)) {
            r.number = number.trim(); changed = true;
        }
        if (contactName != null && !contactName.trim().isEmpty()
                && !contactName.trim().equals(r.contactName)) {
            r.contactName = contactName.trim(); changed = true;
        }
        if (direction != null && !direction.isEmpty() && !direction.equals(r.direction)
                && !Recording.DIR_MANUAL.equals(r.direction)
                && !Recording.DIR_IMPORTED.equals(r.direction)) {
            r.direction = direction; changed = true;
        }
        if (!changed) return r;
        if (r.autoTitle) {
            r.title = autoTitle(r.direction, r.contactName, r.number);
            File oldFile = fileFor(r);
            String ext = Util.extensionOf(oldFile.getName());
            if (ext.isEmpty()) ext = "m4a";
            File parent = oldFile.getParentFile();
            if (parent != null && oldFile.exists()) {
                File newFile = Util.uniqueFile(parent,
                        autoBaseName(r.startedAt, r.direction, r.contactName, r.number), ext);
                if (!oldFile.getAbsolutePath().equals(newFile.getAbsolutePath())
                        && oldFile.renameTo(newFile)) {
                    r.relativePath = relativePathOf(newFile);
                }
            }
        }
        update(r);
        return r;
    }

    /** Borra grabaciones antiguas según retención. Nunca toca favoritas. */
    public synchronized int pruneRetention(int retentionDays) {
        if (retentionDays <= 0) return 0;
        long cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE, new String[]{"id"},
                "started_at < ? AND favorite=0",
                new String[]{String.valueOf(cutoff)}, null, null, null);
        List<Long> ids = new ArrayList<>();
        try {
            while (c.moveToNext()) ids.add(c.getLong(0));
        } finally {
            c.close();
        }
        int deleted = 0;
        for (long id : ids) if (delete(id)) deleted++;
        return deleted;
    }

    /** Elimina filas cuyo archivo ya no existe (limpieza defensiva). */
    public synchronized int pruneMissingFiles() {
        List<Recording> all = list(null, FILTER_ALL, SORT_NEWEST);
        int removed = 0;
        for (Recording r : all) {
            if (!fileFor(r).exists()) {
                SQLiteDatabase db = getWritableDatabase();
                if (db.delete(TABLE, "id=?", new String[]{String.valueOf(r.id)}) > 0) removed++;
            }
        }
        return removed;
    }

    private Recording fromCursor(Cursor c) {
        Recording r = new Recording();
        r.id = c.getLong(c.getColumnIndexOrThrow("id"));
        r.relativePath = c.getString(c.getColumnIndexOrThrow("relative_path"));
        r.title = c.getString(c.getColumnIndexOrThrow("title"));
        r.number = c.getString(c.getColumnIndexOrThrow("number"));
        r.contactName = c.getString(c.getColumnIndexOrThrow("contact_name"));
        r.direction = c.getString(c.getColumnIndexOrThrow("direction"));
        r.startedAt = c.getLong(c.getColumnIndexOrThrow("started_at"));
        r.endedAt = c.getLong(c.getColumnIndexOrThrow("ended_at"));
        r.durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms"));
        r.sizeBytes = c.getLong(c.getColumnIndexOrThrow("size_bytes"));
        r.favorite = c.getInt(c.getColumnIndexOrThrow("favorite")) != 0;
        r.notes = c.getString(c.getColumnIndexOrThrow("notes"));
        r.autoTitle = c.getInt(c.getColumnIndexOrThrow("auto_title")) != 0;
        r.peakDb = c.getDouble(c.getColumnIndexOrThrow("peak_db"));
        r.wasSilenced = c.getInt(c.getColumnIndexOrThrow("was_silenced")) != 0;
        if (r.number == null) r.number = "";
        if (r.contactName == null) r.contactName = "";
        if (r.notes == null) r.notes = "";
        if (r.direction == null) r.direction = Recording.DIR_UNKNOWN;
        return r;
    }
}
