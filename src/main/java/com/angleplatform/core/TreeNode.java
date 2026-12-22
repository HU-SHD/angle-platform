package com.angleplatform.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 与 UI 无关的树节点模型，同时用于目录扫描结果和 YAML 脚手架预览。
 */
public final class TreeNode {

    public enum Kind {
        DIRECTORY("目录"),
        FILE("文件"),
        SYMLINK("链接"),
        ERROR("异常");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final String name;
    private final Kind kind;
    private final long size;
    private final String note;
    private final List<TreeNode> children = new ArrayList<>();

    public TreeNode(String name, Kind kind) {
        this(name, kind, -1L, null);
    }

    public TreeNode(String name, Kind kind, long size, String note) {
        this.name = name;
        this.kind = kind;
        this.size = size;
        this.note = note;
    }

    public String name() {
        return name;
    }

    public Kind kind() {
        return kind;
    }

    public long size() {
        return size;
    }

    public String note() {
        return note;
    }

    public List<TreeNode> children() {
        return children;
    }

    public void addChild(TreeNode child) {
        children.add(child);
    }

    public void sortChildren() {
        children.sort(Comparator
                .comparing((TreeNode node) -> node.kind() != Kind.DIRECTORY)
                .thenComparing(node -> node.name().toLowerCase(java.util.Locale.ROOT)));
    }

    public boolean isDirectory() {
        return kind == Kind.DIRECTORY;
    }
}
