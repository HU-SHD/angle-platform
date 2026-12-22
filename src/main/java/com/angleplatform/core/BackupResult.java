package com.angleplatform.core;

import java.nio.file.Path;
import java.util.List;

public record BackupResult(
        Path output,
        BackupMode mode,
        int files,
        int directories,
        long bytes,
        long durationMillis,
        List<String> warnings) {

    public BackupResult {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
