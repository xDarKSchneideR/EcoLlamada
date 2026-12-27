package es.dashgaming.ecollamada;

import android.app.Application;
import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Punto de entrada de la aplicación. Solo instala un registro local del
 * último error inesperado para que, si algo falla al abrir, EcoLlamada pueda
 * mostrar el motivo en pantalla en el siguiente intento en lugar de cerrarse
 * sin explicación. El registro no sale del móvil salvo que el usuario lo
 * comparta manualmente desde esa pantalla.
 */
public final class EcoLlamadaApp extends Application {
    private static final String CRASH_FILE = "ultimo-error.txt";

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(
                new Thread.UncaughtExceptionHandler() {
                    @Override
                    public void uncaughtException(Thread thread, Throwable error) {
                        try {
                            writeCrashLog(EcoLlamadaApp.this, thread, error);
                        } catch (Throwable ignored) {
                            // Nunca ocultar el error original por fallar al registrarlo.
                        }
                        if (previous != null) {
                            previous.uncaughtException(thread, error);
                        } else {
                            System.exit(2);
                        }
                    }
                });
    }

    static void writeCrashLog(Context context, Throwable error) {
        writeCrashLog(context, Thread.currentThread(), error);
    }

    private static void writeCrashLog(Context context, Thread thread, Throwable error) {
        String details = "EcoLlamada: registro local del último error\n"
                + "Fecha: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
                        .format(new Date()) + "\n"
                + "Android: " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Dispositivo: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Hilo: " + (thread == null ? "desconocido" : thread.getName()) + "\n\n"
                + stackTrace(error);
        writeTo(new File(context.getFilesDir(), CRASH_FILE), details);
        try {
            File external = context.getExternalFilesDir(null);
            if (external != null) writeTo(new File(external, CRASH_FILE), details);
        } catch (Throwable ignored) {
        }
    }

    static String readCrashLog(Context context) {
        String internal = readFrom(new File(context.getFilesDir(), CRASH_FILE));
        if (internal != null && !internal.trim().isEmpty()) return internal;
        try {
            File external = context.getExternalFilesDir(null);
            if (external != null) {
                String text = readFrom(new File(external, CRASH_FILE));
                if (text != null && !text.trim().isEmpty()) return text;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static void clearCrashLog(Context context) {
        delete(new File(context.getFilesDir(), CRASH_FILE));
        try {
            File external = context.getExternalFilesDir(null);
            if (external != null) delete(new File(external, CRASH_FILE));
        } catch (Throwable ignored) {
        }
    }

    static String stackTrace(Throwable error) {
        if (error == null) return "Error desconocido";
        StringWriter writer = new StringWriter();
        error.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    private static void writeTo(File file, String text) {
        FileOutputStream out = null;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            out = new FileOutputStream(file, false);
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable ignored) {
        } finally {
            if (out != null) {
                try { out.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static String readFrom(File file) {
        if (file == null || !file.isFile() || file.length() == 0) return null;
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(file), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > 60000) break;
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void delete(File file) {
        try {
            if (file != null && file.exists()) file.delete();
        } catch (Throwable ignored) {
        }
    }
}
