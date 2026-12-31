package com.personal.pcruntime;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WineRegistryBackupTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String SAMPLE_USER_REG =
            "WINE REGISTRY Version 2\n" +
            "\n" +
            "[Software\\\\Wine\\\\Drivers] 1700000000\n" +
            "\"Graphics\"=\"x11\"\n" +
            "\n" +
            "[Software\\\\MyStudio\\\\MyUnityGame] 1700000100\n" +
            "\"Score_h1234\"=dword:00000042\n" +
            "\"PlayerName_h5678\"=\"Hero\"\n" +
            "\n" +
            "[Software\\\\MyStudio\\\\MyUnityGame\\\\SubKey] 1700000200\n" +
            "\"Muted_h9999\"=dword:00000000\n" +
            "\n" +
            "[Software\\\\OtherStudio\\\\OtherGame] 1700000300\n" +
            "\"KeepMe\"=\"yes\"\n";

    @Test
    public void testExportSpecificCompanyAndProduct() throws Exception {
        File userReg = tmp.newFile("user.reg");
        Files.write(userReg.toPath(), SAMPLE_USER_REG.getBytes(StandardCharsets.UTF_8));

        String exported = WineRegistryBackup.exportSoftwareKeys(userReg, "MyStudio", "MyUnityGame");
        assertTrue(exported.contains("MyUnityGame"));
        assertTrue(exported.contains("Score_h1234"));
        assertTrue(exported.contains("SubKey"));
        assertFalse(exported.contains("OtherGame"));
        assertFalse(exported.contains("Software\\\\Wine"));
    }

    @Test
    public void testExportFallbackExcludesSystemKeys() throws Exception {
        File userReg = tmp.newFile("user.reg");
        Files.write(userReg.toPath(), SAMPLE_USER_REG.getBytes(StandardCharsets.UTF_8));

        String exported = WineRegistryBackup.exportSoftwareKeys(userReg, "", "");
        assertTrue(exported.contains("MyUnityGame"));
        assertTrue(exported.contains("OtherGame"));
        assertFalse(exported.contains("Software\\\\Wine"));
    }

    @Test
    public void testImportRoundTripCreatesBakAndPreservesUnrelated() throws Exception {
        File userReg = tmp.newFile("user.reg");
        Files.write(userReg.toPath(), SAMPLE_USER_REG.getBytes(StandardCharsets.UTF_8));

        String exported = WineRegistryBackup.exportSoftwareKeys(userReg, "MyStudio", "MyUnityGame");
        String modifiedReg = SAMPLE_USER_REG.replace("dword:00000042", "dword:00000001");
        Files.write(userReg.toPath(), modifiedReg.getBytes(StandardCharsets.UTF_8));

        boolean ok = WineRegistryBackup.importSoftwareKeys(userReg, exported);
        assertTrue(ok);
        File bak = new File(userReg.getParentFile(), "user.reg.bak");
        assertTrue(bak.isFile());

        String restored = new String(Files.readAllBytes(userReg.toPath()), StandardCharsets.UTF_8);
        assertTrue(restored.contains("dword:00000042"));
        assertFalse(restored.contains("dword:00000001"));
        assertTrue(restored.contains("OtherGame"));
        assertTrue(restored.contains("Software\\\\Wine\\\\Drivers"));
    }
}
