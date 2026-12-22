package com.angleplatform.ui;

import com.angleplatform.util.FormatUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class UiKit {

    private UiKit() {
    }

    public static JLabel pageTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.BOLD, 24));
        label.setForeground(Theme.TEXT);
        return label;
    }

    public static JLabel pageDescription(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(Theme.MUTED);
        return label;
    }

    public static JLabel sectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.BOLD, 14));
        label.setForeground(Theme.TEXT);
        return label;
    }

    public static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(Theme.TEXT);
        return label;
    }

    public static JLabel hint(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 12));
        label.setForeground(Theme.MUTED);
        return label;
    }

    public static JLabel badge(String text, Color background, Color foreground) {
        JLabel label = new JLabel(text);
        label.setOpaque(true);
        label.setBackground(background);
        label.setForeground(foreground);
        label.setFont(Theme.font(Font.BOLD, 11));
        label.setBorder(BorderFactory.createEmptyBorder(4, 9, 4, 9));
        return label;
    }

    public static JPanel transparent() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        return panel;
    }

    public static JPanel row(int gap, Component... components) {
        JPanel panel = transparent();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        for (int i = 0; i < components.length; i++) {
            if (i > 0) {
                panel.add(Box.createHorizontalStrut(gap));
            }
            panel.add(components[i]);
        }
        return panel;
    }

    public static JButton primaryButton(String text) {
        return button(text, Theme.PRIMARY, Color.WHITE, "roundRect");
    }

    public static JButton secondaryButton(String text) {
        return button(text, new Color(0xEEF0F4), Theme.TEXT, "roundRect");
    }

    public static JButton ghostButton(String text) {
        JButton button = new JButton(text);
        button.setFont(Theme.font(Font.PLAIN, 12));
        button.setForeground(Theme.MUTED);
        button.setBackground(new Color(0, 0, 0, 0));
        button.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setForeground(Theme.PRIMARY);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setForeground(Theme.MUTED);
            }
        });
        return button;
    }

    private static JButton button(String text, Color background, Color foreground, String type) {
        JButton button = new JButton(text);
        button.setFont(Theme.font(Font.BOLD, 12));
        button.setBackground(background);
        button.setForeground(foreground);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.putClientProperty("JButton.buttonType", type);
        button.setMargin(new Insets(8, 16, 8, 16));
        return button;
    }

    public static JTextField field(String placeholder) {
        JTextField field = new JTextField();
        field.setFont(Theme.font(Font.PLAIN, 13));
        field.setForeground(Theme.TEXT);
        field.setCaretColor(Theme.PRIMARY);
        field.setMargin(new Insets(7, 10, 7, 10));
        field.putClientProperty("JTextField.placeholderText", placeholder);
        field.putClientProperty("JComponent.roundRect", true);
        field.setMinimumSize(new Dimension(80, 36));
        field.setPreferredSize(new Dimension(280, 36));
        return field;
    }

    public static JComboBox<String> combo(String... items) {
        JComboBox<String> combo = new JComboBox<>(items);
        combo.setFont(Theme.font(Font.PLAIN, 13));
        combo.setForeground(Theme.TEXT);
        combo.setBackground(Theme.SURFACE);
        combo.putClientProperty("JComponent.roundRect", true);
        combo.setPreferredSize(new Dimension(170, 36));
        return combo;
    }

    public static JCheckBox check(String text, boolean selected) {
        JCheckBox box = new JCheckBox(text, selected);
        box.setFont(Theme.font(Font.PLAIN, 12));
        box.setForeground(Theme.TEXT);
        box.setOpaque(false);
        box.setFocusPainted(false);
        box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return box;
    }

    public static JScrollPane scroll(Component view) {
        return scroll(view, Theme.SURFACE);
    }

    public static javax.swing.JSplitPane split(javax.swing.JComponent left,
                                                javax.swing.JComponent right,
                                                double ratio) {
        javax.swing.JSplitPane split = new javax.swing.JSplitPane(
                javax.swing.JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setBorder(null);
        split.setOpaque(false);
        split.setDividerSize(10);
        split.setResizeWeight(ratio);
        split.setContinuousLayout(true);
        int position = (int) Math.round(1_000 * ratio);
        // 在首次布局完成后设置比例，避免 preferredSize 覆盖 dividerLocation。
        SwingUtilities.invokeLater(() -> split.setDividerLocation(position / 1_000.0));
        split.addComponentListener(new java.awt.event.ComponentAdapter() {
            private boolean initialized;

            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                if (!initialized && split.getWidth() > 50) {
                    initialized = true;
                    split.setDividerLocation(position / 1_000.0);
                }
            }
        });
        return split;
    }

    public static JScrollPane scroll(Component view, Color background) {
        JScrollPane pane = new JScrollPane(view);
        pane.setBorder(BorderFactory.createEmptyBorder());
        pane.getViewport().setBackground(background);
        pane.getVerticalScrollBar().setUnitIncrement(18);
        pane.getHorizontalScrollBar().setUnitIncrement(18);
        pane.setOpaque(false);
        return pane;
    }

    public static JTextArea textArea(int rows, int columns, boolean editable) {
        JTextArea area = new JTextArea(rows, columns);
        area.setEditable(editable);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(Theme.font(Font.PLAIN, 12));
        area.setForeground(Theme.TEXT);
        area.setBackground(Theme.LOG_BG);
        area.setCaretColor(Theme.PRIMARY);
        area.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        return area;
    }

    public static void addTextChangeListener(JTextField field, Runnable action) {
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                action.run();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                action.run();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                action.run();
            }
        });
    }

    public static Path chooseDirectory(Component parent, String title, String current) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        applyCurrentDirectory(chooser, current);
        if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        }
        return null;
    }

    public static Path chooseYamlFile(Component parent, String current) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择 YAML 项目结构文件");
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("YAML 文件 (*.yaml, *.yml)", "yaml", "yml"));
        applyCurrentDirectory(chooser, current);
        if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        }
        return null;
    }

    public static Path chooseSaveFile(Component parent, String title, Path suggested, String fallbackName) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setAcceptAllFileFilterUsed(true);
        if (suggested != null) {
            Path absolute = suggested.toAbsolutePath();
            Path parentDir = Files.isDirectory(absolute) ? absolute : absolute.getParent();
            if (parentDir != null && Files.isDirectory(parentDir)) {
                chooser.setCurrentDirectory(parentDir.toFile());
            }
            chooser.setSelectedFile((Files.isDirectory(absolute)
                    ? absolute.resolve(fallbackName) : absolute).toFile());
        } else {
            chooser.setSelectedFile(new File(System.getProperty("user.home"), fallbackName));
        }
        if (chooser.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        }
        return null;
    }

    public static List<Path> chooseConvertFiles(Component parent, String current) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择要转换的文件（可多选）");
        chooser.setMultiSelectionEnabled(true);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter(
                "支持的格式 (*.txt, *.md, *.yaml, *.yml, *.xml)",
                "txt", "text", "md", "markdown", "yaml", "yml", "xml"));
        applyCurrentDirectory(chooser, current);
        if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            List<Path> result = new ArrayList<>();
            for (File file : chooser.getSelectedFiles()) {
                result.add(file.toPath().toAbsolutePath().normalize());
            }
            if (result.isEmpty() && chooser.getSelectedFile() != null) {
                result.add(chooser.getSelectedFile().toPath().toAbsolutePath().normalize());
            }
            return result;
        }
        return List.of();
    }

    public static List<Path> chooseTableFiles(Component parent, String current) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择表格文件（可多选）");
        chooser.setMultiSelectionEnabled(true);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter(
                "表格文件 (*.csv, *.xlsx, *.xls, *.txt, *.tsv)",
                "csv", "xlsx", "xls", "txt", "tsv"));
        applyCurrentDirectory(chooser, current);
        if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            List<Path> result = new ArrayList<>();
            for (File file : chooser.getSelectedFiles()) {
                result.add(file.toPath().toAbsolutePath().normalize());
            }
            if (result.isEmpty() && chooser.getSelectedFile() != null) {
                result.add(chooser.getSelectedFile().toPath().toAbsolutePath().normalize());
            }
            return result;
        }
        return List.of();
    }

    public static Path chooseReadmeFile(Component parent, String current) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择 README 文件");
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter(
                "README (*.md, *.markdown, *.txt, *.rst)",
                "md", "markdown", "txt", "rst"));
        applyCurrentDirectory(chooser, current);
        if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        }
        return null;
    }

    private static void applyCurrentDirectory(JFileChooser chooser, String current) {
        if (current == null || current.isBlank()) {
            return;
        }
        try {
            Path path = Path.of(current.trim()).toAbsolutePath();
            if (!Files.isDirectory(path)) {
                path = path.getParent();
            }
            if (path != null && Files.isDirectory(path)) {
                chooser.setCurrentDirectory(path.toFile());
            }
        } catch (RuntimeException ignored) {
            // 路径非法时使用文件选择器的默认目录。
        }
    }

    public static void openDirectory(Component parent, Path directory) {
        if (directory == null) {
            showInfo(parent, "提示", "还没有可打开的输出目录。");
            return;
        }
        try {
            if (!Files.exists(directory)) {
                showInfo(parent, "目录不存在", "目录还没有创建：\n" + directory);
                return;
            }
            if (!java.awt.Desktop.isDesktopSupported()) {
                showInfo(parent, "无法打开", "当前系统不支持调用文件管理器。\n路径：\n" + directory);
                return;
            }
            java.awt.Desktop.getDesktop().open(directory.toFile());
        } catch (Exception ex) {
            showError(parent, "打开目录失败", ex.getMessage() + "\n\n路径：\n" + directory);
        }
    }

    public static void showInfo(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, buildMessageArea(message, Theme.SUCCESS),
                title, JOptionPane.INFORMATION_MESSAGE);
    }

    public static void showWarning(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, buildMessageArea(message, Theme.WARNING),
                title, JOptionPane.WARNING_MESSAGE);
    }

    public static void showError(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, buildMessageArea(message, Theme.DANGER),
                title, JOptionPane.ERROR_MESSAGE);
    }

    public static boolean confirm(Component parent, String title, String message) {
        JTextArea area = messageArea(message);
        int result = JOptionPane.showConfirmDialog(parent, new JScrollPane(area), title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        return result == JOptionPane.OK_OPTION;
    }

    public static void showLongText(Component parent, String title, String text) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setFont(Theme.font(Font.PLAIN, 12));
        area.setForeground(Theme.TEXT);
        area.setBackground(Theme.LOG_BG);
        area.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        area.setCaretPosition(0);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(720, 460));
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        JOptionPane.showMessageDialog(parent, scroll, title, JOptionPane.INFORMATION_MESSAGE);
    }

    private static JTextArea buildMessageArea(String message, Color accent) {
        JTextArea area = messageArea(message);
        area.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 3, 0, 0, accent),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        return area;
    }

    private static JTextArea messageArea(String message) {
        JTextArea area = new JTextArea(message == null ? "" : message);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(Theme.font(Font.PLAIN, 12));
        area.setBackground(Theme.SURFACE);
        area.setForeground(Theme.TEXT);
        area.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        area.setPreferredSize(new Dimension(520, Math.min(300,
                40 + Math.max(1, message == null ? 1 : message.split("\n").length) * 18)));
        area.setCaretPosition(0);
        return area;
    }

    public static void onEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeLater(action);
        }
    }

    public static String size(long bytes) {
        return FormatUtil.fileSize(bytes);
    }

    public static Icon icon(String type, Color color, int size) {
        return new VectorIcon(type, color, size);
    }

    public static Icon logo(int size) {
        return new LogoIcon(size);
    }

    private static final class VectorIcon implements Icon {
        private final String type;
        private final Color color;
        private final int size;

        private VectorIcon(String type, Color color, int size) {
            this.type = type;
            this.color = color;
            this.size = size;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.translate(x, y);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.setStroke(new BasicStroke(Math.max(1.4f, size / 10f),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                float s = size;
                switch (type) {
                    case "folder" -> paintFolder(g, s);
                    case "file" -> paintFile(g, s);
                    case "tree" -> paintTree(g, s);
                    case "convert" -> paintConvert(g, s);
                    case "scan" -> paintScan(g, s);
                    case "plus" -> paintPlus(g, s);
                    case "info" -> paintInfo(g, s);
                    case "chevronDown" -> paintChevron(g, s, true);
                    case "chevronRight" -> paintChevron(g, s, false);
                    case "table" -> paintTable(g, s);
                    case "backup" -> paintBackup(g, s);
                    case "prompt" -> paintPrompt(g, s);
                    default -> g.fillOval(2, 2, size - 4, size - 4);
                }
            } finally {
                g.dispose();
            }
        }

        private void paintFolder(Graphics2D g, float s) {
            Path2D.Float folder = new Path2D.Float();
            folder.moveTo(s * 0.10f, s * 0.28f);
            folder.lineTo(s * 0.38f, s * 0.28f);
            folder.lineTo(s * 0.47f, s * 0.40f);
            folder.lineTo(s * 0.88f, s * 0.40f);
            folder.lineTo(s * 0.88f, s * 0.78f);
            folder.lineTo(s * 0.10f, s * 0.78f);
            folder.closePath();
            g.draw(folder);
            g.drawLine(Math.round(s * 0.10f), Math.round(s * 0.46f),
                    Math.round(s * 0.88f), Math.round(s * 0.46f));
        }

        private void paintFile(Graphics2D g, float s) {
            Path2D.Float file = new Path2D.Float();
            file.moveTo(s * 0.26f, s * 0.12f);
            file.lineTo(s * 0.60f, s * 0.12f);
            file.lineTo(s * 0.76f, s * 0.30f);
            file.lineTo(s * 0.76f, s * 0.88f);
            file.lineTo(s * 0.26f, s * 0.88f);
            file.closePath();
            g.draw(file);
            g.drawLine(Math.round(s * 0.60f), Math.round(s * 0.12f),
                    Math.round(s * 0.60f), Math.round(s * 0.30f));
            g.drawLine(Math.round(s * 0.60f), Math.round(s * 0.30f),
                    Math.round(s * 0.76f), Math.round(s * 0.30f));
            g.drawLine(Math.round(s * 0.36f), Math.round(s * 0.52f),
                    Math.round(s * 0.66f), Math.round(s * 0.52f));
            g.drawLine(Math.round(s * 0.36f), Math.round(s * 0.66f),
                    Math.round(s * 0.66f), Math.round(s * 0.66f));
        }

        private void paintTree(Graphics2D g, float s) {
            int left = Math.round(s * 0.20f);
            int right = Math.round(s * 0.74f);
            int top = Math.round(s * 0.20f);
            int mid = Math.round(s * 0.50f);
            int bottom = Math.round(s * 0.80f);
            g.drawLine(left + 3, top + 2, left + 3, bottom - 2);
            g.drawLine(left + 3, mid, right - 1, mid);
            g.drawLine(left + 3, top + 2, right - 1, top + 2);
            g.drawLine(left + 3, bottom - 2, right - 1, bottom - 2);
            g.fillOval(left, top, 6, 6);
            g.fillOval(right - 4, top - 1, 6, 6);
            g.fillOval(right - 4, mid - 1, 6, 6);
            g.fillOval(right - 4, bottom - 3, 6, 6);
        }

        private void paintConvert(Graphics2D g, float s) {
            int top = Math.round(s * 0.30f);
            int bottom = Math.round(s * 0.70f);
            g.drawLine(Math.round(s * 0.16f), top, Math.round(s * 0.82f), top);
            g.drawLine(Math.round(s * 0.68f), top - Math.round(s * 0.14f),
                    Math.round(s * 0.82f), top);
            g.drawLine(Math.round(s * 0.68f), top + Math.round(s * 0.14f),
                    Math.round(s * 0.82f), top);
            g.drawLine(Math.round(s * 0.84f), bottom, Math.round(s * 0.18f), bottom);
            g.drawLine(Math.round(s * 0.32f), bottom - Math.round(s * 0.14f),
                    Math.round(s * 0.18f), bottom);
            g.drawLine(Math.round(s * 0.32f), bottom + Math.round(s * 0.14f),
                    Math.round(s * 0.18f), bottom);
        }

        private void paintScan(Graphics2D g, float s) {
            int diameter = Math.round(s * 0.52f);
            g.drawOval(Math.round(s * 0.12f), Math.round(s * 0.12f), diameter, diameter);
            g.drawLine(Math.round(s * 0.58f), Math.round(s * 0.58f),
                    Math.round(s * 0.86f), Math.round(s * 0.86f));
        }

        private void paintPlus(Graphics2D g, float s) {
            g.drawRoundRect(Math.round(s * 0.14f), Math.round(s * 0.14f),
                    Math.round(s * 0.72f), Math.round(s * 0.72f),
                    Math.round(s * 0.16f), Math.round(s * 0.16f));
            g.drawLine(Math.round(s * 0.50f), Math.round(s * 0.30f),
                    Math.round(s * 0.50f), Math.round(s * 0.70f));
            g.drawLine(Math.round(s * 0.30f), Math.round(s * 0.50f),
                    Math.round(s * 0.70f), Math.round(s * 0.50f));
        }

        private void paintInfo(Graphics2D g, float s) {
            g.drawOval(Math.round(s * 0.12f), Math.round(s * 0.12f),
                    Math.round(s * 0.76f), Math.round(s * 0.76f));
            g.drawLine(Math.round(s * 0.50f), Math.round(s * 0.44f),
                    Math.round(s * 0.50f), Math.round(s * 0.68f));
            g.fillOval(Math.round(s * 0.46f), Math.round(s * 0.28f),
                    Math.max(2, Math.round(s * 0.08f)), Math.max(2, Math.round(s * 0.08f)));
        }

        private void paintChevron(Graphics2D g, float s, boolean down) {
            if (down) {
                g.drawLine(Math.round(s * 0.24f), Math.round(s * 0.38f),
                        Math.round(s * 0.50f), Math.round(s * 0.64f));
                g.drawLine(Math.round(s * 0.50f), Math.round(s * 0.64f),
                        Math.round(s * 0.76f), Math.round(s * 0.38f));
            } else {
                g.drawLine(Math.round(s * 0.38f), Math.round(s * 0.24f),
                        Math.round(s * 0.64f), Math.round(s * 0.50f));
                g.drawLine(Math.round(s * 0.64f), Math.round(s * 0.50f),
                        Math.round(s * 0.38f), Math.round(s * 0.76f));
            }
        }

        private void paintTable(Graphics2D g, float s) {
            g.drawRoundRect(Math.round(s * 0.14f), Math.round(s * 0.18f),
                    Math.round(s * 0.72f), Math.round(s * 0.64f),
                    Math.round(s * 0.10f), Math.round(s * 0.10f));
            g.drawLine(Math.round(s * 0.14f), Math.round(s * 0.42f),
                    Math.round(s * 0.86f), Math.round(s * 0.42f));
            g.drawLine(Math.round(s * 0.14f), Math.round(s * 0.63f),
                    Math.round(s * 0.86f), Math.round(s * 0.63f));
            g.drawLine(Math.round(s * 0.42f), Math.round(s * 0.18f),
                    Math.round(s * 0.42f), Math.round(s * 0.82f));
            g.drawLine(Math.round(s * 0.66f), Math.round(s * 0.18f),
                    Math.round(s * 0.66f), Math.round(s * 0.82f));
        }

        private void paintBackup(Graphics2D g, float s) {
            g.drawRoundRect(Math.round(s * 0.14f), Math.round(s * 0.28f),
                    Math.round(s * 0.72f), Math.round(s * 0.54f),
                    Math.round(s * 0.08f), Math.round(s * 0.08f));
            g.drawLine(Math.round(s * 0.14f), Math.round(s * 0.42f),
                    Math.round(s * 0.86f), Math.round(s * 0.42f));
            g.drawLine(Math.round(s * 0.36f), Math.round(s * 0.56f),
                    Math.round(s * 0.64f), Math.round(s * 0.56f));
            g.drawLine(Math.round(s * 0.50f), Math.round(s * 0.10f),
                    Math.round(s * 0.50f), Math.round(s * 0.24f));
            g.drawLine(Math.round(s * 0.42f), Math.round(s * 0.17f),
                    Math.round(s * 0.50f), Math.round(s * 0.10f));
            g.drawLine(Math.round(s * 0.58f), Math.round(s * 0.17f),
                    Math.round(s * 0.50f), Math.round(s * 0.10f));
        }

        private void paintPrompt(Graphics2D g, float s) {
            Path2D.Float bubble = new Path2D.Float();
            bubble.moveTo(s * 0.14f, s * 0.20f);
            bubble.lineTo(s * 0.86f, s * 0.20f);
            bubble.lineTo(s * 0.86f, s * 0.64f);
            bubble.lineTo(s * 0.50f, s * 0.64f);
            bubble.lineTo(s * 0.34f, s * 0.80f);
            bubble.lineTo(s * 0.36f, s * 0.64f);
            bubble.lineTo(s * 0.14f, s * 0.64f);
            bubble.closePath();
            g.draw(bubble);
            g.drawLine(Math.round(s * 0.28f), Math.round(s * 0.36f),
                    Math.round(s * 0.72f), Math.round(s * 0.36f));
            g.drawLine(Math.round(s * 0.28f), Math.round(s * 0.50f),
                    Math.round(s * 0.60f), Math.round(s * 0.50f));
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }

    private static final class LogoIcon implements Icon {
        private final int size;

        private LogoIcon(int size) {
            this.size = size;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.translate(x, y);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new LinearGradientPaint(0, 0, size, size,
                        new float[]{0f, 1f},
                        new Color[]{new Color(0x6366F1), new Color(0x2563EB)}));
                g.fill(new RoundRectangle2D.Float(0, 0, size, size, size * 0.30f, size * 0.30f));
                g.setColor(new Color(255, 255, 255, 235));
                g.setStroke(new BasicStroke(size * 0.085f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int left = Math.round(size * 0.27f);
                int right = Math.round(size * 0.73f);
                int top = Math.round(size * 0.24f);
                int bottom = Math.round(size * 0.76f);
                g.drawLine(left, bottom, Math.round(size * 0.50f), top);
                g.drawLine(Math.round(size * 0.50f), top, right, bottom);
                g.drawLine(Math.round(size * 0.36f), Math.round(size * 0.60f),
                        Math.round(size * 0.64f), Math.round(size * 0.60f));
            } finally {
                g.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }
}
