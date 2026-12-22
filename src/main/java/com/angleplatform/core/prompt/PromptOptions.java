package com.angleplatform.core.prompt;

import java.nio.file.Path;

public record PromptOptions(
        Path readme,
        Path projectDir,
        PromptStyle style,
        String extraRequirements) {

    public PromptOptions {
        style = style == null ? PromptStyle.PROJECT_OVERVIEW : style;
        extraRequirements = extraRequirements == null ? "" : extraRequirements;
    }
}
