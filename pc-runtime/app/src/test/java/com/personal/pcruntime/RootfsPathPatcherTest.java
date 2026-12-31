package com.personal.pcruntime;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class RootfsPathPatcherTest {
    @Test
    public void testExactEqualByteLengths() {
        assertEquals(RootfsPathPatcher.OLD_DATA_PREFIX.length(), RootfsPathPatcher.NEW_DATA_PREFIX.length());
        assertEquals(RootfsPathPatcher.OLD_USER_PREFIX.length(), RootfsPathPatcher.NEW_USER_PREFIX.length());
    }

    @Test
    public void testPatchesBothPrefixesAndPreservesBinaryBytes() throws Exception {
        byte[] prefix = new byte[]{0x7F, 'E', 'L', 'F', 0x00, (byte) 0xFF, 0x01};
        String mid = "/data/data/com.winlator/files/rootfs/lib/ld-linux-aarch64.so.1\0"
                + "/data/user/0/com.winlator/files/rootfs/lib\0";
        byte[] suffix = new byte[]{0x00, (byte) 0xFE, 0x42};

        ByteArrayOutputStream src = new ByteArrayOutputStream();
        src.write(prefix);
        src.write(mid.getBytes(StandardCharsets.US_ASCII));
        src.write(suffix);
        byte[] input = src.toByteArray();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        RootfsPathPatcher.copyAndPatch(new ByteArrayInputStream(input), out);
        byte[] actual = out.toByteArray();

        assertEquals(input.length, actual.length);
        ByteArrayOutputStream exp = new ByteArrayOutputStream();
        exp.write(prefix);
        exp.write(mid.replace("com.winlator", "com.h18.pcrt").getBytes(StandardCharsets.US_ASCII));
        exp.write(suffix);
        assertArrayEquals(exp.toByteArray(), actual);
    }

    @Test
    public void testPatchesAcross64KbChunkBoundary() throws Exception {
        byte[] pad = new byte[65536 - 10];
        String token = "/data/data/com.winlator/files/rootfs/lib";
        ByteArrayOutputStream src = new ByteArrayOutputStream();
        src.write(pad);
        src.write(token.getBytes(StandardCharsets.US_ASCII));
        src.write(new byte[128]);
        byte[] input = src.toByteArray();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        RootfsPathPatcher.copyAndPatch(new ByteArrayInputStream(input), out);
        byte[] actual = out.toByteArray();

        assertEquals(input.length, actual.length);
        String slice = new String(actual, pad.length, token.length(), StandardCharsets.US_ASCII);
        assertEquals("/data/data/com.h18.pcrt/files/rootfs/lib", slice);
    }

    @Test
    public void testPatchSymlinkTarget() {
        assertEquals(
                "/data/data/com.h18.pcrt/files/rootfs/lib/foo.so",
                RootfsPathPatcher.patchSymlinkTarget("/data/data/com.winlator/files/rootfs/lib/foo.so")
        );
        assertEquals(
                "/data/user/0/com.h18.pcrt/files/rootfs/bin/bar",
                RootfsPathPatcher.patchSymlinkTarget("/data/user/0/com.winlator/files/rootfs/bin/bar")
        );
    }
}
