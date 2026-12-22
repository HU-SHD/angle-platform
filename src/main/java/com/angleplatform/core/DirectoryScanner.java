package com.angleplatform.core;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * 使用显式栈迭代读取目录，避免深目录导致递归栈溢出。
 * 符号链接 / 目录联接只展示、不跟随，因此不会形成循环。
 */
public final class DirectoryScanner {

    private static final int MAX_ENTRIES = 250_000;
    private static final int MAX_WARNINGS = 40;

    private final ScanOptions options;

    public DirectoryScanner(ScanOptions options) {
        this.options = options == null ? ScanOptions.defaults() : options;
    }

    public ScanResult scan(Path directory) throws IOException {
        if (directory == null) {
            throw new IllegalArgumentException("请选择要扫描的目录");
        }
        Path root = directory.toAbsolutePath().normalize();
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("目录不存在：" + root);
        }
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("所选路径不是目录：" + root);
        }

        long started = System.nanoTime();
        String rootName = root.getFileName() == null
                ? root.toString().replace('\\', '/')
                : root.getFileName().toString();
        TreeNode rootNode = new TreeNode(rootName, TreeNode.Kind.DIRECTORY);

        Stats stats = new Stats();
        List<String> warnings = new ArrayList<>();
        List<String> patterns = options.effectivePatterns();
        Deque<Pending> stack = new ArrayDeque<>();
        stack.push(new Pending(rootNode, root, 0));

        while (!stack.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new IOException("扫描已被中断");
            }
            Pending pending = stack.pop();
            if (options.maxDepth() > 0 && pending.depth() >= options.maxDepth()) {
                pending.node().addChild(new TreeNode("… 已达到最大深度 " + options.maxDepth(),
                        TreeNode.Kind.ERROR));
                stats.ignored++;
                continue;
            }

            List<ChildInfo> children;
            try {
                children = listChildren(pending.path());
            } catch (IOException | SecurityException ex) {
                stats.errors++;
                pending.node().addChild(new TreeNode("⚠ 无法读取", TreeNode.Kind.ERROR,
                        -1, shortMessage(ex)));
                addWarning(warnings, "无法读取目录 " + pending.path() + "：" + shortMessage(ex));
                continue;
            }

            children.sort(Comparator
                    .comparing((ChildInfo child) -> !child.directory())
                    .thenComparing(child -> child.name().toLowerCase(Locale.ROOT)));

            for (ChildInfo child : children) {
                if (stats.visited >= MAX_ENTRIES) {
                    addWarning(warnings, "项目项数超过 " + MAX_ENTRIES
                            + "，已停止继续读取。可设置最大深度或排除规则后重试。");
                    stack.clear();
                    break;
                }
                if (child.hidden() && !options.includeHidden()) {
                    stats.ignored++;
                    continue;
                }
                if (isExcluded(patterns, child, root)) {
                    stats.ignored++;
                    continue;
                }

                stats.visited++;
                TreeNode node;
                if (child.error()) {
                    node = new TreeNode(child.name() + "（无法读取）", TreeNode.Kind.ERROR);
                    stats.errors++;
                    addWarning(warnings, "无法读取项目项 " + child.path());
                } else if (child.symlink() || child.other()) {
                    node = new TreeNode(child.name(), TreeNode.Kind.SYMLINK, -1,
                            symlinkNote(child.path()));
                    stats.links++;
                } else if (child.directory()) {
                    node = new TreeNode(child.name(), TreeNode.Kind.DIRECTORY);
                    stats.directories++;
                } else {
                    node = new TreeNode(child.name(), TreeNode.Kind.FILE, child.size(), null);
                    stats.files++;
                    stats.bytes += Math.max(0L, child.size());
                }
                pending.node().addChild(node);

                if (child.directory() && !child.symlink() && !child.other()) {
                    stack.push(new Pending(node, child.path(), pending.depth() + 1));
                }
            }
        }

        stats.directories++; // 根目录也计入统计
        long elapsed = (System.nanoTime() - started) / 1_000_000L;
        return new ScanResult(root, rootNode, stats.directories, stats.files, stats.links,
                stats.errors, stats.ignored, stats.bytes, elapsed, warnings);
    }

    private List<ChildInfo> listChildren(Path dir) throws IOException {
        List<ChildInfo> result = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path child : stream) {
                String name = child.getFileName() == null ? child.toString() : child.getFileName().toString();
                BasicFileAttributes attrs;
                try {
                    attrs = Files.readAttributes(child, BasicFileAttributes.class,
                            LinkOption.NOFOLLOW_LINKS);
                } catch (IOException | SecurityException ex) {
                    result.add(new ChildInfo(child, name, false, false, false, true,
                            0L, false));
                    continue;
                }
                boolean symlink = attrs.isSymbolicLink();
                boolean isDirectory = attrs.isDirectory() && !symlink;
                boolean other = attrs.isOther() && !isDirectory;
                boolean hidden = name.startsWith(".") || isHidden(child);
                long size = attrs.isRegularFile() ? attrs.size() : 0L;
                result.add(new ChildInfo(child, name, isDirectory, symlink, other,
                        false, size, hidden));
            }
        }
        return result;
    }

    private boolean isExcluded(List<String> patterns, ChildInfo child, Path root) {
        if (patterns.isEmpty()) {
            return false;
        }
        String relative;
        try {
            relative = root.relativize(child.path().toAbsolutePath().normalize()).toString();
        } catch (IllegalArgumentException ex) {
            relative = child.name();
        }
        for (String pattern : patterns) {
            if (WildcardMatcher.matches(pattern, child.name(), relative)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHidden(Path path) {
        try {
            return Files.isHidden(path);
        } catch (IOException | SecurityException ex) {
            return false;
        }
    }

    private static String symlinkNote(Path path) {
        try {
            return "指向 " + Files.readSymbolicLink(path);
        } catch (IOException | UnsupportedOperationException ex) {
            return "链接（不跟随）";
        }
    }

    private static String shortMessage(Throwable ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        int newline = message.indexOf('\n');
        return newline > 0 ? message.substring(0, newline) : message;
    }

    private static void addWarning(List<String> warnings, String warning) {
        if (warnings.size() < MAX_WARNINGS) {
            warnings.add(warning);
        } else if (warnings.size() == MAX_WARNINGS) {
            warnings.add("… 其余警告已省略");
        }
    }

    private record Pending(TreeNode node, Path path, int depth) {
    }

    private record ChildInfo(Path path, String name, boolean directory, boolean symlink,
                             boolean other, boolean error, long size, boolean hidden) {
    }

    private static final class Stats {
        int directories;
        int files;
        int links;
        int errors;
        int ignored;
        long bytes;
        int visited;
    }
}
