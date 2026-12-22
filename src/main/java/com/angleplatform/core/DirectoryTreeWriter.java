package com.angleplatform.core;

import com.angleplatform.util.FormatUtil;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 把扫描结果渲染为适合直接阅读 / 提交到文档中的 TXT 目录树。
 */
public final class DirectoryTreeWriter {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private DirectoryTreeWriter() {
    }

    public static String render(ScanResult result, ScanOptions options) {
        StringBuilder out = new StringBuilder(32_768);
        out.append("Angle Platform · 项目目录结构\n");
        out.append("源目录  : ").append(result.source()).append('\n');
        out.append("生成时间: ").append(LocalDateTime.now().format(TIME_FORMAT)).append('\n');
        out.append("统计    : 目录 ").append(result.directories())
                .append(" 个（含根目录），文件 ").append(result.files())
                .append(" 个，链接 ").append(result.links())
                .append(" 个，异常 ").append(result.errors()).append(" 个，合计 ")
                .append(FormatUtil.fileSize(result.totalBytes()))
                .append("；忽略 ").append(result.ignored()).append(" 项\n");
        out.append("选项    : 隐藏项=").append(options.includeHidden() ? "包含" : "排除")
                .append("，文件大小=").append(options.includeSizes() ? "显示" : "隐藏")
                .append("，最大深度=").append(options.maxDepth() == 0 ? "不限" : options.maxDepth())
                .append('\n');
        List<String> patterns = options.effectivePatterns();
        if (!patterns.isEmpty()) {
            out.append("排除规则: ").append(String.join("，", patterns)).append('\n');
        }
        out.append("提示    : 符号链接 / 目录联接只展示、不跟随；“异常”表示无权限或读取失败。\n");
        out.append("=".repeat(88)).append("\n\n");

        String rootName = result.root().name();
        out.append(rootName).append(rootName.endsWith("/") ? "" : "/").append('\n');
        appendChildren(out, result.root());

        if (!result.warnings().isEmpty()) {
            out.append('\n').append("-".repeat(88)).append("\n");
            out.append("扫描警告：\n");
            for (String warning : result.warnings()) {
                out.append("  ! ").append(warning).append('\n');
            }
        }
        out.append('\n').append("由 Angle Platform 生成 · ")
                .append(result.durationMillis()).append(" ms\n");
        return out.toString();
    }

    /**
     * 仅渲染树本身，供 Prompt 等场景复用。
     */
    public static String renderTree(TreeNode root, boolean includeSizes) {
        StringBuilder out = new StringBuilder(16_384);
        String rootName = root.name();
        out.append(rootName).append(rootName.endsWith("/") ? "" : "/").append('\n');
        appendChildren(out, root, includeSizes);
        return out.toString();
    }

    private static void appendChildren(StringBuilder out, TreeNode root) {
        appendChildren(out, root, true);
    }

    private static void appendChildren(StringBuilder out, TreeNode root, boolean includeSizes) {
        Deque<RenderFrame> stack = new ArrayDeque<>();
        pushChildren(stack, root, "");
        while (!stack.isEmpty()) {
            RenderFrame frame = stack.pop();
            out.append(frame.prefix()).append(frame.last() ? "└── " : "├── ");
            appendLabel(out, frame.node(), includeSizes);
            out.append('\n');
            String childPrefix = frame.prefix() + (frame.last() ? "    " : "│   ");
            pushChildren(stack, frame.node(), childPrefix);
        }
    }

    private static void pushChildren(Deque<RenderFrame> stack, TreeNode node, String prefix) {
        for (int i = node.children().size() - 1; i >= 0; i--) {
            stack.push(new RenderFrame(node.children().get(i), prefix,
                    i == node.children().size() - 1));
        }
    }

    private static void appendLabel(StringBuilder out, TreeNode node) {
        appendLabel(out, node, true);
    }

    private static void appendLabel(StringBuilder out, TreeNode node, boolean includeSizes) {
        out.append(node.name());
        if (node.kind() == TreeNode.Kind.DIRECTORY) {
            out.append('/');
        }
        if (includeSizes && node.size() >= 0 && node.kind() == TreeNode.Kind.FILE) {
            out.append("  [").append(FormatUtil.fileSize(node.size())).append(']');
        }
        if (node.note() != null && !node.note().isBlank()) {
            out.append(node.kind() == TreeNode.Kind.SYMLINK ? "  -> " : "  （")
                    .append(node.note());
            if (node.kind() != TreeNode.Kind.SYMLINK) {
                out.append('）');
            }
        }
    }

    private record RenderFrame(TreeNode node, String prefix, boolean last) {
    }
}
