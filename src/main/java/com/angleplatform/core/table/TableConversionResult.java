package com.angleplatform.core.table;

import java.nio.file.Path;
import java.util.List;

public record TableConversionResult(
        Path source,
        TableFormat sourceFormat,
        TableFormat targetFormat,
        List<Path> targets,
        List<String> sheetNames,
        long outputBytes,
        String sourceEncoding,
        String preview) {

    public TableConversionResult {
        targets = targets == null ? List.of() : List.copyOf(targets);
        sheetNames = sheetNames == null ? List.of() : List.copyOf(sheetNames);
    }

    public Path primaryTarget() {
        return targets.isEmpty() ? null : targets.get(0);
    }
}
