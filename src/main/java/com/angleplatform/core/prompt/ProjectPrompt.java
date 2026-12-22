package com.angleplatform.core.prompt;

import java.util.List;

public record ProjectPrompt(
        String text,
        int treeLines,
        int readmeChars,
        List<String> technologyMarkers,
        boolean treeTruncated,
        boolean readmeTruncated) {

    public ProjectPrompt {
        technologyMarkers = technologyMarkers == null ? List.of() : List.copyOf(technologyMarkers);
    }
}
