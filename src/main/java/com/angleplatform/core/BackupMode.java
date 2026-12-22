package com.angleplatform.core;

public enum BackupMode {
    ZIP("ZIP 压缩包", "zip"),
    COPY("副本复制", "copy");

    private final String label;
    private final String id;

    BackupMode(String label, String id) {
        this.label = label;
        this.id = id;
    }

    public String label() {
        return label;
    }

    public String id() {
        return id;
    }
}
