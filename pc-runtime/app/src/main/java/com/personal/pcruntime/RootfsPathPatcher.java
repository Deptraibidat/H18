package com.personal.pcruntime;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Exact-length streaming binary path patcher for Winlator's prebuilt Glibc rootfs,
 * box64, wine, and Vulkan ICD configs.
 *
 * Notice both replacements are strictly equal byte length:
 *   "/data/data/com.winlator"   (23 bytes) == "/data/data/com.h18.pcrt"   (23 bytes)
 *   "/data/user/0/com.winlator" (25 bytes) == "/data/user/0/com.h18.pcrt" (25 bytes)
 * so ELF offsets, PT_INTERP, DT_RUNPATH, and section tables stay 100% intact.
 */
public final class RootfsPathPatcher {
    public static final String OLD_DATA_PREFIX = "/data/data/com.winlator";
    public static final String NEW_DATA_PREFIX = "/data/data/com.h18.pcrt";
    public static final String OLD_USER_PREFIX = "/data/user/0/com.winlator";
    public static final String NEW_USER_PREFIX = "/data/user/0/com.h18.pcrt";

    private static final byte[] OLD_DATA_BYTES = OLD_DATA_PREFIX.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] NEW_DATA_BYTES = NEW_DATA_PREFIX.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] OLD_USER_BYTES = OLD_USER_PREFIX.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] NEW_USER_BYTES = NEW_USER_PREFIX.getBytes(StandardCharsets.US_ASCII);

    private static final int CHUNK_SIZE = 65536;
    private static final int OVERLAP = 32; // > max pattern length (25 bytes)

    private RootfsPathPatcher() {}

    public static String patchSymlinkTarget(String linkName) {
        if (linkName == null || linkName.isEmpty()) return linkName;
        return linkName
                .replace(OLD_DATA_PREFIX, NEW_DATA_PREFIX)
                .replace(OLD_USER_PREFIX, NEW_USER_PREFIX);
    }

    public static void copyAndPatch(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[OVERLAP + CHUNK_SIZE];
        int carry = 0;

        while (true) {
            int n = in.read(buf, carry, CHUNK_SIZE);
            if (n <= 0) {
                if (carry > 0) {
                    patchInPlace(buf, 0, carry);
                    out.write(buf, 0, carry);
                }
                break;
            }
            int total = carry + n;
            patchInPlace(buf, 0, total);
            if (total > OVERLAP) {
                int emit = total - OVERLAP;
                out.write(buf, 0, emit);
                System.arraycopy(buf, emit, buf, 0, OVERLAP);
                carry = OVERLAP;
            } else {
                carry = total;
            }
        }
    }

    static void patchInPlace(byte[] buf, int start, int end) {
        replaceBytes(buf, start, end, OLD_DATA_BYTES, NEW_DATA_BYTES);
        replaceBytes(buf, start, end, OLD_USER_BYTES, NEW_USER_BYTES);
    }

    private static void replaceBytes(byte[] buf, int start, int end, byte[] target, byte[] replacement) {
        int limit = end - target.length;
        int i = start;
        byte first = target[0];
        while (i <= limit) {
            if (buf[i] == first && matchesAt(buf, i, target)) {
                System.arraycopy(replacement, 0, buf, i, replacement.length);
                i += target.length;
            } else {
                i++;
            }
        }
    }

    private static boolean matchesAt(byte[] buf, int offset, byte[] target) {
        for (int j = 1; j < target.length; j++) {
            if (buf[offset + j] != target[j]) return false;
        }
        return true;
    }
}
