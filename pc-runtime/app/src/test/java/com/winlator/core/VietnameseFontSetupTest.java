package com.winlator.core;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class VietnameseFontSetupTest {
    @Test
    public void vnFontEntriesAndSubstitutes_coverAllRequiredWindowsMappings() {
        Map<String, String> fonts = toMap(WineUtils.VN_FONT_ENTRIES);
        assertEquals("Roboto-Regular.ttf", fonts.get("Roboto (TrueType)"));
        assertEquals("Roboto-Bold.ttf", fonts.get("Roboto Bold (TrueType)"));
        assertEquals("Roboto-Italic.ttf", fonts.get("Roboto Italic (TrueType)"));
        assertEquals("Roboto-BoldItalic.ttf", fonts.get("Roboto Bold Italic (TrueType)"));

        Map<String, String> subs = toMap(WineUtils.VN_FONT_SUBSTITUTES);
        assertEquals("Roboto", subs.get("Segoe UI"));
        assertEquals("Roboto", subs.get("Arial"));
        assertEquals("Roboto", subs.get("Tahoma"));
        assertEquals("Roboto", subs.get("MS Shell Dlg"));
        assertEquals("Roboto", subs.get("MS Shell Dlg 2"));
        assertEquals("Roboto", subs.get("Verdana"));
    }

    private static Map<String, String> toMap(String[][] pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String[] pair : pairs) map.put(pair[0], pair[1]);
        return map;
    }
}
