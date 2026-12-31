package com.winlator.core;

import android.app.Activity;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public abstract class HttpUtils {
    // Offline-only fork: outbound network downloads are disabled by design.
    public static void download(final String url, final Callback<String> onDownloadComplete) {
        if (onDownloadComplete != null) onDownloadComplete.call(null);
    }

    public static void download(final Activity activity, final String url, final File destination, final Callback<Boolean> onDownloadComplete) {
        if (onDownloadComplete != null) {
            activity.runOnUiThread(() -> onDownloadComplete.call(false));
        }
    }
}
