package com.angleplatform.ui;

import com.angleplatform.core.prompt.ProjectPrompt;
import com.angleplatform.core.prompt.PromptBuilder;
import com.angleplatform.core.prompt.PromptOptions;
import com.angleplatform.core.prompt.PromptStyle;
import com.angleplatform.util.PathUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * 上传 README + 选择目录，自动生成可粘贴给大模型的项目解读 Prompt。
 */
public final class PromptPanel extends JPanel {

    private final Consumer<String> status;
    private final JTextField readmeField = UiKit.field("选择 README.md / README.txt");
    private final JTextField projectField = UiKit.field("选择 README 对应的项目根目录");
    private final JComboBox<PromptStyle> styleCombo = new JComboBox<>(PromptStyle.values());
    private final JTextArea extraArea = new JTextArea(3, 40);
    private final JTextArea promptArea = new JTextArea();
    private final JTextArea techArea = new JTextArea();
    private final JLabel readmeStat = statValue();
    private final JLabel treeStat = statValue();
    private final JLabel techStat = statValue();
    private final JLabel markerBadge = UiKit.badge("等待生成", new java.awt.Color(0xF3F4F6), Theme.MUTED);
    private final JButton generateButton = UiKit.primaryButton("生成 Prompt");
    private final JButton copyButton = UiKit.secondaryButton("复制到剪贴板");
    private final JButton saveButton = UiKit.ghostButton("保存为文件");
    private final LogView log = new LogView("生成记录");
    private final PromptBuilder builder = new PromptBuilder();

    private boolean busy;

    public PromptPanel(Consumer<String> status) {
        this.status = status;
        setLayout(new BorderLayout(0, 16));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        wireActions();
        copyButton.setEnabled(false);
        saveButton.setEnabled(false);
        promptArea.setText("选择 README 和项目目录，点击“生成 Prompt”。\n\n"
                + "工具会把 README、目录树、技术标记和任务要求组合成一段可直接粘贴的提示词。");
        techArea.setText("生成后会显示识别到的技术标记。");
        status.accept("Prompt 助手：上传 README + 目录生成提示词");
    }

    private JComponent buildHeader() {
        JPanel header = UiKit.transparent();
        header.setLayout(new BorderLayout());
        JPanel left = UiKit.transparent();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiKit.pageTitle("Prompt 助手"));
        left.add(Box.createVerticalStrut(4));
        left.add(UiKit.pageDescription("上传 README、选择项目目录，自动生成“让大模型读懂项目”的结构化提示词。"));
        header.add(left, BorderLayout.WEST);

        JPanel right = UiKit.transparent();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.add(UiKit.badge("README → Prompt", Theme.PRIMARY_SOFT, Theme.PRIMARY));
        right.add(Box.createHorizontalStrut(8));
        right.add(markerBadge);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildBody() {
        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setOpaque(false);
        body.add(buildFormCard(), BorderLayout.NORTH);
        body.add(buildPreviewSplit(), BorderLayout.CENTER);
        return body;
    }

    private JComponent buildFormCard() {
        CardPanel card = new CardPanel();
        card.setLayout(new GridBagLayout());

        addRow(card, 0, "README", readmeField, browseButton("浏览…", this::chooseReadme));
        addRow(card, 1, "项目目录", projectField, browseButton("浏览…", this::chooseProject));

        GridBagConstraints styleLabel = new GridBagConstraints();
        styleLabel.gridx = 0;
        styleLabel.gridy = 2;
        styleLabel.anchor = GridBagConstraints.WEST;
        styleLabel.insets = new Insets(0, 0, 8, 10);
        JLabel styleText = UiKit.label("生成风格");
        styleText.setPreferredSize(new Dimension(72, 34));
        card.add(styleText, styleLabel);

        GridBagConstraints styleField = new GridBagConstraints();
        styleField.gridx = 1;
        styleField.gridy = 2;
        styleField.anchor = GridBagConstraints.WEST;
        styleField.insets = new Insets(0, 0, 8, 8);
        styleCombo.setPreferredSize(new Dimension(180, 36));
        styleCombo.setFont(Theme.font(Font.PLAIN, 13));
        card.add(styleCombo, styleField);

        GridBagConstraints styleHint = new GridBagConstraints();
        styleHint.gridx = 2;
        styleHint.gridy = 2;
        styleHint.anchor = GridBagConstraints.WEST;
        styleHint.insets = new Insets(0, 0, 8, 0);
        card.add(UiKit.hint("项目解读 / 架构梳理 / 新人上手 / 代码审查"), styleHint);

        GridBagConstraints extraLabel = new GridBagConstraints();
        extraLabel.gridx = 0;
        extraLabel.gridy = 3;
        extraLabel.anchor = GridBagConstraints.NORTHWEST;
        extraLabel.insets = new Insets(3, 0, 8, 10);
        card.add(UiKit.label("补充要求"), extraLabel);

        extraArea.setFont(Theme.font(Font.PLAIN, 12));
        extraArea.setLineWrap(true);
        extraArea.setWrapStyleWord(true);
        extraArea.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
        extraArea.setBackground(Theme.SURFACE);
        extraArea.setForeground(Theme.TEXT);
        extraArea.setText("例如：重点分析模块边界和启动流程；用大一学生能听懂的话解释。");
        extraArea.setForeground(Theme.MUTED);
        extraArea.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                if (extraArea.getForeground() == Theme.MUTED) {
                    extraArea.setText("");
                    extraArea.setForeground(Theme.TEXT);
                }
            }
        });
        JScrollPane extraScroll = UiKit.scroll(extraArea);
        extraScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        extraScroll.setPreferredSize(new Dimension(200, 56));
        GridBagConstraints extraField = new GridBagConstraints();
        extraField.gridx = 1;
        extraField.gridy = 3;
        extraField.gridwidth = 2;
        extraField.weightx = 1;
        extraField.fill = GridBagConstraints.HORIZONTAL;
        extraField.insets = new Insets(0, 0, 8, 0);
        card.add(extraScroll, extraField);

        GridBagConstraints actions = new GridBagConstraints();
        actions.gridx = 0;
        actions.gridy = 4;
        actions.gridwidth = 3;
        actions.weightx = 1;
        actions.fill = GridBagConstraints.HORIZONTAL;
        card.add(buildActionRow(), actions);
        return card;
    }

    private JComponent buildActionRow() {
        JPanel row = UiKit.transparent();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.add(UiKit.hint("提示词会包含 README 摘录、目录树和明确的事实约束。"));
        row.add(Box.createHorizontalGlue());
        row.add(saveButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(copyButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(generateButton);
        return row;
    }

    private JComponent buildPreviewSplit() {
        CardPanel promptCard = new CardPanel(16);
        promptCard.setLayout(new BorderLayout(0, 12));
        promptCard.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel promptHeader = UiKit.transparent();
        promptHeader.setLayout(new BoxLayout(promptHeader, BoxLayout.X_AXIS));
        promptHeader.add(UiKit.sectionTitle("Prompt 预览"));
        promptHeader.add(Box.createHorizontalStrut(8));
        promptHeader.add(UiKit.badge("可直接粘贴", new java.awt.Color(0xF3F4F6), Theme.MUTED));
        promptCard.add(promptHeader, BorderLayout.NORTH);

        promptArea.setEditable(true);
        promptArea.setLineWrap(true);
        promptArea.setWrapStyleWord(true);
        promptArea.setFont(Theme.font(Font.PLAIN, 12));
        promptArea.setBackground(Theme.SURFACE);
        promptArea.setForeground(Theme.TEXT);
        promptArea.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        promptArea.setCaretPosition(0);
        JScrollPane promptScroll = UiKit.scroll(promptArea);
        promptScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        promptCard.add(promptScroll, BorderLayout.CENTER);

        CardPanel infoCard = new CardPanel(16);
        infoCard.setLayout(new BorderLayout(0, 12));
        infoCard.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel infoTop = new JPanel();
        infoTop.setOpaque(false);
        infoTop.setLayout(new BoxLayout(infoTop, BoxLayout.Y_AXIS));
        JPanel title = UiKit.row(10, UiKit.sectionTitle("生成信息"));
        infoTop.add(title);
        infoTop.add(Box.createVerticalStrut(8));
        JPanel stats = UiKit.transparent();
        stats.setLayout(new BoxLayout(stats, BoxLayout.X_AXIS));
        stats.add(metric("README", readmeStat));
        stats.add(Box.createHorizontalStrut(18));
        stats.add(metric("目录行", treeStat));
        stats.add(Box.createHorizontalStrut(18));
        stats.add(metric("技术项", techStat));
        infoTop.add(stats);
        infoTop.add(Box.createVerticalStrut(8));
        infoTop.add(UiKit.hint("<html>目录树 / README 过长时<br>会自动截断。</html>"));
        infoCard.add(infoTop, BorderLayout.NORTH);

        techArea.setEditable(false);
        techArea.setLineWrap(true);
        techArea.setWrapStyleWord(true);
        techArea.setFont(Theme.font(Font.PLAIN, 11));
        techArea.setBackground(Theme.LOG_BG);
        techArea.setForeground(Theme.MUTED);
        techArea.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        techArea.setText("生成后会显示识别到的技术标记。");
        JScrollPane techScroll = UiKit.scroll(techArea, Theme.LOG_BG);
        techScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        JSplitPane infoSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, techScroll, log);
        infoSplit.setBorder(null);
        infoSplit.setOpaque(false);
        infoSplit.setDividerSize(8);
        infoSplit.setResizeWeight(0.55);
        infoSplit.setContinuousLayout(true);
        javax.swing.SwingUtilities.invokeLater(() -> infoSplit.setDividerLocation(0.55));
        infoCard.add(infoSplit, BorderLayout.CENTER);

        JSplitPane split = UiKit.split(promptCard, infoCard, 0.68);
        return split;
    }

    private JComponent metric(String label, JLabel value) {
        JPanel panel = UiKit.transparent();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        value.setFont(Theme.font(Font.BOLD, 18));
        value.setForeground(Theme.TEXT);
        JLabel caption = UiKit.hint(label);
        caption.setForeground(Theme.FAINT);
        panel.add(value);
        panel.add(caption);
        return panel;
    }

    private static JLabel statValue() {
        JLabel label = new JLabel("—");
        return label;
    }

    private void addRow(CardPanel card, int row, String labelText, JTextField field, JComponent trailing) {
        GridBagConstraints label = new GridBagConstraints();
        label.gridx = 0;
        label.gridy = row;
        label.anchor = GridBagConstraints.WEST;
        label.insets = new Insets(0, 0, 8, 10);
        JLabel text = UiKit.label(labelText);
        text.setPreferredSize(new Dimension(72, 34));
        card.add(text, label);

        GridBagConstraints fieldConstraints = new GridBagConstraints();
        fieldConstraints.gridx = 1;
        fieldConstraints.gridy = row;
        fieldConstraints.weightx = 1;
        fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
        fieldConstraints.insets = new Insets(0, 0, 8, 8);
        card.add(field, fieldConstraints);

        GridBagConstraints trailingConstraints = new GridBagConstraints();
        trailingConstraints.gridx = 2;
        trailingConstraints.gridy = row;
        trailingConstraints.anchor = GridBagConstraints.WEST;
        trailingConstraints.insets = new Insets(0, 0, 8, 0);
        card.add(trailing, trailingConstraints);
    }

    private JButton browseButton(String text, Runnable action) {
        JButton button = UiKit.secondaryButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    private void wireActions() {
        generateButton.addActionListener(e -> generate());
        copyButton.addActionListener(e -> copyPrompt());
        saveButton.addActionListener(e -> savePrompt());
        readmeField.addActionListener(e -> generate());
    }

    private void chooseReadme() {
        Path selected = UiKit.chooseReadmeFile(this, readmeField.getText());
        if (selected != null) {
            readmeField.setText(selected.toString());
            if (projectField.getText().isBlank() && selected.getParent() != null) {
                projectField.setText(selected.getParent().toString());
            }
            status.accept("README：" + selected);
        }
    }

    private void chooseProject() {
        Path selected = UiKit.chooseDirectory(this, "选择 README 对应的项目目录", projectField.getText());
        if (selected != null) {
            projectField.setText(selected.toString());
            status.accept("项目目录：" + selected);
        }
    }

    private PromptOptions readOptions() {
        String readmeText = readmeField.getText().trim();
        String projectText = projectField.getText().trim();
        if (readmeText.isEmpty() || projectText.isEmpty()) {
            throw new IllegalArgumentException("请选择 README 和项目目录。");
        }
        Path readme;
        Path project;
        try {
            readme = Path.of(readmeText);
            project = Path.of(projectText);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("路径格式不正确。");
        }
        if (!readme.isAbsolute() || !project.isAbsolute()) {
            throw new IllegalArgumentException("README 和项目目录都需要使用绝对路径。");
        }
        String extra = extraArea.getForeground() == Theme.MUTED ? "" : extraArea.getText();
        return new PromptOptions(readme, project, (PromptStyle) styleCombo.getSelectedItem(), extra);
    }

    private void generate() {
        if (busy) {
            return;
        }
        PromptOptions options;
        try {
            options = readOptions();
        } catch (IllegalArgumentException ex) {
            UiKit.showWarning(this, "输入不完整", ex.getMessage());
            return;
        }
        setBusy(true);
        log.clear();
        log.info("正在读取 README 并扫描目录…");
        status.accept("正在生成 Prompt…");
        new SwingWorker<ProjectPrompt, Void>() {
            @Override
            protected ProjectPrompt doInBackground() throws Exception {
                return builder.build(options);
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    ProjectPrompt prompt = get();
                    applyPrompt(prompt);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    log.error(cause.getMessage());
                    UiKit.showError(PromptPanel.this, "生成 Prompt 失败", cause.getMessage());
                    status.accept("生成 Prompt 失败");
                }
            }
        }.execute();
    }

    private void applyPrompt(ProjectPrompt prompt) {
        promptArea.setText(prompt.text());
        promptArea.setCaretPosition(0);
        readmeStat.setText(String.valueOf(prompt.readmeChars()));
        treeStat.setText(String.valueOf(prompt.treeLines()));
        techStat.setText(String.valueOf(prompt.technologyMarkers().size()));
        techArea.setText(prompt.technologyMarkers().isEmpty()
                ? "未从根目录识别到明显技术标记。"
                : "检测到的技术标记：\n" + String.join("\n", prompt.technologyMarkers().stream()
                        .map(value -> "• " + value).toList()));
        techArea.setCaretPosition(0);
        markerBadge.setText("已生成 · " + prompt.text().length() + " 字符");
        markerBadge.setBackground(Theme.SUCCESS_SOFT);
        markerBadge.setForeground(Theme.SUCCESS);
        copyButton.setEnabled(true);
        saveButton.setEnabled(true);
        log.success("Prompt 已生成，共 " + prompt.text().length() + " 字符。");
        if (prompt.readmeTruncated()) {
            log.warning("README 过长，已截断到 12,000 字符。");
        }
        if (prompt.treeTruncated()) {
            log.warning("目录树过长，已截断到 16,000 字符。");
        }
        status.accept("Prompt 已生成，可直接复制");
    }

    private void copyPrompt() {
        String text = promptArea.getText();
        if (text == null || text.isBlank()) {
            UiKit.showWarning(this, "还没有内容", "请先生成 Prompt。");
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(text), null);
        log.success("已复制 Prompt 到剪贴板。");
        status.accept("Prompt 已复制到剪贴板");
        UiKit.showInfo(this, "已复制", "Prompt 已复制到剪贴板，可以粘贴给大模型。");
    }

    private void savePrompt() {
        String text = promptArea.getText();
        if (text == null || text.isBlank()) {
            UiKit.showWarning(this, "还没有内容", "请先生成 Prompt。");
            return;
        }
        Path selected = UiKit.chooseSaveFile(this, "保存 Prompt",
                Path.of(System.getProperty("user.home"), "angle-prompt.md"), "angle-prompt.md");
        if (selected == null) {
            return;
        }
        try {
            if (Files.exists(selected)) {
                if (!UiKit.confirm(this, "文件已存在", "是否覆盖？\n\n" + selected)) {
                    return;
                }
                PathUtil.writeUtf8(selected, text, true);
            } else {
                PathUtil.writeUtf8(selected, text, false);
            }
            log.success("Prompt 已保存：" + selected);
            status.accept("Prompt 已保存");
        } catch (Exception ex) {
            UiKit.showError(this, "保存失败", ex.getMessage());
        }
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        generateButton.setEnabled(!busy);
        generateButton.setText(busy ? "生成中…" : "生成 Prompt");
        copyButton.setEnabled(!busy && promptArea.getText() != null
                && !promptArea.getText().isBlank() && !promptArea.getText().startsWith("选择 README"));
        saveButton.setEnabled(copyButton.isEnabled());
    }
}
