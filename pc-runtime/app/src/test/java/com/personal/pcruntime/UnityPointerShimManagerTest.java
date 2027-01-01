package com.personal.pcruntime;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UnityPointerShimManagerTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void needsShimDetectsApiAcrossBufferBoundary() throws Exception {
        File gameDir = temp.newFolder("unity6");
        File unityPlayer = new File(gameDir, "UnityPlayer.dll");
        byte[] prefix = new byte[65530];
        Arrays.fill(prefix, (byte) 'A');
        byte[] needle = "EnableMouseInPointer".getBytes(StandardCharsets.US_ASCII);
        byte[] suffix = "tail".getBytes(StandardCharsets.US_ASCII);

        try (FileOutputStream fos = new FileOutputStream(unityPlayer)) {
            fos.write(prefix);
            fos.write(needle);
            fos.write(suffix);
        }

        assertTrue(UnityPointerShimManager.isUnityGameDir(gameDir));
        assertTrue(UnityPointerShimManager.needsUnityPointerShim(gameDir));
    }

    @Test
    public void needsShimReturnsFalseWithoutApiOrUnityPlayer() throws Exception {
        File emptyDir = temp.newFolder("not_unity");
        assertFalse(UnityPointerShimManager.isUnityGameDir(emptyDir));
        assertFalse(UnityPointerShimManager.needsUnityPointerShim(emptyDir));

        File oldUnityDir = temp.newFolder("unity2022");
        File unityPlayer = new File(oldUnityDir, "UnityPlayer.dll");
        try (FileOutputStream fos = new FileOutputStream(unityPlayer)) {
            fos.write("RegisterRawInputDevices only".getBytes(StandardCharsets.US_ASCII));
        }

        assertTrue(UnityPointerShimManager.isUnityGameDir(oldUnityDir));
        assertFalse(UnityPointerShimManager.needsUnityPointerShim(oldUnityDir));
    }

    @Test
    public void isSafeToWriteShimProtectsThirdPartyDll() throws Exception {
        File gameDir = temp.newFolder("shim_safety");
        File target = new File(gameDir, UnityPointerShimManager.SHIM_FILENAME);
        assertTrue(UnityPointerShimManager.isSafeToWriteShim(target));

        try (FileOutputStream fos = new FileOutputStream(target)) {
            fos.write("Third-party mod DLL without marker".getBytes(StandardCharsets.US_ASCII));
        }
        assertFalse(UnityPointerShimManager.isSafeToWriteShim(target));

        try (FileOutputStream fos = new FileOutputStream(target)) {
            fos.write("prefix H18_PTRSHIM_MARKER_V1 suffix".getBytes(StandardCharsets.US_ASCII));
        }
        assertTrue(UnityPointerShimManager.isSafeToWriteShim(target));
    }

    @Test
    public void mergeDllOverridesAppendsWithoutDuplicating() {
        assertEquals("version=n,b", UnityPointerShimManager.mergeDllOverrides("", "version=n,b"));
        assertEquals("version=n,b", UnityPointerShimManager.mergeDllOverrides(null, "version=n,b"));
        assertEquals("mscoree,mshtml=d;version=n,b",
                UnityPointerShimManager.mergeDllOverrides("mscoree,mshtml=d", "version=n,b"));
        assertEquals("mscoree,mshtml=d;version=n",
                UnityPointerShimManager.mergeDllOverrides("mscoree,mshtml=d;version=n", "version=n,b"));
        assertEquals("VERSION=n,b",
                UnityPointerShimManager.mergeDllOverrides("VERSION=n,b", "version=n,b"));
    }

    @Test
    public void cleanupStaleShimRemovesOnlyH18Shim() throws Exception {
        File thirdPartyDir = temp.newFolder("third_party");
        File thirdPartyDll = new File(thirdPartyDir, UnityPointerShimManager.SHIM_FILENAME);
        try (FileOutputStream fos = new FileOutputStream(thirdPartyDll)) {
            fos.write("BepInEx or custom mod DLL".getBytes(StandardCharsets.US_ASCII));
        }
        assertFalse(UnityPointerShimManager.cleanupStaleShim(thirdPartyDir));
        assertTrue(thirdPartyDll.isFile());

        File h18Dir = temp.newFolder("h18_shim");
        File h18Dll = new File(h18Dir, UnityPointerShimManager.SHIM_FILENAME);
        try (FileOutputStream fos = new FileOutputStream(h18Dll)) {
            fos.write("header H18_PTRSHIM_MARKER_V1 footer".getBytes(StandardCharsets.US_ASCII));
        }
        assertTrue(UnityPointerShimManager.cleanupStaleShim(h18Dir));
        assertFalse(h18Dll.exists());
    }

    @Test
    public void wineInfoRecognizesWine11AndLegacyCustomAsMain() {
        assertEquals("11.23", com.winlator.core.WineInfo.MAIN_WINE_VERSION);
        assertTrue(com.winlator.core.WineInfo.isMainWineVersion(null));
        assertTrue(com.winlator.core.WineInfo.isMainWineVersion("wine-11.23-custom"));
        assertTrue(com.winlator.core.WineInfo.isMainWineVersion("wine-10.10-custom"));
        assertFalse(com.winlator.core.WineInfo.isMainWineVersion("wine-9.20-staging"));
    }

    @Test
    public void appendUnityFullscreenArgsRespectsExistingFlags() {
        assertEquals("-screen-fullscreen 1 -screen-width 960 -screen-height 540",
                UnityPointerShimManager.appendUnityFullscreenArgs("", "960x540"));
        assertEquals("-force-d3d11 -screen-fullscreen 1 -screen-width 1280 -screen-height 720",
                UnityPointerShimManager.appendUnityFullscreenArgs("-force-d3d11", "1280x720"));
        assertEquals("-screen-fullscreen 0 -screen-width 800 -screen-height 600",
                UnityPointerShimManager.appendUnityFullscreenArgs("-screen-fullscreen 0 -screen-width 800 -screen-height 600", "1280x720"));
        assertEquals("-screen-width 1024",
                UnityPointerShimManager.appendUnityFullscreenArgs("-screen-width 1024", "1280x720"));
        assertEquals("-force-vulkan",
                UnityPointerShimManager.appendUnityFullscreenArgs("-force-vulkan", "invalid"));
    }
}
