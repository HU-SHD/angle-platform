package com.angleplatform.core;

public record ScaffoldEntry(String path, Kind kind) {

    public enum Kind {
        DIRECTORY,
        FILE
    }

    public boolean isDirectory() {
        return kind == Kind.DIRECTORY;
    }

    public String name() {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    public String parentPath() {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(0, slash) : "";
    }

    public int depth() {
        int depth = 1;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '/') {
                depth++;
            }
        }
        return depth;
    }
}
