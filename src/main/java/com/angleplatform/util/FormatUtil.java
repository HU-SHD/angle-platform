package com.angleplatform.util;

import java.time.Duration;
import java.util.Locale;

public final class FormatUtil {

    private static final String[] UNITS = {"B", "KB", "MB", "GB", "TB"};

    private FormatUtil() {
    }

    public static String fileSize(long bytes) {
        if (bytes < 0) {
            return "—";
        }
        double value = bytes;
        int unit = 0;
        while (value >= 1024 && unit < UNITS.length - 1) {
            value /= 1024;
            unit++;
        }
        if (unit == 0) {
            return bytes + " B";
        }
        return String.format(Locale.ROOT, "%.1f %s", value, UNITS[unit]);
    }

    public static String duration(long millis) {
        if (millis < 1_000) {
            return millis + " ms";
        }
        Duration duration = Duration.ofMillis(millis);
        long minutes = duration.toMinutes();
        long seconds = duration.toSecondsPart();
        if (minutes > 0) {
            return minutes + " 分 " + seconds + " 秒";
        }
        return String.format(Locale.ROOT, "%.1f 秒", millis / 1000.0);
    }

    public static String oneLine(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String normalized = text.replace('\r', ' ').replace('\n', ' ').trim();
        return normalized.length() <= maxLength
                ? normalized
                : normalized.substring(0, Math.max(0, maxLength - 1)) + "…";
    }
}
