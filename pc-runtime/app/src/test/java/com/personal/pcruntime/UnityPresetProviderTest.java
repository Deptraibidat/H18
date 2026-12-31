package com.personal.pcruntime;

import com.winlator.core.StringUtils;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class UnityPresetProviderTest {
    @Test
    public void testUnityMonoDefaults() {
        Map<String, String> env = UnityPresetProvider.getPresetEnv(UnityPresetProvider.PRESET_UNITY_MONO, null);
        assertEquals("1", env.get("BOX64_DYNAREC_STRONGMEM"));
        assertEquals("1", env.get("BOX64_DYNAREC_WEAKBARRIER"));
        assertEquals("1", env.get("BOX64_DYNAREC_SAFEFLAGS"));
        assertEquals("1", env.get("BOX64_DYNAREC_FASTNAN"));
        assertEquals("1", env.get("BOX64_DYNAREC_FASTROUND"));
        assertEquals("0", env.get("BOX64_DYNAREC_X87DOUBLE"));
        assertEquals("1", env.get("BOX64_DYNAREC_BIGBLOCK"));
        assertEquals("256", env.get("BOX64_DYNAREC_FORWARD"));
        assertEquals("1", env.get("BOX64_DYNAREC_CALLRET"));
        assertEquals("1", env.get("BOX64_DYNAREC_NATIVEFLAGS"));
        assertEquals("1", env.get("BOX64_DYNAREC_WAIT"));
    }

    @Test
    public void testUnityIl2cppDefaults() {
        Map<String, String> env = UnityPresetProvider.getPresetEnv(UnityPresetProvider.PRESET_UNITY_IL2CPP, null);
        assertEquals("1", env.get("BOX64_DYNAREC_STRONGMEM"));
        assertEquals("2", env.get("BOX64_DYNAREC_WEAKBARRIER"));
        assertEquals("1", env.get("BOX64_DYNAREC_SAFEFLAGS"));
        assertEquals("2", env.get("BOX64_DYNAREC_BIGBLOCK"));
        assertEquals("512", env.get("BOX64_DYNAREC_FORWARD"));
        assertEquals("1", env.get("BOX64_DYNAREC_CALLRET"));
        assertEquals("1", env.get("BOX64_DYNAREC_NATIVEFLAGS"));
        assertEquals("1", env.get("BOX64_DYNAREC_WAIT"));
    }

    @Test
    public void testStabilityAndPerformance() {
        Map<String, String> stab = UnityPresetProvider.getPresetEnv(UnityPresetProvider.PRESET_STABILITY, null);
        assertEquals("2", stab.get("BOX64_DYNAREC_STRONGMEM"));
        assertEquals("2", stab.get("BOX64_DYNAREC_SAFEFLAGS"));
        assertEquals("0", stab.get("BOX64_DYNAREC_CALLRET"));
        assertEquals("1", stab.get("BOX64_DYNAREC_WAIT"));

        Map<String, String> perf = UnityPresetProvider.getPresetEnv(UnityPresetProvider.PRESET_PERFORMANCE, null);
        assertEquals("0", perf.get("BOX64_DYNAREC_STRONGMEM"));
        assertEquals("2", perf.get("BOX64_DYNAREC_WEAKBARRIER"));
        assertEquals("3", perf.get("BOX64_DYNAREC_BIGBLOCK"));
        assertEquals("512", perf.get("BOX64_DYNAREC_FORWARD"));
        assertEquals("1", perf.get("BOX64_DYNAREC_CALLRET"));
        assertEquals("1", perf.get("BOX64_DYNAREC_NATIVEFLAGS"));
    }

    @Test
    public void testCustomJsonOverride() {
        String json = "{\"BOX64_DYNAREC_STRONGMEM\":\"2\",\"BOX64_DYNAREC_BIGBLOCK\":1,\"TU_DEBUG\":\"noconform\"}";
        Map<String, String> env = UnityPresetProvider.getPresetEnv(UnityPresetProvider.PRESET_CUSTOM, json);
        assertEquals("2", env.get("BOX64_DYNAREC_STRONGMEM"));
        assertEquals("1", env.get("BOX64_DYNAREC_BIGBLOCK"));
        assertEquals("noconform", env.get("TU_DEBUG"));
        assertTrue(env.containsKey("BOX64_DYNAREC_SAFEFLAGS"));
    }

    @Test
    public void testDesktopExecLinePreservesDosBackslashesAndSpaces() {
        String dosPath = "G:\\My Game\\Sub\\Game.exe";
        String execLine = AutoContainerManager.buildDesktopExecLine(dosPath);
        String afterWine = execLine.substring(execLine.lastIndexOf("wine ") + 4);
        String roundTripped = StringUtils.unescapeDOSPath(afterWine);
        assertEquals(dosPath, roundTripped);
    }
}
