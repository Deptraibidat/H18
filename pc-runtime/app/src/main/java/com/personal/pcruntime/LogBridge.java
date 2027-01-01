package com.personal.pcruntime;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import com.winlator.core.Callback;
import com.winlator.core.ProcessHelper;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Hooks Winlator's ProcessHelper debug callbacks to capture Wine/Box64/DXVK logs
 * into a capped (10 MB) session file and flush them back to GameLauncher via ContentProvider.
 */
public final class LogBridge implements Callback<String> {
    private static final String TAG = "LogBridge";
    private static final long MAX_LOG_BYTES = 10L * 1024L * 1024L;
    private static final String[] ERROR_MARKERS = {
            "unhandled exception",
            "sigsegv",
            "vk_error",
            "fatal",
            "failed to initialize",
            "err:",
            "dxvk: err",
            "box64: error"
    };

    private final File logFile;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private BufferedWriter writer;
    private long bytesWritten = 0;
    private boolean truncated = false;
    private boolean flushed = false;
    private String errorSummary = null;

    public LogBridge(Context context, String gameId, String gameName) {
        File dir = new File(context.getCacheDir(), "session_logs");
        if (!dir.isDirectory()) dir.mkdirs();
        String safeId = gameId == null ? "session" : gameId.replaceAll("[^a-zA-Z0-9._-]", "_");
        this.logFile = new File(dir, safeId + "_" + System.currentTimeMillis() + ".log");
        try {
            writer = new BufferedWriter(new FileWriter(logFile, false), 16384);
            appendRaw("=== PCRuntime Session Start ===\n");
            appendRaw("Game: " + (gameName == null ? safeId : gameName) + " (" + safeId + ")\n");
            appendRaw("StartedAt: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n\n");
        } catch (IOException e) {
            Log.e(TAG, "Unable to open session log file", e);
        }
    }

    public synchronized void attach() {
        ProcessHelper.addDebugCallback(this);
    }

    public synchronized void detach() {
        ProcessHelper.removeDebugCallback(this);
    }

    @Override
    public synchronized void call(String line) {
        if (line == null || writer == null || truncated) return;
        String lower = line.toLowerCase(Locale.ROOT);
        if (errorSummary == null) {
            for (String marker : ERROR_MARKERS) {
                if (lower.contains(marker)) {
                    errorSummary = line.length() > 240 ? line.substring(0, 240) : line;
                    break;
                }
            }
        }
        String formatted = "[" + timeFormat.format(new Date()) + "] " + line + "\n";
        appendRaw(formatted);
    }

    private void appendRaw(String text) {
        if (writer == null || truncated) return;
        try {
            long len = text.getBytes("UTF-8").length;
            if (bytesWritten + len > MAX_LOG_BYTES) {
                writer.write("\n[LOG TRUNCATED AT 10MB]\n");
                writer.flush();
                truncated = true;
                return;
            }
            writer.write(text);
            bytesWritten += len;
        } catch (IOException e) {
            Log.w(TAG, "Failed writing log line", e);
        }
    }

    public synchronized String getErrorSummary() {
        return errorSummary;
    }

    public static String formatUncaughtException(String threadName, Throwable throwable) {
        java.io.StringWriter sw = new java.io.StringWriter();
        sw.append("FATAL: Uncaught Java exception on thread ")
                .append(threadName != null ? threadName : "unknown")
                .append(": ")
                .append(throwable != null ? throwable.getClass().getSimpleName() + ": " + throwable.getMessage() : "null")
                .append("\n");
        if (throwable != null) {
            throwable.printStackTrace(new java.io.PrintWriter(sw));
        }
        return sw.toString();
    }

    public synchronized File getLogFile() {
        return logFile;
    }

    public synchronized void appendFooter(int exitCode, long durationMs) {
        appendRaw("\n=== Session Ended | exitCode=" + exitCode + " | durationMs=" + durationMs + " ===\n");
        try {
            if (writer != null) {
                writer.flush();
                writer.close();
                writer = null;
            }
        } catch (IOException ignored) {}
    }

    public synchronized void flushToUri(Context context, Uri logUri) {
        if (flushed || logUri == null || context == null || !logFile.isFile()) return;
        flushed = true;
        try {
            if (writer != null) {
                writer.flush();
            }
        } catch (IOException ignored) {}

        try (FileInputStream in = new FileInputStream(logFile);
             OutputStream out = context.getContentResolver().openOutputStream(logUri, "wt")) {
            if (out == null) return;
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (SecurityException | IOException e) {
            Log.w(TAG, "Failed flushing log to URI: " + logUri, e);
        }
    }
}
