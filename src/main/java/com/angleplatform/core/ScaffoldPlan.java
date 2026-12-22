package com.angleplatform.core;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 已校验、尚未执行的 YAML 脚手架计划。
 */
public record ScaffoldPlan(
        Path yamlFile,
        Path parentDir,
        String rootName,
        Path rootDir,
        List<ScaffoldEntry> directories,
        List<ScaffoldEntry> files,
        List<String> notes) {

    public ScaffoldPlan {
        directories = List.copyOf(directories);
        files = List.copyOf(files);
        notes = notes == null ? List.of() : List.copyOf(notes);
    }

    public int directoryCount() {
        return directories.size();
    }

    public int fileCount() {
        return files.size();
    }

    public List<ScaffoldEntry> allEntries() {
        List<ScaffoldEntry> all = new ArrayList<>(directories.size() + files.size());
        all.addAll(directories);
        all.addAll(files);
        return all;
    }

    /**
     * 构建界面预览树。所有隐式父目录已经在计划中展开。
     */
    public TreeNode preview() {
        TreeNode root = new TreeNode(rootName, TreeNode.Kind.DIRECTORY);
        Map<String, TreeNode> dirNodes = new HashMap<>();
        dirNodes.put("", root);

        List<ScaffoldEntry> sortedDirs = new ArrayList<>(directories);
        sortedDirs.sort(Comparator.comparingInt(ScaffoldEntry::depth)
                .thenComparing(ScaffoldEntry::path, String.CASE_INSENSITIVE_ORDER));
        for (ScaffoldEntry entry : sortedDirs) {
            TreeNode parent = dirNodes.get(entry.parentPath());
            if (parent == null) {
                continue;
            }
            TreeNode node = new TreeNode(entry.name(), TreeNode.Kind.DIRECTORY);
            parent.addChild(node);
            dirNodes.put(entry.path(), node);
        }

        List<ScaffoldEntry> sortedFiles = new ArrayList<>(files);
        sortedFiles.sort(Comparator.comparing(ScaffoldEntry::path, String.CASE_INSENSITIVE_ORDER));
        for (ScaffoldEntry entry : sortedFiles) {
            TreeNode parent = dirNodes.get(entry.parentPath());
            if (parent != null) {
                parent.addChild(new TreeNode(entry.name(), TreeNode.Kind.FILE, -1, null));
            }
        }

        sortRecursively(root);
        return root;
    }

    private static void sortRecursively(TreeNode root) {
        Deque<TreeNode> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            TreeNode node = stack.pop();
            node.sortChildren();
            for (TreeNode child : node.children()) {
                if (child.isDirectory()) {
                    stack.push(child);
                }
            }
        }
    }
}
