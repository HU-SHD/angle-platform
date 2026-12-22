package com.angleplatform.core;

import java.nio.file.Path;

public record BackupProgress(int doneFiles, int totalFiles, Path currentFile) {
}
