package com.personal.pcruntime;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CpuTopologyHelperTest {
    @Test
    public void snapdragon8sGen3_selectsBigAndPrimeCoresOnly() {
        long[] freqs = {2016000, 2016000, 2016000, 2803200, 2803200, 2803200, 2803200, 3014400};
        assertEquals("3,4,5,6,7", CpuTopologyHelper.computePerformanceCpuList(freqs));
    }

    @Test
    public void homogeneousOctaCore_returnsAllCores() {
        long[] freqs = {2400000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000, 2400000};
        assertEquals("0,1,2,3,4,5,6,7", CpuTopologyHelper.computePerformanceCpuList(freqs));
    }

    @Test
    public void quadCoreOrSmaller_returnsAllCores() {
        long[] freqs = {1800000, 1800000, 2200000, 2200000};
        assertEquals("0,1,2,3", CpuTopologyHelper.computePerformanceCpuList(freqs));
    }

    @Test
    public void emptyOrZeroFrequencies_fallbackCleanly() {
        assertEquals("0", CpuTopologyHelper.computePerformanceCpuList(new long[0]));
        assertEquals("0", CpuTopologyHelper.computePerformanceCpuList(null));
        long[] zeros = {0, 0, 0, 0, 0, 0, 0, 0};
        assertEquals("0,1,2,3,4,5,6,7", CpuTopologyHelper.computePerformanceCpuList(zeros));
    }
}
