package com.angleplatform.core;

import java.nio.file.Path;
import java.util.List;

/**
 * 一次性目录扫描结果。
 */
public record ScanResult(
        Path source,
        TreeNode root,
        int directories,
        int files,
        int links,
        int errors,
        int ignored,
        long totalBytes,
        long durationMillis,
        List<String> warnings) {

    public ScanResult {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    public int totalEntries() {
        return directories + files + links + errors;
    }
}
