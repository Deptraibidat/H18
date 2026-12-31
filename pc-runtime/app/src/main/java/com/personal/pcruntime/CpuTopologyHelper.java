package com.personal.pcruntime;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Detects big/prime performance cores via cpufreq max frequencies so Unity games
 * stay pinned off LITTLE efficiency cores (e.g. A520 on Snapdragon 8s Gen 3 -> "3,4,5,6,7").
 * Pure-Java computePerformanceCpuList is JVM unit-testable.
 */
public final class CpuTopologyHelper {
    private CpuTopologyHelper() {}

    public static String computePerformanceCpuList(long[] maxFreqsKhz) {
        if (maxFreqsKhz == null || maxFreqsKhz.length == 0) {
            return "0";
        }
        int n = maxFreqsKhz.length;
        if (n <= 4) {
            return joinRange(n);
        }

        long minFreq = Long.MAX_VALUE;
        int validCount = 0;
        for (long f : maxFreqsKhz) {
            if (f > 0) {
                validCount++;
                if (f < minFreq) minFreq = f;
            }
        }
        if (validCount < n || minFreq == Long.MAX_VALUE) {
            return joinRange(n);
        }

        List<String> perfCores = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (maxFreqsKhz[i] > minFreq) {
                perfCores.add(String.valueOf(i));
            }
        }
        if (perfCores.size() < 4) {
            return joinRange(n);
        }
        return String.join(",", perfCores);
    }

    public static String detectPerformanceCpuList() {
        int count = Math.max(1, Runtime.getRuntime().availableProcessors());
        long[] freqs = new long[count];
        for (int i = 0; i < count; i++) {
            freqs[i] = readMaxFreqKhz(i);
        }
        return computePerformanceCpuList(freqs);
    }

    private static long readMaxFreqKhz(int cpuIndex) {
        File f = new File("/sys/devices/system/cpu/cpu" + cpuIndex + "/cpufreq/cpuinfo_max_freq");
        if (!f.isFile() || !f.canRead()) return -1L;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line = br.readLine();
            return line != null ? Long.parseLong(line.trim()) : -1L;
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static String joinRange(int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(',');
            sb.append(i);
        }
        return sb.toString();
    }
}
