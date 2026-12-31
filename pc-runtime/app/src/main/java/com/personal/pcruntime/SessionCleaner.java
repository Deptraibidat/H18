package com.personal.pcruntime;

import android.content.Context;
import android.util.Log;

import com.winlator.core.FileUtils;
import com.winlator.core.ProcessHelper;
import com.winlator.xconnector.UnixSocketConfig;
import com.winlator.xenvironment.RootFS;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Cleans up residual Wine/Box64/PulseAudio child processes and stale Unix sockets
 * before launching a new session and after a session finishes, preventing 2nd-launch crashes.
 */
public final class SessionCleaner {
    private static final String TAG = "SessionCleaner";

    private SessionCleaner() {}

    public static void cleanAll(Context context) {
        try {
            List<ProcessHelper.PStat> procs = ProcessHelper.getChildProcesses();
            for (ProcessHelper.PStat p : procs) {
                String name = p.name == null ? "" : p.name.toLowerCase(Locale.ROOT);
                String shortName = p.shortName == null ? "" : p.shortName.toLowerCase(Locale.ROOT);
                if (name.contains("wine") || name.contains("box64") || name.contains("pulse")
                        || name.contains(".exe") || shortName.contains("wine")
                        || shortName.contains("box64") || shortName.contains("pulse")) {
                    try {
                        ProcessHelper.killProcess(p.pid);
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error killing residual processes", t);
        }

        try {
            RootFS rootFS = RootFS.find(context);
            File rootDir = rootFS.getRootDir();
            if (rootDir != null && rootDir.isDirectory()) {
                File tmpDir = rootFS.getTmpDir();
                if (tmpDir != null && tmpDir.isDirectory()) {
                    FileUtils.clear(tmpDir);
                }

                String[] sockets = {
                        UnixSocketConfig.XSERVER_PATH,
                        UnixSocketConfig.SYSVSHM_SERVER_PATH,
                        UnixSocketConfig.ALSA_SERVER_PATH,
                        UnixSocketConfig.PULSE_SERVER_PATH,
                        UnixSocketConfig.VORTEK_SERVER_PATH
                };
                for (String rel : sockets) {
                    File socketFile = new File(rootDir, rel);
                    if (socketFile.exists()) {
                        socketFile.delete();
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error cleaning temp sockets", t);
        }
    }
}
