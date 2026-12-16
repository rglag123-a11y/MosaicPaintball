package pl.przekonanie.paintballplus.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TextUtil {
    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();
    private TextUtil() {}

    public static Component color(String text) {
        return AMP.deserialize(text == null ? "" : text);
    }

    public static String legacy(String text) {
        return text == null ? "" : text.replace('&', '§');
    }

    public static String stripColorCodes(String text) {
        return text == null ? "" : text.replaceAll("(?i)[&§][0-9A-FK-OR]", "");
    }

    public static List<Component> colorList(List<String> lines) {
        List<Component> out = new ArrayList<>();
        if (lines != null) lines.forEach(line -> out.add(color(line)));
        return out;
    }

    public static String replace(String text, Map<String, String> placeholders) {
        String result = text == null ? "" : text;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    public static List<String> replaceList(List<String> lines, Map<String, String> placeholders) {
        List<String> out = new ArrayList<>();
        if (lines != null) lines.forEach(line -> out.add(replace(line, placeholders)));
        return out;
    }

    public static String formatTime(int seconds) {
        int min = Math.max(0, seconds) / 60;
        int sec = Math.max(0, seconds) % 60;
        return String.format("%02d:%02d", min, sec);
    }
}
