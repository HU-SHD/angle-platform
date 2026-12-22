package com.angleplatform.core;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

public enum DocFormat {
    TXT("txt", "纯文本", false, false),
    MD("md", "Markdown", false, false),
    YAML("yaml", "YAML", true, false),
    YML("yml", "YAML", true, false),
    XML("xml", "XML", false, true);

    private final String extension;
    private final String label;
    private final boolean yaml;
    private final boolean xml;

    DocFormat(String extension, String label, boolean yaml, boolean xml) {
        this.extension = extension;
        this.label = label;
        this.yaml = yaml;
        this.xml = xml;
    }

    public String extension() {
        return extension;
    }

    public String label() {
        return label;
    }

    public boolean isYaml() {
        return yaml;
    }

    public boolean isXml() {
        return xml;
    }

    public static Optional<DocFormat> fromPath(Path path) {
        if (path == null || path.getFileName() == null) {
            return Optional.empty();
        }
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return Optional.empty();
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "txt", "text" -> Optional.of(TXT);
            case "md", "markdown" -> Optional.of(MD);
            case "yaml" -> Optional.of(YAML);
            case "yml" -> Optional.of(YML);
            case "xml" -> Optional.of(XML);
            default -> Optional.empty();
        };
    }

    public DocFormat contentType() {
        return this == YML ? YAML : this;
    }

    public String displayName() {
        return label + " (." + extension + ")";
    }

    public static DocFormat outputFor(String label) {
        return switch (label) {
            case "TXT" -> TXT;
            case "MD" -> MD;
            case "YAML" -> YAML;
            case "YML" -> YML;
            case "XML" -> XML;
            default -> throw new IllegalArgumentException("未知格式：" + label);
        };
    }
}
