package com.angleplatform.core.table;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public enum TableFormat {
    CSV("csv", "CSV 表格"),
    XLSX("xlsx", "Excel 工作簿"),
    XLS("xls", "Excel 97-2003"),
    TXT("txt", "TXT 制表文本");

    private final String extension;
    private final String label;

    TableFormat(String extension, String label) {
        this.extension = extension;
        this.label = label;
    }

    public String extension() {
        return extension;
    }

    public String label() {
        return label;
    }

    public String displayName() {
        return label + " (." + extension + ")";
    }

    public boolean isExcel() {
        return this == XLSX || this == XLS;
    }

    public boolean isDelimited() {
        return this == CSV || this == TXT;
    }

    public static List<TableFormat> targets() {
        return List.of(CSV, XLSX, TXT);
    }

    public static Optional<TableFormat> fromPath(Path path) {
        if (path == null || path.getFileName() == null) {
            return Optional.empty();
        }
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return Optional.empty();
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "csv" -> Optional.of(CSV);
            case "xlsx" -> Optional.of(XLSX);
            case "xls" -> Optional.of(XLS);
            case "txt", "tsv" -> Optional.of(TXT);
            default -> Optional.empty();
        };
    }
}
