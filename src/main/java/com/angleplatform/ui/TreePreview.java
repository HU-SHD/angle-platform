package com.angleplatform.ui;

import com.angleplatform.core.TreeNode;
import com.angleplatform.util.FormatUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.SwingConstants;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 目录树预览；对超大项目只渲染前 20000 个节点，完整内容仍可导出 TXT。
 */
public final class TreePreview extends JPanel {

    private static final int MAX_PREVIEW_NODES = 20_000;
    private final JTree tree = new JTree();
    private final JLabel badge = UiKit.badge("等待扫描", new Color(0xF3F4F6), Theme.MUTED);
    private int loadedNodes;

    public TreePreview() {
        super(new BorderLayout(0, 12));
        setOpaque(false);

        JPanel header = UiKit.transparent();
        header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
        header.add(UiKit.sectionTitle("项目树预览"));
        header.add(Box.createHorizontalGlue());
        header.add(badge);
        add(header, BorderLayout.NORTH);

        tree.setRootVisible(true);
        tree.setShowsRootHandles(true);
        tree.setRowHeight(28);
        tree.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        tree.setBackground(Theme.SURFACE);
        tree.setCellRenderer(new Renderer());
        tree.setToggleClickCount(2);
        tree.setLargeModel(true);
        tree.setInvokesStopCellEditing(true);
        setPlaceholder("扫描后在这里预览目录树");

        JScrollPane scroll = UiKit.scroll(tree);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.getViewport().setBackground(Theme.SURFACE);
        add(scroll, BorderLayout.CENTER);
    }

    public void setPlaceholder(String message) {
        boolean error = message != null && (message.contains("失败") || message.contains("错误"));
        TreeNode placeholder = new TreeNode(message,
                error ? TreeNode.Kind.ERROR : TreeNode.Kind.DIRECTORY);
        DefaultMutableTreeNode root = new DefaultMutableTreeNode(placeholder);
        tree.setModel(new DefaultTreeModel(root));
        tree.expandRow(0);
        badge.setText("等待操作");
        badge.setBackground(new Color(0xF3F4F6));
        badge.setForeground(Theme.MUTED);
        loadedNodes = 0;
    }

    public void setTree(TreeNode root, String badgeText, boolean expandAll) {
        ModelResult result = buildModel(root);
        tree.setModel(new DefaultTreeModel(result.root()));
        tree.expandRow(0);
        loadedNodes = result.count();
        badge.setText(badgeText + (result.truncated() ? " · 预览截断" : ""));
        badge.setBackground(result.truncated() ? Theme.WARNING_SOFT : Theme.PRIMARY_SOFT);
        badge.setForeground(result.truncated() ? Theme.WARNING : Theme.PRIMARY);
        if (expandAll && result.count() <= 500) {
            expandAllRows();
        } else {
            expandFirstLevels(2, 120);
        }
        if (tree.getRowCount() > 0) {
            tree.setSelectionRow(0);
        }
    }

    public int loadedNodes() {
        return loadedNodes;
    }

    private ModelResult buildModel(TreeNode root) {
        DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode(root);
        record Pair(TreeNode source, DefaultMutableTreeNode target) {
        }
        Deque<Pair> stack = new ArrayDeque<>();
        stack.push(new Pair(root, rootNode));
        int count = 1;
        boolean truncated = false;
        while (!stack.isEmpty()) {
            Pair pair = stack.pop();
            List<Pair> directories = new ArrayList<>();
            for (int i = 0; i < pair.source().children().size(); i++) {
                if (count >= MAX_PREVIEW_NODES) {
                    DefaultMutableTreeNode marker = new DefaultMutableTreeNode(
                            new TreeNode("… 预览节点过多，完整内容请导出 TXT", TreeNode.Kind.ERROR));
                    pair.target().add(marker);
                    truncated = true;
                    break;
                }
                TreeNode child = pair.source().children().get(i);
                DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(child);
                pair.target().add(childNode);
                count++;
                if (!child.children().isEmpty()) {
                    directories.add(new Pair(child, childNode));
                }
            }
            for (int i = directories.size() - 1; i >= 0; i--) {
                stack.push(directories.get(i));
            }
            if (truncated) {
                break;
            }
        }
        return new ModelResult(rootNode, count, truncated);
    }

    private void expandAllRows() {
        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }
    }

    private void expandFirstLevels(int maxDepth, int maxExpanded) {
        Deque<DefaultMutableTreeNode> queue = new ArrayDeque<>();
        Deque<Integer> depths = new ArrayDeque<>();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        queue.add(root);
        depths.add(0);
        int expanded = 0;
        while (!queue.isEmpty() && expanded < maxExpanded) {
            DefaultMutableTreeNode node = queue.removeFirst();
            int depth = depths.removeFirst();
            if (depth >= maxDepth) {
                continue;
            }
            tree.expandPath(new TreePath(node.getPath()));
            expanded++;
            for (int i = 0; i < node.getChildCount(); i++) {
                queue.addLast((DefaultMutableTreeNode) node.getChildAt(i));
                depths.addLast(depth + 1);
            }
        }
    }

    private static String meta(TreeNode node) {
        if (node.kind() == TreeNode.Kind.SYMLINK) {
            return node.note() == null ? "链接" : node.note();
        }
        if (node.kind() == TreeNode.Kind.ERROR) {
            return node.note() == null ? "读取异常" : node.note();
        }
        if (node.kind() == TreeNode.Kind.FILE && node.size() >= 0) {
            return FormatUtil.fileSize(node.size());
        }
        if (node.note() != null) {
            return node.note();
        }
        return "";
    }

    private static final class Renderer extends JPanel implements TreeCellRenderer {
        private final JLabel icon = new JLabel();
        private final JLabel name = new JLabel();
        private final JLabel meta = new JLabel();

        private Renderer() {
            super(new BorderLayout(9, 0));
            setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 8));
            icon.setPreferredSize(new Dimension(18, 18));
            name.setFont(Theme.font(Font.PLAIN, 13));
            meta.setFont(Theme.font(Font.PLAIN, 11));
            meta.setForeground(Theme.FAINT);
            meta.setHorizontalAlignment(SwingConstants.RIGHT);
            add(icon, BorderLayout.WEST);
            add(name, BorderLayout.CENTER);
            add(meta, BorderLayout.EAST);
        }

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected,
                                                      boolean expanded, boolean leaf, int row,
                                                      boolean hasFocus) {
            Object user = value instanceof DefaultMutableTreeNode node ? node.getUserObject() : value;
            if (!(user instanceof TreeNode item)) {
                name.setText(String.valueOf(value));
                meta.setText("");
                icon.setIcon(null);
                return this;
            }
            setBackground(selected ? Theme.PRIMARY_SOFT : Theme.SURFACE);
            boolean directory = item.isDirectory();
            String display = item.name() + (directory && !item.name().startsWith("…") ? "/" : "");
            name.setText(display);
            name.setFont(Theme.font(directory ? Font.BOLD : Font.PLAIN, 13));
            name.setForeground(item.kind() == TreeNode.Kind.ERROR ? Theme.DANGER
                    : directory ? Theme.TEXT : new Color(0x374151));
            meta.setText(FormatUtil.oneLine(meta(item), 44));
            meta.setForeground(item.kind() == TreeNode.Kind.ERROR ? Theme.DANGER
                    : item.kind() == TreeNode.Kind.SYMLINK ? Theme.WARNING : Theme.FAINT);
            icon.setIcon(iconFor(item));
            setToolTipText(meta(item).isBlank() ? item.name() : item.name() + " · " + meta(item));
            return this;
        }

        private static javax.swing.Icon iconFor(TreeNode item) {
            return switch (item.kind()) {
                case DIRECTORY -> UiKit.icon("folder", new Color(0xD97706), 18);
                case FILE -> UiKit.icon("file", new Color(0x64748B), 18);
                case SYMLINK -> UiKit.icon("convert", Theme.WARNING, 18);
                case ERROR -> UiKit.icon("info", Theme.DANGER, 18);
            };
        }
    }

    private record ModelResult(DefaultMutableTreeNode root, int count, boolean truncated) {
    }
}
