package com.angleplatform.core.table;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record TableSheet(String name, List<List<String>> rows) {

    public TableSheet {
        name = name == null || name.isBlank() ? "Sheet1" : name;
        List<List<String>> copy = new ArrayList<>();
        if (rows != null) {
            for (List<String> row : rows) {
                copy.add(row == null ? List.of() : List.copyOf(row));
            }
        }
        rows = Collections.unmodifiableList(copy);
    }

    public int columnCount() {
        int count = 0;
        for (List<String> row : rows) {
            count = Math.max(count, row.size());
        }
        return count;
    }

    public boolean isEmpty() {
        for (List<String> row : rows) {
            for (String cell : row) {
                if (cell != null && !cell.isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    public List<List<String>> paddedRows() {
        int columns = Math.max(1, columnCount());
        List<List<String>> result = new ArrayList<>(rows.size());
        for (List<String> row : rows) {
            List<String> padded = new ArrayList<>(columns);
            for (int i = 0; i < columns; i++) {
                padded.add(i < row.size() && row.get(i) != null ? row.get(i) : "");
            }
            result.add(padded);
        }
        return result;
    }
}
