package es.dashgaming.ecollamada;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * Proveedor de archivos propio (sin AndroidX FileProvider) para compartir
 * grabaciones con otras apps mediante content:// con permiso temporal
 * de solo lectura. Solo sirve grabaciones registradas en la base de datos:
 * el identificador es numérico y la ruta se valida contra el espacio privado.
 */
public final class FileShareProvider extends ContentProvider {
    public static final String AUTHORITY = "es.dashgaming.ecollamada.files";

    public static Uri uriFor(Recording rec) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath("recordings")
                .appendPath(String.valueOf(rec.id))
                .build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private Recording recordingFromUri(Uri uri) {
        try {
            String last = uri.getLastPathSegment();
            if (last == null) return null;
            long id = Long.parseLong(last);
            return RecordingStore.get(getContext()).getById(id);
        } catch (Exception e) {
            return null;
        }
    }

    private File safeFileFor(Recording rec) throws FileNotFoundException {
        if (rec == null) throw new FileNotFoundException("Grabación no encontrada");
        RecordingStore store = RecordingStore.get(getContext());
        File file = store.fileFor(rec);
        try {
            String root = store.filesRoot().getCanonicalPath();
            String path = file.getCanonicalPath();
            if (!path.startsWith(root + File.separator)) {
                throw new FileNotFoundException("Ruta no permitida");
            }
        } catch (IOException e) {
            throw new FileNotFoundException("Ruta no válida");
        }
        if (!file.exists()) throw new FileNotFoundException("El archivo ya no existe");
        return file;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        Recording rec = recordingFromUri(uri);
        if (rec == null) return null;
        File file;
        try {
            file = safeFileFor(rec);
        } catch (FileNotFoundException e) {
            return null;
        }
        MatrixCursor cursor = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{file.getName(), file.length()});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        Recording rec = recordingFromUri(uri);
        if (rec == null) return "audio/*";
        return Util.mimeForExtension(Util.extensionOf(rec.relativePath));
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !"r".equals(mode)) {
            throw new FileNotFoundException("Solo lectura");
        }
        Recording rec = recordingFromUri(uri);
        File file = safeFileFor(rec);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Solo lectura");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Solo lectura");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Solo lectura");
    }
}
