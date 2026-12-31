package com.personal.pcruntime;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.winlator.container.Container;
import com.winlator.xenvironment.RootFS;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Signature-protected ContentProvider allowing GameLauncher to export/import per-game
 * Unity saves (LocalLow, My Games, optional extraPaths, and Wine user.reg PlayerPrefs keys).
 *
 * Routes:
 *   content://com.personal.pcruntime.saves/export/<gameId>?company=...&product=...&extraPaths=...
 *   content://com.personal.pcruntime.saves/import/<gameId>
 */
public class PCRuntimeSaveProvider extends ContentProvider {
    private static final String TAG = "PCRuntimeSaveProvider";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Nullable
    @Override
    public ParcelFileDescriptor openFile(@NonNull Uri uri, @NonNull String mode) throws FileNotFoundException {
        Context context = getContext();
        if (context == null) throw new FileNotFoundException("No context");

        List<String> segments = uri.getPathSegments();
        if (segments.size() < 2) {
            throw new FileNotFoundException("Invalid URI: " + uri);
        }

        String action = segments.get(0);
        String gameId = AutoContainerManager.sanitizeId(segments.get(1));

        if ("export".equalsIgnoreCase(action)) {
            return handleExport(context, uri, gameId);
        } else if ("import".equalsIgnoreCase(action)) {
            return handleImport(context, gameId);
        }
        throw new FileNotFoundException("Unsupported route: " + action);
    }

    private ParcelFileDescriptor handleExport(Context context, Uri uri, String gameId) throws FileNotFoundException {
        try {
            File saveRoot = AutoContainerManager.getGameSaveRoot(context, gameId);
            File tempZip = new File(context.getCacheDir(), "save_export_" + gameId + ".zip");
            if (tempZip.exists()) tempZip.delete();

            String company = uri.getQueryParameter("company");
            String product = uri.getQueryParameter("product");
            String extraPathsParam = uri.getQueryParameter("extraPaths");

            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tempZip))) {
                addDirectoryToZip(zos, new File(saveRoot, "LocalLow"), "LocalLow/");
                addDirectoryToZip(zos, new File(saveRoot, "MyGames"), "MyGames/");

                // Export Unity PlayerPrefs from Wine user.reg
                File userRegFile = findBaseUserReg(context);
                if (userRegFile != null && userRegFile.isFile()) {
                    String regText = WineRegistryBackup.exportSoftwareKeys(userRegFile, company, product);
                    if (!regText.isEmpty()) {
                        ZipEntry entry = new ZipEntry("registry_backup.reg");
                        zos.putNextEntry(entry);
                        zos.write(regText.getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                    }
                }

                // Export any user-specified extra save paths (e.g. inside game folder)
                if (extraPathsParam != null && !extraPathsParam.trim().isEmpty()) {
                    int idx = 0;
                    for (String rawPath : extraPathsParam.split(";")) {
                        String trimmed = rawPath.trim();
                        if (trimmed.isEmpty()) continue;
                        File extra = new File(trimmed);
                        if (extra.isDirectory()) {
                            addDirectoryToZip(zos, extra, "Extra/" + idx + "_" + extra.getName() + "/");
                        } else if (extra.isFile()) {
                            addFileToZip(zos, extra, "Extra/" + idx + "_" + extra.getName());
                        }
                        idx++;
                    }
                }

                JSONObject manifest = new JSONObject();
                manifest.put("gameId", gameId);
                manifest.put("runtime", "PC_RUNTIME");
                manifest.put("timestamp", System.currentTimeMillis());
                manifest.put("company", company == null ? "" : company);
                manifest.put("product", product == null ? "" : product);
                ZipEntry mEntry = new ZipEntry("manifest.json");
                zos.putNextEntry(mEntry);
                zos.write(manifest.toString(2).getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }

            return ParcelFileDescriptor.open(tempZip, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (Exception e) {
            Log.e(TAG, "Save export failed for " + gameId, e);
            throw new FileNotFoundException("Export failed: " + e.getMessage());
        }
    }

    private ParcelFileDescriptor handleImport(Context context, String gameId) throws FileNotFoundException {
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            final ParcelFileDescriptor readSide = pipe[0];
            final ParcelFileDescriptor writeSide = pipe[1];

            new Thread(() -> {
                File saveRoot = AutoContainerManager.getGameSaveRoot(context, gameId);
                File preRestoreZip = new File(saveRoot.getParentFile(), "_pre_restore_" + gameId + ".zip");
                try {
                    // Create automatic safety backup before overwriting saves.
                    try (ZipOutputStream backupOut = new ZipOutputStream(new FileOutputStream(preRestoreZip))) {
                        addDirectoryToZip(backupOut, new File(saveRoot, "LocalLow"), "LocalLow/");
                        addDirectoryToZip(backupOut, new File(saveRoot, "MyGames"), "MyGames/");
                    }

                    try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(readSide);
                         ZipInputStream zis = new ZipInputStream(in)) {
                        ZipEntry entry;
                        while ((entry = zis.getNextEntry()) != null) {
                            String name = entry.getName().replace('\\', '/');
                            if (name.contains("..") || name.startsWith("/")) {
                                zis.closeEntry();
                                continue; // Zip Slip protection
                            }

                            if ("registry_backup.reg".equalsIgnoreCase(name)) {
                                String regText = readAllUtf8(zis);
                                File userRegFile = findBaseUserReg(context);
                                if (userRegFile != null) {
                                    WineRegistryBackup.importSoftwareKeys(userRegFile, regText);
                                }
                            } else if (name.startsWith("LocalLow/") || name.startsWith("MyGames/")) {
                                File dest = new File(saveRoot, name);
                                String canonicalRoot = saveRoot.getCanonicalPath();
                                String canonicalDest = dest.getCanonicalPath();
                                if (!canonicalDest.startsWith(canonicalRoot + File.separator)) {
                                    zis.closeEntry();
                                    continue;
                                }
                                if (entry.isDirectory()) {
                                    dest.mkdirs();
                                } else {
                                    File parent = dest.getParentFile();
                                    if (parent != null && !parent.isDirectory()) parent.mkdirs();
                                    try (FileOutputStream fos = new FileOutputStream(dest)) {
                                        byte[] buf = new byte[16384];
                                        int n;
                                        while ((n = zis.read(buf)) != -1) {
                                            fos.write(buf, 0, n);
                                        }
                                    }
                                }
                            }
                            zis.closeEntry();
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Save import failed for " + gameId, e);
                }
            }, "PCRuntimeSaveImport-" + gameId).start();

            return writeSide;
        } catch (IOException e) {
            throw new FileNotFoundException("Import pipe failed: " + e.getMessage());
        }
    }

    private File findBaseUserReg(Context context) {
        try {
            Container c = AutoContainerManager.ensureBaseContainer(context);
            if (c != null) {
                return new File(c.getRootDir(), ".wine/user.reg");
            }
            RootFS rootFS = RootFS.find(context);
            return new File(rootFS.getRootDir(), RootFS.WINEPREFIX + "/user.reg");
        } catch (Throwable t) {
            Log.w(TAG, "Failed resolving user.reg", t);
            return null;
        }
    }

    private static void addDirectoryToZip(ZipOutputStream zos, File dir, String prefix) throws IOException {
        if (dir == null || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            String entryName = prefix + child.getName();
            if (child.isDirectory()) {
                addDirectoryToZip(zos, child, entryName + "/");
            } else if (child.isFile()) {
                addFileToZip(zos, child, entryName);
            }
        }
    }

    private static void addFileToZip(ZipOutputStream zos, File file, String entryName) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) != -1) {
                zos.write(buf, 0, n);
            }
        }
        zos.closeEntry();
    }

    private static String readAllUtf8(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toString("UTF-8");
    }

    @Nullable @Override public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection, @Nullable String[] selectionArgs, @Nullable String sortOrder) { return null; }
    @Nullable @Override public String getType(@NonNull Uri uri) { return "application/zip"; }
    @Nullable @Override public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) { return null; }
    @Override public int delete(@NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs) { return 0; }
    @Override public int update(@NonNull Uri uri, @Nullable ContentValues values, @Nullable String selection, @Nullable String[] selectionArgs) { return 0; }
}
