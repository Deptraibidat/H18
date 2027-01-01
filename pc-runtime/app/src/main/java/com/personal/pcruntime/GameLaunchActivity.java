package com.personal.pcruntime;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.winlator.XServerDisplayActivity;
import com.winlator.core.AppUtils;
import com.winlator.xenvironment.RootFSInstaller;

import java.util.concurrent.Executors;

/**
 * Entry point invoked via Explicit Intent (ACTION_LAUNCH_GAME) from H18 Player.
 * Shows the H18 waiting/loading screen while cleaning residual processes,
 * installing rootfs if needed, preparing the auto-container, and starting XServerDisplayActivity.
 */
public class GameLaunchActivity extends AppCompatActivity {
    public static final String ACTION_LAUNCH_GAME = "com.personal.pcruntime.ACTION_LAUNCH_GAME";
    public static final String EXTRA_LAUNCH_START_ELAPSED_MS = "launch_start_elapsed_ms";
    private static final String TAG = "GameLaunchActivity";
    private static final int REQ_STORAGE = 2001;
    private static final int REQ_RUN_GAME = 2002;

    private boolean launchStarted = false;
    private long launchStartElapsedMs = 0L;
    private GameLoadingOverlayView loadingOverlay;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppUtils.hideSystemUI(this);
        AppUtils.keepScreenOn(this);

        launchStartElapsedMs = SystemClock.elapsedRealtime();
        String gameName = getIntent() != null ? getIntent().getStringExtra("game_name") : null;
        loadingOverlay = new GameLoadingOverlayView(this, gameName, launchStartElapsedMs);
        loadingOverlay.setDismissButtonVisible(false);
        loadingOverlay.setStatus("Đang chuẩn bị hệ thống...");
        setContentView(loadingOverlay);
        loadingOverlay.start();

        if (!validateIntent(getIntent())) {
            finishWithError(2, "Missing required launch extras (game_id, exe_path, working_dir).");
            return;
        }

        if (!hasStoragePermission()) {
            updateLoadingStatus("Đang chờ quyền truy cập bộ nhớ...");
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_STORAGE);
            return;
        }

        startLaunchPipeline();
    }

    private void updateLoadingStatus(String text) {
        if (loadingOverlay != null) {
            loadingOverlay.setStatus(text);
        }
    }

    private boolean validateIntent(Intent intent) {
        if (intent == null) return false;
        String gameId = intent.getStringExtra("game_id");
        String exePath = intent.getStringExtra("exe_path");
        String workingDir = intent.getStringExtra("working_dir");
        return isNotBlank(gameId) && isNotBlank(exePath) && isNotBlank(workingDir);
    }

    private boolean hasStoragePermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) {
            if (hasStoragePermission()) {
                startLaunchPipeline();
            } else {
                Toast.makeText(this, "Storage permission is required to launch PC games.", Toast.LENGTH_LONG).show();
                finishWithError(3, "Storage permission denied.");
            }
        }
    }

    private void startLaunchPipeline() {
        if (launchStarted) return;
        launchStarted = true;

        updateLoadingStatus("Đang dọn phiên cũ...");
        SessionCleaner.cleanAll(this);

        updateLoadingStatus("Đang kiểm tra môi trường rootfs...");
        RootFSInstaller.installIfNeeded(this, () -> {
            updateLoadingStatus("Đang chuẩn bị container & game...");
            final Intent incoming = getIntent();
            Executors.newSingleThreadExecutor().execute(() -> {
                try {
                    AutoContainerManager.LaunchPlan plan = AutoContainerManager.prepareLaunch(this, incoming);
                    runOnUiThread(() -> {
                        Intent xIntent = new Intent(this, XServerDisplayActivity.class);
                        xIntent.putExtra("container_id", plan.containerId);
                        xIntent.putExtra("shortcut_path", plan.shortcutPath);
                        xIntent.putExtra("launch_from_launcher", true);
                        xIntent.putExtra("game_id", plan.gameId);
                        xIntent.putExtra("game_name", plan.gameName);
                        xIntent.putExtra(EXTRA_LAUNCH_START_ELAPSED_MS, launchStartElapsedMs);
                        Uri logUri = incoming.getParcelableExtra("log_uri");
                        if (logUri != null) xIntent.putExtra("log_uri", logUri);
                        String customBox64 = incoming.getStringExtra("box64_custom_env");
                        if (customBox64 != null) xIntent.putExtra("box64_custom_env", customBox64);
                        startActivityForResult(xIntent, REQ_RUN_GAME);
                    });
                } catch (Throwable t) {
                    Log.e(TAG, "Failed preparing auto-launch", t);
                    Uri logUri = incoming.getParcelableExtra("log_uri");
                    if (logUri != null) {
                        LogBridge lb = new LogBridge(this, incoming.getStringExtra("game_id"), incoming.getStringExtra("game_name"));
                        java.io.StringWriter sw = new java.io.StringWriter();
                        t.printStackTrace(new java.io.PrintWriter(sw));
                        lb.call("FATAL: AutoContainerManager.prepareLaunch failed");
                        lb.call(sw.toString());
                        lb.appendFooter(1, 0L);
                        lb.flushToUri(this, logUri);
                    }
                    runOnUiThread(() -> finishWithError(1, t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName()));
                }
            });
        }, () -> finishWithError(4, "Failed to install rootfs system files."));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RUN_GAME) {
            SessionCleaner.cleanAll(this);
            Intent result = new Intent();
            if (data != null) {
                result.putExtra("exit_code", data.getIntExtra("exit_code", 0));
                result.putExtra("crashed", data.getBooleanExtra("crashed", false));
                result.putExtra("duration_ms", data.getLongExtra("duration_ms", 0L));
                String summary = data.getStringExtra("error_summary");
                if (summary != null) result.putExtra("error_summary", summary);
            } else {
                result.putExtra("exit_code", -1);
                result.putExtra("crashed", true);
                result.putExtra("duration_ms", 0L);
                result.putExtra("error_summary", "PCRuntime session closed unexpectedly.");
            }
            setResult(Activity.RESULT_OK, result);
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        if (loadingOverlay != null) loadingOverlay.dismiss();
        super.onDestroy();
    }

    private void finishWithError(int exitCode, String message) {
        Intent result = new Intent();
        result.putExtra("exit_code", exitCode);
        result.putExtra("crashed", true);
        result.putExtra("duration_ms", 0L);
        result.putExtra("error_summary", message);
        setResult(Activity.RESULT_OK, result);
        finish();
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
