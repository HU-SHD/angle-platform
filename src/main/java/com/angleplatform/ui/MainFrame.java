package com.angleplatform.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public final class MainFrame extends JFrame {

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel pages = new JPanel(cardLayout);
    private final List<NavButton> navButtons = new ArrayList<>();
    private final JLabel statusLabel = new JLabel("就绪");
    private final JLabel statusDetail = new JLabel("所有文件只在本机处理");

    public MainFrame() {
        this(List.of());
    }

    public MainFrame(List<java.nio.file.Path> initialFiles) {
        super("Angle Platform · 项目结构工具箱");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1080, 720));
        setSize(1240, 820);
        setLocationRelativeTo(null);
        setIconImage(buildWindowIcon());

        ScanPanel scanPanel = new ScanPanel(this::setStatus);
        ScaffoldPanel scaffoldPanel = new ScaffoldPanel(this::setStatus);
        ConvertPanel convertPanel = new ConvertPanel(this::setStatus);
        TablePanel tablePanel = new TablePanel(this::setStatus);
        BackupPanel backupPanel = new BackupPanel(this::setStatus);
        PromptPanel promptPanel = new PromptPanel(this::setStatus);

        JPanel pageHost = new JPanel(new BorderLayout());
        pageHost.setOpaque(false);
        pages.setOpaque(false);
        pages.add(wrapPage(scanPanel), "scan");
        pages.add(wrapPage(scaffoldPanel), "scaffold");
        pages.add(wrapPage(convertPanel), "convert");
        pages.add(wrapPage(tablePanel), "table");
        pages.add(wrapPage(backupPanel), "backup");
        pages.add(wrapPage(promptPanel), "prompt");
        pageHost.add(pages, BorderLayout.CENTER);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BG);
        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildSidebar(), BorderLayout.WEST);
        root.add(pageHost, BorderLayout.CENTER);
        root.add(buildStatusBar(), BorderLayout.SOUTH);
        setContentPane(root);

        if (initialFiles != null && !initialFiles.isEmpty()) {
            List<java.nio.file.Path> convertFiles = new ArrayList<>();
            List<java.nio.file.Path> tableFiles = new ArrayList<>();
            for (java.nio.file.Path file : initialFiles) {
                String extension = com.angleplatform.util.PathUtil.extension(
                        file.getFileName() == null ? "" : file.getFileName().toString());
                if (List.of("csv", "xlsx", "xls", "tsv").contains(extension)) {
                    tableFiles.add(file);
                } else {
                    convertFiles.add(file);
                }
            }
            convertPanel.addExternalFiles(convertFiles);
            tablePanel.addExternalFiles(tableFiles);
            if (!tableFiles.isEmpty() && convertFiles.isEmpty()) {
                selectPage(3);
            } else if (!convertFiles.isEmpty()) {
                selectPage(2);
            } else {
                selectPage(0);
            }
        } else {
            selectPage(0);
        }
    }

    private JComponent wrapPage(JComponent page) {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(BorderFactory.createEmptyBorder(22, 26, 18, 26));
        wrapper.add(page, BorderLayout.CENTER);
        return wrapper;
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.SURFACE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 22, 12, 24)));
        header.setPreferredSize(new Dimension(100, 72));

        JPanel brand = UiKit.transparent();
        brand.setLayout(new BoxLayout(brand, BoxLayout.X_AXIS));
        JLabel logo = new JLabel(UiKit.logo(42));
        brand.add(logo);
        brand.add(Box.createHorizontalStrut(12));

        JPanel titles = UiKit.transparent();
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel name = new JLabel("Angle Platform");
        name.setFont(Theme.font(Font.BOLD, 18));
        name.setForeground(Theme.TEXT);
        JLabel tagline = new JLabel("项目结构 · 表格 · 备份 · Prompt");
        tagline.setFont(Theme.font(Font.PLAIN, 11));
        tagline.setForeground(Theme.MUTED);
        titles.add(name);
        titles.add(Box.createVerticalStrut(2));
        titles.add(tagline);
        brand.add(titles);

        JPanel right = UiKit.transparent();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.add(UiKit.badge("LOCAL · 本地处理", Theme.SUCCESS_SOFT, Theme.SUCCESS));
        right.add(Box.createHorizontalStrut(8));
        right.add(UiKit.badge("v1.1.0", Theme.PRIMARY_SOFT, Theme.PRIMARY));

        header.add(brand, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(Theme.SURFACE);
        sidebar.setPreferredSize(new Dimension(218, 100));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.BORDER));

        JPanel nav = new JPanel();
        nav.setOpaque(false);
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setBorder(BorderFactory.createEmptyBorder(20, 16, 16, 16));

        JLabel section = new JLabel("工作台");
        section.setFont(Theme.font(Font.BOLD, 10));
        section.setForeground(Theme.FAINT);
        section.setBorder(BorderFactory.createEmptyBorder(0, 12, 8, 0));
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        nav.add(section);

        addNav(nav, "目录扫描", "scan", 0);
        nav.add(Box.createVerticalStrut(4));
        addNav(nav, "YAML 建目录", "tree", 1);
        nav.add(Box.createVerticalStrut(4));
        addNav(nav, "格式转换", "convert", 2);
        nav.add(Box.createVerticalStrut(4));
        addNav(nav, "表格转换", "table", 3);
        nav.add(Box.createVerticalStrut(4));
        addNav(nav, "项目备份", "backup", 4);
        nav.add(Box.createVerticalStrut(4));
        addNav(nav, "Prompt 助手", "prompt", 5);

        JPanel footer = new JPanel();
        footer.setOpaque(false);
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setBorder(BorderFactory.createEmptyBorder(10, 20, 20, 20));

        JPanel tip = new JPanel();
        tip.setOpaque(false);
        tip.setLayout(new BoxLayout(tip, BoxLayout.Y_AXIS));
        tip.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));
        JLabel tipTitle = new JLabel("开箱即用");
        tipTitle.setFont(Theme.font(Font.BOLD, 12));
        tipTitle.setForeground(Theme.TEXT);
        JLabel tipText = new JLabel("<html>无需安装 Java。<br>程序自带运行时，<br>所有数据留在本机。</html>");
        tipText.setFont(Theme.font(Font.PLAIN, 11));
        tipText.setForeground(Theme.MUTED);
        tip.add(tipTitle);
        tip.add(Box.createVerticalStrut(5));
        tip.add(tipText);
        footer.add(tip);
        footer.add(Box.createVerticalStrut(12));
        JLabel version = new JLabel("Angle Platform 1.1.0");
        version.setFont(Theme.font(Font.PLAIN, 10));
        version.setForeground(Theme.FAINT);
        footer.add(version);

        sidebar.add(nav, BorderLayout.NORTH);
        sidebar.add(footer, BorderLayout.SOUTH);
        return sidebar;
    }

    private void addNav(JPanel parent, String title, String iconType, int index) {
        NavButton button = new NavButton(title, iconType);
        button.addActionListener(e -> selectPage(index));
        navButtons.add(button);
        parent.add(button);
    }

    private JComponent buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(Theme.SURFACE);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(6, 24, 6, 24)));
        bar.setPreferredSize(new Dimension(100, 30));

        JPanel left = UiKit.transparent();
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        JLabel dot = new JLabel("●");
        dot.setFont(Theme.font(Font.PLAIN, 8));
        dot.setForeground(Theme.SUCCESS);
        left.add(dot);
        left.add(Box.createHorizontalStrut(6));
        statusLabel.setFont(Theme.font(Font.PLAIN, 11));
        statusLabel.setForeground(Theme.MUTED);
        left.add(statusLabel);

        statusDetail.setFont(Theme.font(Font.PLAIN, 10));
        statusDetail.setForeground(Theme.FAINT);
        bar.add(left, BorderLayout.WEST);
        bar.add(statusDetail, BorderLayout.EAST);
        return bar;
    }

    private void selectPage(int index) {
        String[] names = {"scan", "scaffold", "convert", "table", "backup", "prompt"};
        String[] labels = {"目录扫描", "YAML 建目录", "格式转换", "表格转换", "项目备份", "Prompt 助手"};
        if (index < 0 || index >= names.length) {
            return;
        }
        cardLayout.show(pages, names[index]);
        for (int i = 0; i < navButtons.size(); i++) {
            navButtons.get(i).setNavSelected(i == index);
        }
        setTitle("Angle Platform · " + labels[index]);
        setStatus("当前模块：" + labels[index]);
    }

    public void setStatus(String message) {
        statusLabel.setText(message == null || message.isBlank() ? "就绪" : message);
    }

    private BufferedImage buildWindowIcon() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            UiKit.logo(64).paintIcon(this, g, 0, 0);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static final class NavButton extends JButton {
        private final String iconType;
        private boolean selected;
        private boolean hovered;

        private NavButton(String text, String iconType) {
            super(text, UiKit.icon(iconType, Theme.MUTED, 18));
            this.iconType = iconType;
            setHorizontalAlignment(SwingConstants.LEFT);
            setIconTextGap(12);
            setFont(Theme.font(Font.PLAIN, 13));
            setForeground(new Color(0x4B5563));
            setBorder(BorderFactory.createEmptyBorder(0, 42, 0, 12));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            setPreferredSize(new Dimension(186, 44));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        private void setNavSelected(boolean selected) {
            this.selected = selected;
            setFont(Theme.font(selected ? Font.BOLD : Font.PLAIN, 13));
            setForeground(selected ? Theme.PRIMARY : new Color(0x4B5563));
            setIcon(UiKit.icon(iconType, selected ? Theme.PRIMARY : Theme.MUTED, 18));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (selected) {
                    g.setColor(Theme.PRIMARY_SOFT);
                    g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                    g.setColor(Theme.PRIMARY);
                    g.fillRoundRect(0, 11, 3, getHeight() - 22, 3, 3);
                } else if (hovered) {
                    g.setColor(Theme.HOVER);
                    g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                }
            } finally {
                g.dispose();
            }
            super.paintComponent(graphics);
        }
    }
}
