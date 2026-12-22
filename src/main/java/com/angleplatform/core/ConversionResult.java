package com.angleplatform.core;

import java.nio.file.Path;

public record ConversionResult(
        Path source,
        Path target,
        DocFormat sourceFormat,
        DocFormat targetFormat,
        String sourceEncoding,
        long outputBytes,
        String preview) {
}
