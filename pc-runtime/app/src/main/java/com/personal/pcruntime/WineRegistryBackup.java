package com.personal.pcruntime;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Exports and imports Unity PlayerPrefs (HKCU\Software\<Company>\<Product>) sections
 * from Wine's text-based user.reg file. Pure Java for JVM unit testing.
 */
public final class WineRegistryBackup {
    private static final String[] EXCLUDED_SOFTWARE_PREFIXES = {
            "software\\wine",
            "software\\microsoft",
            "software\\classes",
            "software\\winlator",
            "software\\policies",
            "software\\wow6432node"
    };

    private WineRegistryBackup() {}

    private static class RegSection {
        final String headerLine;
        final String normalizedKey;
        final List<String> lines = new ArrayList<>();

        RegSection(String headerLine, String normalizedKey) {
            this.headerLine = headerLine;
            this.normalizedKey = normalizedKey;
        }

        String toText() {
            StringBuilder sb = new StringBuilder();
            sb.append(headerLine).append('\n');
            for (String line : lines) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }

    public static String exportSoftwareKeys(File userRegFile, String company, String product) throws IOException {
        if (userRegFile == null || !userRegFile.isFile()) return "";

        String targetPrefix = null;
        String c = cleanKeyPart(company);
        String p = cleanKeyPart(product);
        if (!c.isEmpty() && !p.isEmpty()) {
            targetPrefix = ("software\\\\" + c + "\\\\" + p).toLowerCase(Locale.ROOT);
        } else if (!c.isEmpty()) {
            targetPrefix = ("software\\\\" + c).toLowerCase(Locale.ROOT);
        }

        List<RegSection> sections = parseSections(readFileUtf8(userRegFile));
        StringBuilder out = new StringBuilder();
        out.append("WINE REGISTRY Version 2\n\n");

        int exported = 0;
        for (RegSection section : sections) {
            if (section.normalizedKey == null) continue;
            String keySingleSlash = section.normalizedKey.replace("\\\\", "\\");

            boolean match;
            if (targetPrefix != null) {
                String prefixSingle = targetPrefix.replace("\\\\", "\\");
                match = keySingleSlash.equals(prefixSingle) || keySingleSlash.startsWith(prefixSingle + "\\");
            } else {
                match = keySingleSlash.startsWith("software\\") && !isExcludedPrefix(keySingleSlash);
            }

            if (match) {
                out.append(section.toText()).append('\n');
                exported++;
            }
        }
        return exported == 0 ? "" : out.toString();
    }

    public static boolean importSoftwareKeys(File userRegFile, String regContent) throws IOException {
        if (userRegFile == null || regContent == null || regContent.trim().isEmpty()) return false;

        List<RegSection> incoming = parseSections(regContent);
        Set<String> incomingKeys = new LinkedHashSet<>();
        for (RegSection s : incoming) {
            if (s.normalizedKey != null && s.normalizedKey.replace("\\\\", "\\").startsWith("software\\")) {
                incomingKeys.add(s.normalizedKey.replace("\\\\", "\\"));
            }
        }
        if (incomingKeys.isEmpty()) return false;

        String existingText = userRegFile.isFile() ? readFileUtf8(userRegFile) : "WINE REGISTRY Version 2\n\n";
        if (userRegFile.isFile()) {
            File backupFile = new File(userRegFile.getParentFile(), userRegFile.getName() + ".bak");
            writeFileUtf8(backupFile, existingText);
        }

        List<RegSection> existingSections = parseSections(existingText);
        StringBuilder merged = new StringBuilder();

        // Keep header lines before first section if any
        for (RegSection section : existingSections) {
            if (section.normalizedKey == null) {
                for (String line : section.lines) {
                    merged.append(line).append('\n');
                }
                if (!section.lines.isEmpty()) merged.append('\n');
            } else {
                String keySingle = section.normalizedKey.replace("\\\\", "\\");
                if (!incomingKeys.contains(keySingle)) {
                    merged.append(section.toText()).append('\n');
                }
            }
        }

        if (merged.length() == 0) {
            merged.append("WINE REGISTRY Version 2\n\n");
        }

        for (RegSection section : incoming) {
            if (section.normalizedKey != null && section.normalizedKey.replace("\\\\", "\\").startsWith("software\\")) {
                merged.append(section.toText()).append('\n');
            }
        }

        File parent = userRegFile.getParentFile();
        if (parent != null && !parent.isDirectory()) parent.mkdirs();
        writeFileUtf8(userRegFile, merged.toString());
        return true;
    }

    private static List<RegSection> parseSections(String content) {
        List<RegSection> sections = new ArrayList<>();
        RegSection current = new RegSection("", null);
        sections.add(current);

        String[] lines = content.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("[")) {
                int close = line.indexOf(']');
                if (close > 1) {
                    String rawKey = line.substring(1, close).trim();
                    current = new RegSection(line, rawKey.toLowerCase(Locale.ROOT));
                    sections.add(current);
                    continue;
                }
            }
            if (i == lines.length - 1 && line.isEmpty()) continue;
            current.lines.add(line);
        }

        // Trim trailing blank lines inside sections for clean output
        for (RegSection s : sections) {
            while (!s.lines.isEmpty() && s.lines.get(s.lines.size() - 1).trim().isEmpty()) {
                s.lines.remove(s.lines.size() - 1);
            }
        }
        return sections;
    }

    private static boolean isExcludedPrefix(String keySingleSlash) {
        for (String excluded : EXCLUDED_SOFTWARE_PREFIXES) {
            if (keySingleSlash.equals(excluded) || keySingleSlash.startsWith(excluded + "\\")) {
                return true;
            }
        }
        return false;
    }

    private static String cleanKeyPart(String part) {
        if (part == null) return "";
        return part.trim().replaceAll("^\\\\+|\\\\+$", "").replace("\\", "\\\\");
    }

    private static String readFileUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = reader.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }

    private static void writeFileUtf8(File file, String text) throws IOException {
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }
}
