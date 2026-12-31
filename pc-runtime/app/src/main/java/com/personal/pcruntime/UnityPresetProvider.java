package com.personal.pcruntime;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Provides Box64 Dynarec environment presets tuned for Unity Mono, Unity IL2CPP,
 * Stability, Performance, and Custom JSON overrides.
 * Kept pure-Java (no Android stubs) so it can be unit-tested on the JVM.
 */
public final class UnityPresetProvider {
    public static final String PRESET_UNITY_MONO = "UNITY_MONO";
    public static final String PRESET_UNITY_IL2CPP = "UNITY_IL2CPP";
    public static final String PRESET_STABILITY = "STABILITY";
    public static final String PRESET_PERFORMANCE = "PERFORMANCE";
    public static final String PRESET_CUSTOM = "CUSTOM";

    private static final Pattern JSON_PAIR_PATTERN = Pattern.compile(
            "\"([^\"]+)\"\\s*:\\s*(?:\"((?:\\\\.|[^\"])*)\"|(-?\\d+(?:\\.\\d+)?)|\\b(true|false)\\b)"
    );

    private UnityPresetProvider() {}

    public static Map<String, String> getPresetEnv(String presetId, String customEnvJson) {
        Map<String, String> env = new LinkedHashMap<>();
        String normalized = presetId == null ? PRESET_UNITY_MONO : presetId.trim().toUpperCase(Locale.ROOT);

        switch (normalized) {
            case PRESET_UNITY_MONO:
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_DYNAREC_SAFEFLAGS", "1");
                env.put("BOX64_DYNAREC_BIGBLOCK", "0");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_DYNAREC_WAIT", "0");
                break;
            case PRESET_UNITY_IL2CPP:
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_DYNAREC_SAFEFLAGS", "1");
                env.put("BOX64_DYNAREC_BIGBLOCK", "2");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_DYNAREC_WAIT", "0");
                break;
            case PRESET_STABILITY:
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_DYNAREC_SAFEFLAGS", "2");
                env.put("BOX64_DYNAREC_BIGBLOCK", "0");
                env.put("BOX64_DYNAREC_CALLRET", "0");
                env.put("BOX64_DYNAREC_WAIT", "1");
                break;
            case PRESET_PERFORMANCE:
                env.put("BOX64_DYNAREC_STRONGMEM", "0");
                env.put("BOX64_DYNAREC_SAFEFLAGS", "1");
                env.put("BOX64_DYNAREC_BIGBLOCK", "3");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_DYNAREC_WAIT", "0");
                break;
            case PRESET_CUSTOM:
                // Start with safe Unity Mono defaults, then apply custom JSON keys.
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_DYNAREC_SAFEFLAGS", "1");
                env.put("BOX64_DYNAREC_BIGBLOCK", "0");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_DYNAREC_WAIT", "0");
                env.putAll(parseFlatJsonMap(customEnvJson));
                break;
            default:
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_DYNAREC_SAFEFLAGS", "1");
                env.put("BOX64_DYNAREC_BIGBLOCK", "0");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_DYNAREC_WAIT", "0");
                break;
        }
        return env;
    }

    public static Map<String, String> parseFlatJsonMap(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        if (json == null || json.trim().isEmpty()) return result;

        Matcher matcher = JSON_PAIR_PATTERN.matcher(json);
        while (matcher.find()) {
            String key = matcher.group(1);
            String value;
            if (matcher.group(2) != null) {
                value = matcher.group(2)
                        .replace("\\\"", "\"")
                        .replace("\\\\", "\\");
            } else if (matcher.group(3) != null) {
                value = matcher.group(3);
            } else {
                value = matcher.group(4);
            }
            if (key != null && !key.isEmpty() && value != null) {
                result.put(key, value);
            }
        }
        return result;
    }
}
