package com.winlator.contentdialog;

import com.personal.pcruntime.AutoContainerManager;
import com.winlator.container.Container;
import com.winlator.core.EnvVars;
import com.winlator.core.GPUHelper;
import com.winlator.core.KeyValueSet;

import org.junit.Test;

import static org.junit.Assert.*;

public class GraphicsPerfTuningTest {

    @Test
    public void containerDefaultEnvVarsAreSafeAndParseCleanly() {
        EnvVars env = new EnvVars(Container.DEFAULT_ENV_VARS);
        assertFalse(Container.DEFAULT_ENV_VARS.contains("noconform"));
        assertFalse(Container.DEFAULT_ENV_VARS.contains("mailbox"));
        assertEquals("512M", env.get("MESA_SHADER_CACHE_MAX_SIZE"));
        assertEquals("1", env.get("WINE_LARGE_ADDRESS_AWARE"));
        assertEquals("1", env.get("DXVK_STATE_CACHE"));
        assertEquals("none", env.get("VK_LOADER_DEBUG"));
    }

    @Test
    public void turnipDefaultsUseFifoMemoryCapAndSafeAdreno735DebugFlags() {
        EnvVars env = new EnvVars();
        TurnipConfigDialog.applyEnvVars((short) 735, new KeyValueSet(), env);
        assertEquals("2048", env.get("TU_OVERRIDE_HEAP_SIZE"));
        assertEquals("1", env.get("MESA_VK_WSI_NATIVE_MEM_IMPORTED"));
        assertEquals("fifo", env.get("MESA_VK_WSI_PRESENT_MODE"));
        assertEquals("deck_emu", env.get("TU_DEBUG"));
        assertFalse(env.get("TU_DEBUG").contains("noconform"));
    }

    @Test
    public void turnipAppliesSysmemAndGmemPerAdrenoModelAndHonorsOverrides() {
        EnvVars env740 = new EnvVars();
        TurnipConfigDialog.applyEnvVars((short) 740, new KeyValueSet("maxDeviceMemory=4096,presentMode=1"), env740);
        assertEquals("4096", env740.get("TU_OVERRIDE_HEAP_SIZE"));
        assertEquals("mailbox", env740.get("MESA_VK_WSI_PRESENT_MODE"));
        assertTrue(env740.get("TU_DEBUG").contains("sysmem"));
        assertTrue(env740.get("TU_DEBUG").contains("deck_emu"));

        EnvVars env720 = new EnvVars();
        TurnipConfigDialog.applyEnvVars((short) 720, new KeyValueSet("presentMode=99"), env720);
        assertEquals("fifo", env720.get("MESA_VK_WSI_PRESENT_MODE"));
        assertTrue(env720.get("TU_DEBUG").contains("gmem"));
        assertTrue(env720.get("TU_DEBUG").contains("deck_emu"));
    }

    @Test
    public void vortekDefaultsToFifo() throws Exception {
        assertEquals(GPUHelper.VkPresentMode.FIFO, TurnipConfigDialog.DEFAULT_PRESENT_MODE);
        // VortekConfigDialog.<clinit> initializes VortekRendererComponent (native libvortekrenderer),
        // which cannot load on a JVM host test runner. Verify the declared default constant directly.
        java.io.File src = new java.io.File("src/main/java/com/winlator/contentdialog/VortekConfigDialog.java");
        assertTrue("Expected VortekConfigDialog.java at " + src.getAbsolutePath(), src.isFile());
        String text = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text.contains("DEFAULT_PRESENT_MODE = GPUHelper.VkPresentMode.FIFO;"));
    }

    @Test
    public void dxvkConfigCapsVramAndCompilerThreadsByDefault() {
        String def = DXVKConfigDialog.getDXVKConfigContent(new KeyValueSet());
        assertTrue(def.contains("dxgi.maxDeviceMemory = 2048"));
        assertTrue(def.contains("dxgi.maxSharedMemory = 2048"));
        assertTrue(def.contains("dxvk.numCompilerThreads = 2"));

        String custom = DXVKConfigDialog.getDXVKConfigContent(new KeyValueSet("maxDeviceMemory=4096,framerate=60"));
        assertTrue(custom.contains("dxgi.maxDeviceMemory = 4096"));
        assertTrue(custom.contains("dxgi.maxSharedMemory = 4096"));
        assertTrue(custom.contains("dxgi.maxFrameRate = 60"));
        assertTrue(custom.contains("d3d9.maxFrameRate = 60"));
        assertTrue(custom.contains("dxvk.numCompilerThreads = 2"));
    }

    @Test
    public void migrateLegacyEnvVarsStripsNoconformAndMailboxWithoutBreakingEnvVars() {
        String legacy = "ZINK_DESCRIPTORS=lazy  MESA_SHADER_CACHE_MAX_SIZE=1G  MESA_VK_WSI_PRESENT_MODE=mailbox  TU_DEBUG=noconform  FOO=bar";
        String migrated = AutoContainerManager.migrateLegacyEnvVars(legacy);
        assertFalse(migrated.contains("noconform"));
        assertFalse(migrated.contains("mailbox"));

        EnvVars parsed = new EnvVars(migrated);
        assertEquals("512M", parsed.get("MESA_SHADER_CACHE_MAX_SIZE"));
        assertEquals("bar", parsed.get("FOO"));
        assertEquals("1", parsed.get("WINE_LARGE_ADDRESS_AWARE"));
        assertEquals("1", parsed.get("DXVK_STATE_CACHE"));
        assertEquals("none", parsed.get("VK_LOADER_DEBUG"));
        assertEquals("", parsed.get("TU_DEBUG"));
        assertEquals("", parsed.get("MESA_VK_WSI_PRESENT_MODE"));
    }

    @Test
    public void migrateLegacyEnvVarsPreservesOtherTuDebugFlags() {
        String migrated = AutoContainerManager.migrateLegacyEnvVars("TU_DEBUG=sysmem,noconform,deck_emu");
        EnvVars parsed = new EnvVars(migrated);
        assertEquals("sysmem,deck_emu", parsed.get("TU_DEBUG"));
    }
}
