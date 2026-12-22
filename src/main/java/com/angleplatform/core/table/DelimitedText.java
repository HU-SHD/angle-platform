package com.angleplatform.core.table;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量 RFC 4180 风格分隔文本解析器，支持引号、转义引号和跨行单元格。
 */
public final class DelimitedText {

    private DelimitedText() {
    }

    public record Parsed(char delimiter, List<List<String>> rows) {
    }

    public static Parsed parseWithDetection(String text, char fallbackDelimiter) {
        String content = stripBom(text == null ? "" : text);
        char delimiter = detectDelimiter(content, fallbackDelimiter);
        return new Parsed(delimiter, parse(content, delimiter));
    }

    public static char detectDelimiter(String text, char fallback) {
        if (text == null || text.isBlank()) {
            return fallback;
        }
        char[] candidates = {'\t', ',', ';', '|'};
        int[] counts = new int[candidates.length];
        boolean inQuotes = false;
        int evaluatedLines = 0;
        for (int i = 0; i < text.length() && evaluatedLines < 20; i++) {
            char c = text.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
                continue;
            }
            if (!inQuotes) {
                for (int cIndex = 0; cIndex < candidates.length; cIndex++) {
                    if (c == candidates[cIndex]) {
                        counts[cIndex]++;
                    }
                }
                if (c == '\n') {
                    evaluatedLines++;
                }
            }
        }
        int best = -1;
        int bestCount = 0;
        for (int i = 0; i < candidates.length; i++) {
            if (counts[i] > bestCount) {
                best = i;
                bestCount = counts[i];
            }
        }
        if (bestCount == 0) {
            return fallback;
        }
        // 相同数量时优先使用调用方期望的分隔符。
        for (int i = 0; i < candidates.length; i++) {
            if (candidates[i] == fallback && counts[i] == bestCount) {
                return fallback;
            }
        }
        return candidates[best];
    }

    public static List<List<String>> parse(String text, char delimiter) {
        String content = stripBom(text == null ? "" : text);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean cellStart = true;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else if (c == '\r') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    cell.append('\n');
                } else {
                    cell.append(c);
                }
                continue;
            }

            if (c == '"' && cellStart && cell.isEmpty()) {
                inQuotes = true;
                cellStart = false;
            } else if (c == delimiter) {
                row.add(cell.toString());
                cell.setLength(0);
                cellStart = true;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cell.toString());
                addRow(rows, row);
                row = new ArrayList<>();
                cell.setLength(0);
                cellStart = true;
            } else {
                cell.append(c);
                cellStart = false;
            }
        }

        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            addRow(rows, row);
        }
        return rows;
    }

    public static String write(List<List<String>> rows, char delimiter) {
        StringBuilder out = new StringBuilder();
        if (rows == null) {
            return "";
        }
        for (List<String> row : rows) {
            if (row == null) {
                out.append('\n');
                continue;
            }
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) {
                    out.append(delimiter);
                }
                String value = row.get(i) == null ? "" : row.get(i);
                if (needsQuote(value, delimiter)) {
                    out.append('"').append(value.replace("\"", "\"\"")).append('"');
                } else {
                    out.append(value);
                }
            }
            out.append('\n');
        }
        return out.toString();
    }

    public static String writeCsv(List<List<String>> rows) {
        return "\uFEFF" + write(rows, ',');
    }

    public static String writeTxt(List<List<String>> rows) {
        return write(rows, '\t');
    }

    private static void addRow(List<List<String>> rows, List<String> row) {
        boolean blank = true;
        for (String cell : row) {
            if (cell != null && !cell.isEmpty()) {
                blank = false;
                break;
            }
        }
        if (!blank) {
            rows.add(row);
        }
    }

    private static boolean needsQuote(String value, char delimiter) {
        if (value.indexOf(delimiter) >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return true;
        }
        return !value.isEmpty()
                && (Character.isWhitespace(value.charAt(0))
                || Character.isWhitespace(value.charAt(value.length() - 1)));
    }

    private static String stripBom(String text) {
        return text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF'
                ? text.substring(1)
                : text;
    }
}
