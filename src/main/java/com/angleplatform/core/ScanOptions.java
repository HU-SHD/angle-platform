package com.angleplatform.core;

import java.util.ArrayList;
import java.util.List;

/**
 * 目录扫描选项。maxDepth 为 0 表示不限制深度。
 */
public record ScanOptions(
        boolean includeHidden,
        boolean includeSizes,
        boolean ignoreBuildCaches,
        List<String> excludePatterns,
        int maxDepth) {

    public ScanOptions {
        excludePatterns = excludePatterns == null ? List.of() : List.copyOf(excludePatterns);
        if (maxDepth < 0) {
            throw new IllegalArgumentException("最大深度不能为负数");
        }
    }

    public static ScanOptions defaults() {
        return new ScanOptions(true, true, false, List.of(), 0);
    }

    /** 返回实际生效的排除规则，包含可选的常见构建目录。 */
    public List<String> effectivePatterns() {
        List<String> patterns = new ArrayList<>();
        if (ignoreBuildCaches) {
            patterns.addAll(List.of(
                    ".git", ".svn", ".hg", ".idea", ".vscode", ".gradle",
                    "node_modules", "target", "build", "dist", "out",
                    "bin", "obj", "__pycache__", ".pytest_cache", ".mypy_cache",
                    ".venv", "venv", "coverage", ".next", ".nuxt"));
        }
        for (String pattern : excludePatterns) {
            String trimmed = pattern == null ? "" : pattern.trim();
            if (!trimmed.isEmpty() && !patterns.contains(trimmed)) {
                patterns.add(trimmed);
            }
        }
        return patterns;
    }
}
