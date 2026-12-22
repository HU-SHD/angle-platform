package com.angleplatform.core.prompt;

public enum PromptStyle {
    PROJECT_OVERVIEW("项目解读"),
    ARCHITECTURE("架构梳理"),
    ONBOARDING("新人上手"),
    CODE_REVIEW("代码审查");

    private final String label;

    PromptStyle(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
