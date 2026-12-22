package com.angleplatform.core;

import java.time.LocalDateTime;
import java.nio.file.Path;
import java.util.List;

public record BackupPlan(
        Path source,
        Path targetDir,
        Path output,
        BackupMode mode,
        String backupName,
        String resolvedSuffix,
        int files,
        int directories,
        long bytes,
        List<String> excludes,
        boolean includeHidden,
        List<String> warnings,
        LocalDateTime createdAt) {

    public BackupPlan {
        excludes = excludes == null ? List.of() : List.copyOf(excludes);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
