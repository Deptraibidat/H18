package com.personal.pcruntime;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.winlator.box64.Box64Preset;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.container.DXWrappers;
import com.winlator.container.GraphicsDrivers;
import com.winlator.container.ShortcutCreator;
import com.winlator.core.AppUtils;
import com.winlator.core.DefaultVersion;
import com.winlator.core.EnvVars;
import com.winlator.core.FileUtils;
import com.winlator.core.KeyValueSet;
import com.winlator.core.StringUtils;
import com.winlator.core.WineInfo;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.Map;

/**
 * Automatically ensures a reusable base container (Container-1), maps the game folder
 * to drive G:, isolates per-game save directories, and writes a dynamic .desktop shortcut
 * matching the Launcher Intent extras so users never manually create containers.
 */
public final class AutoContainerManager {
    private static final String TAG = "AutoContainerManager";

    public static final class LaunchPlan {
        public final int containerId;
        public final String shortcutPath;
        public final String gameId;
        public final String gameName;

        public LaunchPlan(int containerId, String shortcutPath, String gameId, String gameName) {
            this.containerId = containerId;
            this.shortcutPath = shortcutPath;
            this.gameId = gameId;
            this.gameName = gameName;
        }
    }

    private AutoContainerManager() {}

    public static String sanitizeId(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "default_game";
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    public static File getGameSaveRoot(Context context, String gameId) {
        File root = new File(context.getFilesDir(), "game_saves/" + sanitizeId(gameId));
        File localLow = new File(root, "LocalLow");
        File myGames = new File(root, "MyGames");
        if (!localLow.isDirectory()) localLow.mkdirs();
        if (!myGames.isDirectory()) myGames.mkdirs();
        return root;
    }

    public static String migrateLegacyEnvVars(String currentEnvVars) {
        if (currentEnvVars == null || currentEnvVars.trim().isEmpty()) {
            return Container.DEFAULT_ENV_VARS;
        }
        EnvVars env = new EnvVars();
        for (String token : currentEnvVars.trim().split("\\s+")) {
            int eq = token.indexOf('=');
            if (eq <= 0) continue;
            String key = token.substring(0, eq);
            String value = token.substring(eq + 1);
            if (key.equals("TU_DEBUG") && value.equals("noconform")) {
                continue;
            }
            if (key.equals("TU_DEBUG") && value.contains("noconform")) {
                java.util.ArrayList<String> kept = new java.util.ArrayList<>();
                for (String part : value.split(",")) {
                    if (!part.trim().isEmpty() && !part.trim().equals("noconform")) {
                        kept.add(part.trim());
                    }
                }
                if (kept.isEmpty()) continue;
                value = String.join(",", kept);
            }
            if (key.equals("MESA_VK_WSI_PRESENT_MODE") && value.equalsIgnoreCase("mailbox")) {
                continue;
            }
            if (key.equals("MESA_SHADER_CACHE_MAX_SIZE") && value.equalsIgnoreCase("1G")) {
                value = "512M";
            }
            env.put(key, value);
        }
        if (!env.has("WINE_LARGE_ADDRESS_AWARE")) env.put("WINE_LARGE_ADDRESS_AWARE", "1");
        if (!env.has("DXVK_STATE_CACHE")) env.put("DXVK_STATE_CACHE", "1");
        if (!env.has("VK_LOADER_DEBUG")) env.put("VK_LOADER_DEBUG", "none");
        if (!env.has("MESA_SHADER_CACHE_DISABLE")) env.put("MESA_SHADER_CACHE_DISABLE", "false");
        if (!env.has("MESA_SHADER_CACHE_MAX_SIZE")) env.put("MESA_SHADER_CACHE_MAX_SIZE", "512M");
        return env.toString();
    }

    public static Container ensureBaseContainer(Context context) {
        ContainerManager manager = new ContainerManager(context);
        if (!manager.getContainers().isEmpty()) {
            Container c = manager.getContainerById(1);
            if (c == null) c = manager.getContainers().get(0);
            boolean updated = false;
            if (c.getCPUList() == null || c.getCPUList().trim().isEmpty()) {
                String perfCpus = CpuTopologyHelper.detectPerformanceCpuList();
                c.setCPUList(perfCpus);
                c.setCPUListWoW64(perfCpus);
                updated = true;
            }
            if (c.getStartupSelection() != Container.STARTUP_SELECTION_AGGRESSIVE) {
                c.setStartupSelection(Container.STARTUP_SELECTION_AGGRESSIVE);
                updated = true;
            }
            if (WineInfo.isMainWineVersion(c.getWineVersion())
                    && !WineInfo.MAIN_WINE_INFO.identifier().equals(c.getWineVersion())) {
                c.setWineVersion(WineInfo.MAIN_WINE_INFO.identifier());
                updated = true;
            }
            String currentEnv = c.getEnvVars();
            String migratedEnv = migrateLegacyEnvVars(currentEnv);
            if (!migratedEnv.equals(currentEnv)) {
                c.setEnvVars(migratedEnv);
                updated = true;
            }
            if (updated) c.saveData();
            manager.activateContainer(c);
            return c;
        }

        String perfCpus = CpuTopologyHelper.detectPerformanceCpuList();
        JSONObject data = new JSONObject();
        try {
            data.put("name", "AutoBase");
            data.put("screenSize", "1280x720");
            data.put("graphicsDriver", GraphicsDrivers.getDefaultDriver(context));
            data.put("dxwrapper", DXWrappers.DXVK);
            data.put("audioDriver", Container.DEFAULT_AUDIO_DRIVER);
            data.put("audioDriverConfig", "performanceMode=1,volume=1.0,latencyMillis=24");
            data.put("wincomponents", Container.DEFAULT_WINCOMPONENTS);
            data.put("drives", Container.DEFAULT_DRIVES);
            data.put("wineVersion", WineInfo.MAIN_WINE_INFO.identifier());
            data.put("box64Preset", Box64Preset.UNITY_MONO);
            data.put("startupSelection", Container.STARTUP_SELECTION_AGGRESSIVE);
            data.put("cpuList", perfCpus);
            data.put("cpuListWoW64", perfCpus);
        } catch (JSONException e) {
            Log.e(TAG, "Failed constructing base container JSON", e);
        }

        Container created = manager.createContainer(data);
        if (created != null) {
            manager.activateContainer(created);
        }
        return created;
    }

    public static void bindGameSaves(Context context, Container container, String gameId) {
        if (container == null) return;
        File saveRoot = getGameSaveRoot(context, gameId);
        File localLowTarget = new File(saveRoot, "LocalLow");
        File myGamesTarget = new File(saveRoot, "MyGames");

        File userDir = container.getUserDir();
        replaceWithSymlink(new File(userDir, "AppData/LocalLow"), localLowTarget);
        replaceWithSymlink(new File(userDir, "Documents/My Games"), myGamesTarget);
    }

    private static void replaceWithSymlink(File linkPath, File targetDir) {
        if (!targetDir.isDirectory()) targetDir.mkdirs();
        File parent = linkPath.getParentFile();
        if (parent != null && !parent.isDirectory()) parent.mkdirs();

        try {
            if (linkPath.exists() || FileUtils.isSymlink(linkPath)) {
                if (FileUtils.isSymlink(linkPath)) {
                    linkPath.delete();
                } else if (linkPath.isDirectory()) {
                    // Migrate any existing files once so saves are never lost.
                    File[] children = linkPath.listFiles();
                    if (children != null && children.length > 0 && isDirEmpty(targetDir)) {
                        FileUtils.copy(linkPath, targetDir);
                    }
                    FileUtils.delete(linkPath);
                } else {
                    linkPath.delete();
                }
            }
            FileUtils.symlink(targetDir.getAbsolutePath(), linkPath.getAbsolutePath());
        } catch (Throwable t) {
            Log.w(TAG, "Failed binding save symlink " + linkPath + " -> " + targetDir, t);
        }
    }

    private static boolean isDirEmpty(File dir) {
        File[] list = dir.listFiles();
        return list == null || list.length == 0;
    }

    public static String buildDesktopExecLine(String dosExePath) {
        return "Exec=env wine " + ShortcutCreator.escapeDesktopExecPath(dosExePath);
    }

    public static LaunchPlan prepareLaunch(Context context, Intent launchIntent) {
        String gameId = launchIntent.getStringExtra("game_id");
        String gameName = launchIntent.getStringExtra("game_name");
        String exePath = launchIntent.getStringExtra("exe_path");
        String workingDir = launchIntent.getStringExtra("working_dir");
        if (gameName == null || gameName.trim().isEmpty()) {
            gameName = FileUtils.getBasename(exePath != null ? exePath : "Game");
        }

        if (exePath == null || exePath.trim().isEmpty()) {
            throw new IllegalArgumentException("exe_path is empty.");
        }
        File exeFile = new File(exePath);
        File workDirFile = (workingDir != null && !workingDir.trim().isEmpty()) ? new File(workingDir) : exeFile.getParentFile();
        if (!exeFile.isFile() || !exeFile.canRead() || (workDirFile != null && !workDirFile.isDirectory())) {
            throw new IllegalStateException(
                    "PCRuntime cannot access game file: " + exePath
                            + " (exeExists=" + exeFile.exists()
                            + ", isFile=" + exeFile.isFile()
                            + ", canRead=" + exeFile.canRead()
                            + ", dirExists=" + (workDirFile != null && workDirFile.exists())
                            + ", dirIsDir=" + (workDirFile != null && workDirFile.isDirectory()) + ")"
            );
        }

        Container container = ensureBaseContainer(context);
        if (container == null) {
            throw new IllegalStateException("Failed to create or load base container.");
        }

        // Normalize drive mapping: preserve D: and E:, map game folder to G:
        String cleanWorkDir = workingDir != null ? workingDir.replaceAll("/+$", "") : "";
        String drives = "D:" + AppUtils.DIRECTORY_DOWNLOADS
                + "E:" + AppUtils.INTERNAL_STORAGE
                + (!cleanWorkDir.isEmpty() ? "G:" + cleanWorkDir : "");
        container.setDrives(drives);
        container.saveData();

        bindGameSaves(context, container, gameId);

        // Compute DOS path on drive G: whenever exePath resides inside workingDir
        String dosExePath;
        if (!cleanWorkDir.isEmpty() && exePath != null && exePath.startsWith(cleanWorkDir)) {
            String rel = exePath.substring(cleanWorkDir.length()).replaceAll("^/+", "");
            dosExePath = "G:\\" + rel.replace('/', '\\');
        } else {
            dosExePath = exePath != null ? exePath : "C:\\windows\\wfm.exe";
        }

        String resolution = nonEmpty(launchIntent.getStringExtra("resolution"), "1280x720");
        String graphicsDriverExtra = nonEmpty(launchIntent.getStringExtra("graphics_driver"), "turnip").toLowerCase();
        String graphicsDriver = graphicsDriverExtra.equals(GraphicsDrivers.VORTEK)
                ? GraphicsDrivers.VORTEK + "," + GraphicsDrivers.DEFAULT_OPENGL_DRIVER
                : GraphicsDrivers.TURNIP + "," + GraphicsDrivers.DEFAULT_OPENGL_DRIVER;

        String dxWrapperExtra = nonEmpty(launchIntent.getStringExtra("dx_wrapper"), "dxvk").toLowerCase();
        String dxvkVersion = nonEmpty(launchIntent.getStringExtra("dxvk_version"), DefaultVersion.MAJOR_DXVK);
        int fpsLimit = Math.max(0, launchIntent.getIntExtra("fps_limit", 0));
        int hudMode = Math.max(0, Math.min(2, launchIntent.getIntExtra("hud_mode", 0)));
        container.setHUDMode((byte) hudMode);
        container.saveData();

        String dxWrapper;
        String dxWrapperConfig;
        if (dxWrapperExtra.equals(DXWrappers.WINED3D)) {
            dxWrapper = DXWrappers.WINED3D;
            dxWrapperConfig = "version=" + DefaultVersion.WINED3D;
        } else {
            dxWrapper = DXWrappers.DXVK;
            String dxvkPart = fpsLimit > 0
                    ? "version=" + dxvkVersion + ",framerate=" + fpsLimit
                    : "version=" + dxvkVersion;
            dxWrapperConfig = dxvkPart + "|version=" + DefaultVersion.VKD3D;
        }

        String box64Preset = nonEmpty(launchIntent.getStringExtra("box64_preset"), Box64Preset.UNITY_MONO);
        String execArgs = launchIntent.getStringExtra("exec_args");
        if (execArgs == null) execArgs = "";
        boolean forceFullscreen = launchIntent.getBooleanExtra("force_fullscreen", true);
        boolean isUnityGame = UnityPointerShimManager.isUnityGameDir(workDirFile);
        if (isUnityGame && forceFullscreen) {
            execArgs = UnityPointerShimManager.appendUnityFullscreenArgs(execArgs, resolution);
            forceFullscreen = false;
        }
        String controlProfileId = launchIntent.getStringExtra("control_profile_id");
        String extraEnvJson = launchIntent.getStringExtra("extra_env_vars");
        String customBox64Json = launchIntent.getStringExtra("box64_custom_env");

        EnvVars envVars = new EnvVars();
        if (fpsLimit > 0) {
            envVars.put("DXVK_FRAME_RATE", String.valueOf(fpsLimit));
        }
        if (extraEnvJson != null && !extraEnvJson.trim().isEmpty()) {
            Map<String, String> parsed = UnityPresetProvider.parseFlatJsonMap(extraEnvJson);
            for (Map.Entry<String, String> entry : parsed.entrySet()) {
                envVars.put(entry.getKey(), entry.getValue());
            }
        }
        if (Box64Preset.CUSTOM.equalsIgnoreCase(box64Preset) && customBox64Json != null && !customBox64Json.trim().isEmpty()) {
            Map<String, String> parsed = UnityPresetProvider.parseFlatJsonMap(customBox64Json);
            for (Map.Entry<String, String> entry : parsed.entrySet()) {
                envVars.put(entry.getKey(), entry.getValue());
            }
        }
        // Wine 11.23 natively implements WM_POINTER / EnableMouseInPointer:
        // remove any stale Option 1 h18_ptrshim version.dll (only if our marker matches).
        UnityPointerShimManager.cleanupStaleShim(workDirFile);

        File desktopDir = new File(container.getUserDir(), "Desktop");
        if (!desktopDir.isDirectory()) desktopDir.mkdirs();
        File shortcutFile = new File(desktopDir, ".auto_launch_" + sanitizeId(gameId) + ".desktop");

        StringBuilder content = new StringBuilder();
        content.append("[Desktop Entry]\n");
        content.append("Name=").append(gameName).append('\n');
        content.append(buildDesktopExecLine(dosExePath)).append('\n');
        content.append("Type=Application\n");
        content.append("StartupWMClass=").append(FileUtils.getName(exePath)).append('\n');
        content.append("\n[Extra Data]\n");
        content.append("screenSize=").append(resolution).append('\n');
        content.append("graphicsDriver=").append(graphicsDriver).append('\n');
        if (graphicsDriverExtra.equals(GraphicsDrivers.VORTEK) && fpsLimit > 0) {
            content.append("graphicsDriverConfig=framerate=").append(fpsLimit).append("|\n");
        }
        content.append("dxwrapper=").append(dxWrapper).append('\n');
        content.append("dxwrapperConfig=").append(dxWrapperConfig).append('\n');
        content.append("box64Preset=").append(box64Preset).append('\n');
        content.append("forceFullscreen=").append(forceFullscreen ? "1" : "0").append('\n');
        if (!execArgs.trim().isEmpty()) {
            content.append("execArgs=").append(execArgs.trim()).append('\n');
        }
        if (!envVars.isEmpty()) {
            content.append("envVars=").append(envVars.toString()).append('\n');
        }
        if (controlProfileId != null && !controlProfileId.trim().isEmpty()) {
            content.append("controlsProfile=").append(controlProfileId.trim()).append('\n');
        }
        // Keep a marker so XServerDisplayActivity recognizes auto-launch sessions cleanly.
        content.append("autoLaunchGameId=").append(sanitizeId(gameId)).append('\n');

        FileUtils.writeString(shortcutFile, content.toString());
        return new LaunchPlan(container.id, shortcutFile.getAbsolutePath(), gameId, gameName);
    }

    private static String nonEmpty(String value, String fallback) {
        return value != null && !value.trim().isEmpty() ? value.trim() : fallback;
    }
}
