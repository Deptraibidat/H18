package com.personal.pcruntime;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automatically deploys our clean-room open-source version.dll proxy shim
 * (h18_ptrshim) into Unity 6 game directories that import EnableMouseInPointer
 * so mouse/touch clicks work under Wine 10.x (Wine Bug #53847).
 */
public final class UnityPointerShimManager {
    private static final String TAG = "UnityPointerShimManager";

    public static final String ASSET_PATH = "unity_fixes/h18_ptrshim_x64.dll";
    public static final String SHIM_FILENAME = "version.dll";
    public static final String SHIM_MARKER = "H18_PTRSHIM_MARKER";

    private static final String TARGET_API_NAME = "EnableMouseInPointer";
    private static final int SCAN_BUFFER_SIZE = 65536;
    private static final Pattern RESOLUTION_PATTERN = Pattern.compile("^\\s*(\\d{3,5})\\s*[xX]\\s*(\\d{3,5})\\s*$");

    private UnityPointerShimManager() {}

    public static boolean isUnityGameDir(File workDir) {
        if (workDir == null || !workDir.isDirectory()) return false;
        return new File(workDir, "UnityPlayer.dll").isFile();
    }

    public static boolean needsUnityPointerShim(File workDir) {
        if (!isUnityGameDir(workDir)) return false;
        return fileContainsAscii(new File(workDir, "UnityPlayer.dll"), TARGET_API_NAME);
    }

    public static boolean isSafeToWriteShim(File targetDll) {
        if (targetDll == null) return false;
        if (!targetDll.exists()) return true;
        if (!targetDll.isFile()) return false;
        return fileContainsAscii(targetDll, SHIM_MARKER);
    }

    /**
     * Removes a previously deployed Option 1 h18_ptrshim version.dll when upgrading
     * to native Wine 11.23+ (which implements WM_POINTER natively).
     * Never deletes third-party mod DLLs lacking SHIM_MARKER.
     */
    public static boolean cleanupStaleShim(File workDir) {
        if (workDir == null || !workDir.isDirectory()) return false;
        File targetDll = new File(workDir, SHIM_FILENAME);
        if (!targetDll.isFile()) return false;
        if (!fileContainsAscii(targetDll, SHIM_MARKER)) {
            safeLog("Preserving non-H18 version.dll at " + targetDll.getAbsolutePath());
            return false;
        }
        boolean deleted = targetDll.delete();
        if (deleted) {
            safeLog("Removed stale h18_ptrshim version.dll from " + workDir.getAbsolutePath());
        } else {
            safeLog("Failed removing stale h18_ptrshim version.dll from " + workDir.getAbsolutePath());
        }
        return deleted;
    }

    private static void safeLog(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
            // Ignored in JVM unit tests where android.util.Log is unmocked.
        }
    }

    public static boolean deployIfNeeded(Context context, File workDir) {
        if (context == null || workDir == null || !needsUnityPointerShim(workDir)) {
            return false;
        }

        File targetDll = new File(workDir, SHIM_FILENAME);
        if (!isSafeToWriteShim(targetDll)) {
            Log.w(TAG, "Refusing to overwrite existing third-party " + targetDll.getAbsolutePath());
            return false;
        }

        byte[] assetBytes;
        try (InputStream is = context.getAssets().open(ASSET_PATH)) {
            assetBytes = readAllBytes(is);
        } catch (IOException e) {
            Log.e(TAG, "Failed reading shim asset " + ASSET_PATH, e);
            return false;
        }

        if (targetDll.isFile() && targetDll.length() == assetBytes.length) {
            try {
                byte[] existing = readFileBytes(targetDll);
                if (java.util.Arrays.equals(existing, assetBytes)) {
                    return true;
                }
            } catch (IOException ignored) {
                // Fall through and rewrite the shim.
            }
        }

        File tmpFile = new File(workDir, SHIM_FILENAME + ".h18tmp");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmpFile, false)) {
                fos.write(assetBytes);
                fos.flush();
            }
            if (targetDll.exists() && !targetDll.delete()) {
                Log.w(TAG, "Could not delete old shim before rename: " + targetDll.getAbsolutePath());
            }
            if (!tmpFile.renameTo(targetDll)) {
                try (FileOutputStream fos = new FileOutputStream(targetDll, false)) {
                    fos.write(assetBytes);
                    fos.flush();
                }
                //noinspection ResultOfMethodCallIgnored
                tmpFile.delete();
            }
            Log.i(TAG, "Deployed h18_ptrshim to " + targetDll.getAbsolutePath() + " (" + assetBytes.length + " bytes)");
            return true;
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
            Log.e(TAG, "Failed deploying h18_ptrshim to " + targetDll.getAbsolutePath(), e);
            return false;
        }
    }

    public static String mergeDllOverrides(String existingOverrides, String addition) {
        String cleanAdd = addition != null ? addition.trim() : "";
        String cleanExisting = existingOverrides != null ? existingOverrides.trim() : "";
        if (cleanAdd.isEmpty()) return cleanExisting;
        if (cleanExisting.isEmpty()) return cleanAdd;

        String addKey = overrideKey(cleanAdd);
        for (String entry : cleanExisting.split(";")) {
            String trimmed = entry.trim();
            if (!trimmed.isEmpty() && overrideKey(trimmed).equals(addKey)) {
                return cleanExisting;
            }
        }
        return cleanExisting + ";" + cleanAdd;
    }

    private static String overrideKey(String entry) {
        int eq = entry.indexOf('=');
        String key = eq >= 0 ? entry.substring(0, eq) : entry;
        return key.trim().toLowerCase(Locale.ROOT);
    }

    public static String appendUnityFullscreenArgs(String existingExecArgs, String resolution) {
        String base = existingExecArgs != null ? existingExecArgs.trim() : "";
        if (resolution == null) return base;
        Matcher m = RESOLUTION_PATTERN.matcher(resolution);
        if (!m.matches()) return base;

        String lower = base.toLowerCase(Locale.ROOT);
        if (lower.contains("-screen-fullscreen") || lower.contains("-screen-width") || lower.contains("-screen-height")) {
            return base;
        }

        String fsArgs = "-screen-fullscreen 1 -screen-width " + m.group(1) + " -screen-height " + m.group(2);
        return base.isEmpty() ? fsArgs : base + " " + fsArgs;
    }

    static boolean fileContainsAscii(File file, String needle) {
        if (file == null || !file.isFile() || needle == null || needle.isEmpty()) return false;
        byte[] target = needle.getBytes(StandardCharsets.US_ASCII);
        byte[] buffer = new byte[SCAN_BUFFER_SIZE];
        int overlap = Math.max(0, target.length - 1);
        byte[] tail = new byte[overlap];
        int tailLen = 0;

        try (FileInputStream fis = new FileInputStream(file)) {
            int read;
            while ((read = fis.read(buffer)) != -1) {
                if (tailLen > 0) {
                    int crossLen = Math.min(read, overlap);
                    byte[] window = new byte[tailLen + crossLen];
                    System.arraycopy(tail, 0, window, 0, tailLen);
                    System.arraycopy(buffer, 0, window, tailLen, crossLen);
                    if (indexOf(window, window.length, target) >= 0) return true;
                }
                if (indexOf(buffer, read, target) >= 0) return true;
                if (overlap > 0) {
                    int totalAvailable = tailLen + read;
                    if (totalAvailable <= overlap) {
                        System.arraycopy(buffer, 0, tail, tailLen, read);
                        tailLen = totalAvailable;
                    } else if (read >= overlap) {
                        System.arraycopy(buffer, read - overlap, tail, 0, overlap);
                        tailLen = overlap;
                    } else {
                        int keepFromTail = overlap - read;
                        System.arraycopy(tail, tailLen - keepFromTail, tail, 0, keepFromTail);
                        System.arraycopy(buffer, 0, tail, keepFromTail, read);
                        tailLen = overlap;
                    }
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "Failed scanning file " + file.getAbsolutePath(), e);
        }
        return false;
    }

    private static int indexOf(byte[] haystack, int haystackLen, byte[] needle) {
        int limit = haystackLen - needle.length;
        outer:
        for (int i = 0; i <= limit; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static byte[] readFileBytes(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file)) {
            return readAllBytes(fis);
        }
    }
}
