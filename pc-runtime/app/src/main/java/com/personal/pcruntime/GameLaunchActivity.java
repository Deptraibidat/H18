package com.personal.pcruntime;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.winlator.R;
import com.winlator.XServerDisplayActivity;
import com.winlator.core.AppUtils;
import com.winlator.xenvironment.RootFSInstaller;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Entry point invoked via Explicit Intent (ACTION_LAUNCH_GAME) from H18 Player.
 * Shows a pure-black OLED AOD loading screen while cleaning residual processes,
 * installing rootfs if needed, preparing the auto-container, and starting XServerDisplayActivity.
 */
public class GameLaunchActivity extends AppCompatActivity {
    public static final String ACTION_LAUNCH_GAME = "com.personal.pcruntime.ACTION_LAUNCH_GAME";
    private static final String TAG = "GameLaunchActivity";
    private static final int REQ_STORAGE = 2001;
    private static final int REQ_RUN_GAME = 2002;

    private boolean launchStarted = false;
    private TextView aodClockView;
    private TextView aodStatusView;
    private final Handler aodHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            if (aodClockView != null) {
                aodClockView.setText(clockFmt.format(new Date()));
            }
            aodHandler.postDelayed(this, 15000L);
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppUtils.hideSystemUI(this);
        AppUtils.keepScreenOn(this);

        String gameName = getIntent() != null ? getIntent().getStringExtra("game_name") : null;
        setContentView(buildAodLaunchView(gameName));
        aodHandler.post(clockTick);

        if (!validateIntent(getIntent())) {
            finishWithError(2, "Missing required launch extras (game_id, exe_path, working_dir).");
            return;
        }

        if (!hasStoragePermission()) {
            updateAodStatus("Đang chờ quyền truy cập bộ nhớ...");
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_STORAGE);
            return;
        }

        startLaunchPipeline();
    }

    private FrameLayout buildAodLaunchView(@Nullable String gameName) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(48, 32, 48, 32);

        float density = getResources().getDisplayMetrics().density;
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams((int) (56 * density), (int) (56 * density));
        logoLp.bottomMargin = (int) (16 * density);
        center.addView(logo, logoLp);

        aodClockView = new TextView(this);
        aodClockView.setText(clockFmt.format(new Date()));
        aodClockView.setTextSize(34f);
        aodClockView.setTextColor(Color.parseColor("#9AA5B1"));
        aodClockView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        aodClockView.setGravity(Gravity.CENTER);
        center.addView(aodClockView);

        TextView badge = new TextView(this);
        badge.setText("H18 AOD · LAUNCHING");
        badge.setTextSize(11f);
        badge.setTextColor(Color.parseColor("#4DB8FF"));
        badge.setTypeface(Typeface.MONOSPACE);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(0, (int) (4 * density), 0, (int) (18 * density));
        center.addView(badge);

        TextView title = new TextView(this);
        title.setText(isNotBlank(gameName) ? gameName : "H18 PC Runtime");
        title.setTextSize(16f);
        title.setTextColor(Color.parseColor("#F2F5F7"));
        title.setGravity(Gravity.CENTER);
        center.addView(title);

        aodStatusView = new TextView(this);
        aodStatusView.setText("Đang chuẩn bị hệ thống...");
        aodStatusView.setTextSize(12f);
        aodStatusView.setTextColor(Color.parseColor("#9AA5B1"));
        aodStatusView.setGravity(Gravity.CENTER);
        aodStatusView.setPadding(0, (int) (8 * density), 0, 0);
        center.addView(aodStatusView);

        root.addView(center, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        ));
        return root;
    }

    private void updateAodStatus(String text) {
        runOnUiThread(() -> {
            if (aodStatusView != null) aodStatusView.setText(text);
        });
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

        updateAodStatus("Đang dọn phiên cũ...");
        SessionCleaner.cleanAll(this);

        updateAodStatus("Đang kiểm tra môi trường rootfs...");
        RootFSInstaller.installIfNeeded(this, () -> {
            updateAodStatus("Đang khởi chạy game...");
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
        aodHandler.removeCallbacks(clockTick);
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
