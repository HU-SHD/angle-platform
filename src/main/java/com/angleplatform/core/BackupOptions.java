package com.angleplatform.core;

import java.nio.file.Path;
import java.util.List;

public record BackupOptions(
        Path source,
        Path target,
        String suffix,
        boolean appendTimestamp,
        BackupMode mode,
        List<String> excludePatterns,
        boolean includeHidden) {

    public BackupOptions {
        excludePatterns = excludePatterns == null ? List.of() : List.copyOf(excludePatterns);
        if (mode == null) {
            throw new IllegalArgumentException("请选择备份方式");
        }
    }
}
