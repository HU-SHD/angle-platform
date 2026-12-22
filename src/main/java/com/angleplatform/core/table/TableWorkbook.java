package com.angleplatform.core.table;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record TableWorkbook(List<TableSheet> sheets) {

    public TableWorkbook {
        List<TableSheet> copy = new ArrayList<>();
        if (sheets != null) {
            for (TableSheet sheet : sheets) {
                if (sheet != null) {
                    copy.add(sheet);
                }
            }
        }
        sheets = Collections.unmodifiableList(copy);
    }

    public static TableWorkbook of(String sheetName, List<List<String>> rows) {
        return new TableWorkbook(List.of(new TableSheet(sheetName, rows)));
    }

    public boolean isEmpty() {
        return sheets.isEmpty() || sheets.stream().allMatch(TableSheet::isEmpty);
    }
}
