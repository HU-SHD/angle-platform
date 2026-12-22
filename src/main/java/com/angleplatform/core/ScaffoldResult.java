package com.angleplatform.core;

import java.nio.file.Path;
import java.util.List;

public record ScaffoldResult(
        Path rootDir,
        int createdDirectories,
        int createdFiles,
        int skipped,
        int errors,
        List<String> messages) {

    public ScaffoldResult {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }

    public boolean isSuccess() {
        return errors == 0;
    }
}
