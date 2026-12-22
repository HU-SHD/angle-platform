package com.angleplatform.ui;

import com.angleplatform.core.BackupMode;
import com.angleplatform.core.BackupOptions;
import com.angleplatform.core.BackupPlan;
import com.angleplatform.core.BackupProgress;
import com.angleplatform.core.BackupResult;
import com.angleplatform.core.BackupService;
import com.angleplatform.util.FormatUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * 简易项目备份：ZIP 压缩包或副本复制。
 */
public final class BackupPanel extends JPanel {

    private static final String DEFAULT_EXCLUDES =
            ".git, .idea, .vscode, target, build, dist, out, node_modules, __pycache__, *.log, *.tmp";

    private final Consumer<String> status;
    private final JTextField sourceField = UiKit.field("选择要备份的项目绝对目录");
    private final JTextField targetField = UiKit.field("备份文件保存到哪个目录");
    private final JTextField suffixField = UiKit.field("例如：-backup 或 -v${date}");
    private final JTextField excludeField = UiKit.field("逗号分隔，支持 * 和 ?");
    private final JComboBox<String> modeCombo = UiKit.combo("ZIP 压缩包", "副本复制");
    private final JCheckBox timestampBox = UiKit.check("自动追加时间戳", true);
    private final JCheckBox hiddenBox = UiKit.check("包含隐藏文件", true);
    private final JButton previewButton = UiKit.secondaryButton("预览备份");
    private final JButton backupButton = UiKit.primaryButton("开始备份");
    private final JButton openButton = UiKit.ghostButton("打开备份位置");
    private final JLabel outputValue = new JLabel("—");
    private final JLabel filesValue = metric();
    private final JLabel dirsValue = metric();
    private final JLabel sizeValue = metric();
    private final JProgressBar progress = new JProgressBar(0, 100);
    private final LogView log = new LogView("备份日志");
    private final BackupService service = new BackupService();

    private BackupPlan currentPlan;
    private Path lastOutput;
    private boolean busy;

    public BackupPanel(Consumer<String> status) {
        this.status = status;
        suffixField.setText("-backup");
        excludeField.setText(DEFAULT_EXCLUDES);
        setLayout(new BorderLayout(0, 16));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        wireActions();
        openButton.setEnabled(false);
        status.accept("项目备份：ZIP 或副本复制");
    }

    private JComponent buildHeader() {
        JPanel header = UiKit.transparent();
        header.setLayout(new BorderLayout());
        JPanel left = UiKit.transparent();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiKit.pageTitle("项目备份"));
        left.add(Box.createVerticalStrut(4));
        left.add(UiKit.pageDescription("一键生成项目快照：ZIP 压缩包或完整副本，支持自定义后缀和排除规则。"));
        header.add(left, BorderLayout.WEST);

        JPanel right = UiKit.transparent();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.add(UiKit.badge("snapshot", Theme.PRIMARY_SOFT, Theme.PRIMARY));
        right.add(Box.createHorizontalStrut(8));
        right.add(UiKit.badge("不修改源项目", Theme.SUCCESS_SOFT, Theme.SUCCESS));
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildBody() {
        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setOpaque(false);
        body.add(buildFormCard(), BorderLayout.NORTH);
        body.add(buildSummaryCard(), BorderLayout.CENTER);
        return body;
    }

    private JComponent buildFormCard() {
        CardPanel card = new CardPanel();
        card.setLayout(new GridBagLayout());

        addRow(card, 0, "源项目", sourceField, browseButton("浏览…", this::chooseSource));
        addRow(card, 1, "备份到", targetField, browseButton("浏览…", this::chooseTarget));
        addRow(card, 2, "备份后缀", suffixField, buildSuffixExtra());
        addRow(card, 3, "备份方式", buildModeRow(), null);

        GridBagConstraints excludeLabel = new GridBagConstraints();
        excludeLabel.gridx = 0;
        excludeLabel.gridy = 4;
        excludeLabel.anchor = GridBagConstraints.WEST;
        excludeLabel.insets = new Insets(0, 0, 8, 10);
        JLabel label = UiKit.label("排除规则");
        label.setPreferredSize(new Dimension(72, 34));
        card.add(label, excludeLabel);

        GridBagConstraints exclude = new GridBagConstraints();
        exclude.gridx = 1;
        exclude.gridy = 4;
        exclude.gridwidth = 2;
        exclude.weightx = 1;
        exclude.fill = GridBagConstraints.HORIZONTAL;
        exclude.insets = new Insets(0, 0, 8, 0);
        card.add(excludeField, exclude);

        GridBagConstraints actions = new GridBagConstraints();
        actions.gridx = 0;
        actions.gridy = 5;
        actions.gridwidth = 3;
        actions.weightx = 1;
        actions.fill = GridBagConstraints.HORIZONTAL;
        actions.insets = new Insets(2, 0, 0, 0);
        card.add(buildActionRow(), actions);
        return card;
    }

    private JComponent buildSuffixExtra() {
        JPanel panel = UiKit.transparent();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.add(timestampBox);
        panel.add(Box.createHorizontalStrut(12));
        panel.add(UiKit.hint("支持 ${date} / ${time} / ${datetime}"));
        panel.add(Box.createHorizontalGlue());
        return panel;
    }

    private JComponent buildModeRow() {
        JPanel panel = UiKit.transparent();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        modeCombo.setPreferredSize(new Dimension(150, 36));
        panel.add(modeCombo);
        panel.add(Box.createHorizontalStrut(14));
        panel.add(hiddenBox);
        panel.add(Box.createHorizontalGlue());
        return panel;
    }

    private JComponent buildActionRow() {
        JPanel row = UiKit.transparent();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        JLabel hint = UiKit.hint("备份前会先扫描并显示文件数、体积和输出路径。");
        row.add(hint);
        row.add(Box.createHorizontalGlue());
        progress.setPreferredSize(new Dimension(130, 6));
        progress.setMaximumSize(new Dimension(150, 6));
        progress.setVisible(false);
        progress.setBorderPainted(false);
        row.add(progress);
        row.add(Box.createHorizontalStrut(12));
        row.add(openButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(previewButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(backupButton);
        return row;
    }

    private void addRow(CardPanel card, int row, String labelText, JComponent field, JComponent trailing) {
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
        fieldConstraints.weightx = trailing == null ? 2 : 1;
        fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
        fieldConstraints.insets = new Insets(0, 0, 8, trailing == null ? 0 : 8);
        card.add(field, fieldConstraints);

        if (trailing != null) {
            GridBagConstraints trailingConstraints = new GridBagConstraints();
            trailingConstraints.gridx = 2;
            trailingConstraints.gridy = row;
            trailingConstraints.anchor = GridBagConstraints.WEST;
            trailingConstraints.insets = new Insets(0, 0, 8, 0);
            card.add(trailing, trailingConstraints);
        }
    }

    private JButton browseButton(String text, Runnable action) {
        JButton button = UiKit.secondaryButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    private JComponent buildSummaryCard() {
        CardPanel card = new CardPanel(16);
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel summary = new JPanel();
        summary.setOpaque(false);
        summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));
        JPanel row = UiKit.transparent();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.add(UiKit.sectionTitle("备份计划"));
        row.add(Box.createHorizontalStrut(8));
        row.add(UiKit.badge("预览后生成", new Color(0xF3F4F6), Theme.MUTED));
        row.add(Box.createHorizontalGlue());
        summary.add(row);
        summary.add(Box.createVerticalStrut(5));
        JLabel outputLabel = UiKit.hint("输出位置");
        outputLabel.setFont(Theme.font(Font.PLAIN, 10));
        outputLabel.setForeground(Theme.FAINT);
        summary.add(outputLabel);
        outputValue.setFont(Theme.font(Font.PLAIN, 11));
        outputValue.setForeground(Theme.MUTED);
        outputValue.setText("—");
        summary.add(outputValue);
        summary.add(Box.createVerticalStrut(8));

        JPanel metrics = UiKit.transparent();
        metrics.setLayout(new BoxLayout(metrics, BoxLayout.X_AXIS));
        metrics.add(metricBlock("文件", filesValue));
        metrics.add(Box.createHorizontalStrut(26));
        metrics.add(metricBlock("目录", dirsValue));
        metrics.add(Box.createHorizontalStrut(26));
        metrics.add(metricBlock("原始大小", sizeValue));
        metrics.add(Box.createHorizontalGlue());
        summary.add(metrics);

        card.add(summary, BorderLayout.NORTH);
        card.add(log, BorderLayout.CENTER);
        return card;
    }

    private JComponent metricBlock(String label, JLabel value) {
        JPanel panel = UiKit.transparent();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        value.setFont(Theme.font(Font.BOLD, 19));
        value.setForeground(Theme.TEXT);
        JLabel caption = UiKit.hint(label);
        caption.setForeground(Theme.FAINT);
        panel.add(value);
        panel.add(caption);
        return panel;
    }

    private static JLabel metric() {
        return new JLabel("—");
    }

    private void wireActions() {
        previewButton.addActionListener(e -> previewPlan());
        backupButton.addActionListener(e -> prepareBackup());
        openButton.addActionListener(e -> {
            Path path = lastOutput != null ? lastOutput : currentPlan != null ? currentPlan.output() : null;
            if (path != null && Files.isRegularFile(path)) {
                path = path.getParent();
            }
            UiKit.openDirectory(this, path);
        });
    }

    private void chooseSource() {
        Path selected = UiKit.chooseDirectory(this, "选择要备份的项目目录", sourceField.getText());
        if (selected != null) {
            sourceField.setText(selected.toString());
            if (targetField.getText().isBlank() && selected.getParent() != null) {
                targetField.setText(selected.getParent().resolve("backups").toString());
            }
            status.accept("源项目：" + selected);
        }
    }

    private void chooseTarget() {
        Path selected = UiKit.chooseDirectory(this, "选择备份目标目录", targetField.getText());
        if (selected != null) {
            targetField.setText(selected.toString());
            status.accept("备份目标：" + selected);
        }
    }

    private BackupOptions readOptions() {
        String sourceText = sourceField.getText().trim();
        String targetText = targetField.getText().trim();
        if (sourceText.isEmpty() || targetText.isEmpty()) {
            throw new IllegalArgumentException("请选择源项目和备份目标目录。");
        }
        Path source;
        Path target;
        try {
            source = Path.of(sourceText);
            target = Path.of(targetText);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("路径格式不正确。");
        }
        if (!source.isAbsolute() || !target.isAbsolute()) {
            throw new IllegalArgumentException("源项目和备份目标都需要使用绝对路径。");
        }
        String rawExcludes = excludeField.getText().trim();
        List<String> excludes = rawExcludes.isEmpty()
                ? List.of()
                : java.util.Arrays.stream(rawExcludes.split("[,，;；\\n]"))
                        .map(String::trim).filter(value -> !value.isEmpty()).toList();
        BackupMode mode = modeCombo.getSelectedIndex() == 1 ? BackupMode.COPY : BackupMode.ZIP;
        return new BackupOptions(source, target, suffixField.getText(),
                timestampBox.isSelected(), mode, excludes, hiddenBox.isSelected());
    }

    private void previewPlan() {
        if (busy) {
            return;
        }
        BackupOptions options;
        try {
            options = readOptions();
        } catch (IllegalArgumentException ex) {
            UiKit.showWarning(this, "输入不完整", ex.getMessage());
            return;
        }
        setBusy(true, "扫描中…");
        log.clear();
        log.info("正在扫描源项目并生成备份计划…");
        status.accept("正在扫描备份范围…");
        new SwingWorker<BackupPlan, Void>() {
            @Override
            protected BackupPlan doInBackground() throws Exception {
                return service.plan(options);
            }

            @Override
            protected void done() {
                setBusy(false, null);
                try {
                    applyPlan(get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    handlePlanError(ex);
                }
            }
        }.execute();
    }

    private void prepareBackup() {
        if (busy) {
            return;
        }
        BackupOptions options;
        try {
            options = readOptions();
        } catch (IllegalArgumentException ex) {
            UiKit.showWarning(this, "输入不完整", ex.getMessage());
            return;
        }
        setBusy(true, "准备备份…");
        log.clear();
        log.info("正在检查备份范围…");
        new SwingWorker<BackupPlan, Void>() {
            @Override
            protected BackupPlan doInBackground() throws Exception {
                return service.plan(options);
            }

            @Override
            protected void done() {
                setBusy(false, null);
                try {
                    BackupPlan plan = get();
                    applyPlan(plan);
                    boolean confirmed = UiKit.confirm(BackupPanel.this, "确认开始备份",
                            "即将执行项目备份：\n\n"
                                    + "源项目：" + plan.source() + "\n"
                                    + "备份方式：" + plan.mode().label() + "\n"
                                    + "输出位置：" + plan.output() + "\n\n"
                                    + "文件 " + plan.files() + " 个，目录 " + plan.directories()
                                    + " 个，原始大小 " + FormatUtil.fileSize(plan.bytes()) + "。\n"
                                    + "源项目不会被修改。是否继续？");
                    if (confirmed) {
                        runBackup(plan);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    handlePlanError(ex);
                }
            }
        }.execute();
    }

    private void runBackup(BackupPlan plan) {
        setBusy(true, "备份中…");
        progress.setValue(0);
        progress.setMaximum(Math.max(1, plan.files()));
        log.clear();
        log.info("开始备份：" + plan.source().getFileName() + " → " + plan.output());
        status.accept("正在备份项目…");
        new SwingWorker<BackupResult, BackupProgress>() {
            private final long started = System.nanoTime();

            @Override
            protected BackupResult doInBackground() throws Exception {
                return service.backup(plan, this::publish);
            }

            @Override
            protected void process(List<BackupProgress> chunks) {
                if (chunks.isEmpty()) {
                    return;
                }
                BackupProgress latest = chunks.get(chunks.size() - 1);
                progress.setValue(latest.doneFiles());
                if (latest.doneFiles() == 1 || latest.doneFiles() % 50 == 0) {
                    log.info("处理中 " + latest.doneFiles() + "/" + latest.totalFiles()
                            + "：" + latest.currentFile().getFileName());
                }
            }

            @Override
            protected void done() {
                setBusy(false, null);
                try {
                    BackupResult result = get();
                    lastOutput = result.output();
                    openButton.setEnabled(true);
                    log.success("备份完成：" + result.output());
                    log.info("文件 " + result.files() + " 个，目录 " + result.directories()
                            + " 个，原始大小 " + FormatUtil.fileSize(result.bytes())
                            + "，耗时 " + FormatUtil.duration(result.durationMillis()));
                    for (String warning : result.warnings()) {
                        log.warning(warning);
                    }
                    status.accept("备份完成：" + result.output());
                    UiKit.showInfo(BackupPanel.this, "备份完成",
                            "项目备份已生成：\n\n" + result.output()
                                    + "\n\n文件 " + result.files() + " 个，目录 "
                                    + result.directories() + " 个。");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    log.error(cause.getMessage());
                    UiKit.showError(BackupPanel.this, "备份失败", cause.getMessage());
                    status.accept("备份失败");
                }
            }
        }.execute();
    }

    private void applyPlan(BackupPlan plan) {
        currentPlan = plan;
        lastOutput = null;
        outputValue.setText(FormatUtil.oneLine(plan.output().toString(), 96));
        outputValue.setToolTipText(plan.output().toString());
        filesValue.setText(String.valueOf(plan.files()));
        dirsValue.setText(String.valueOf(plan.directories()));
        sizeValue.setText(FormatUtil.fileSize(plan.bytes()));
        openButton.setEnabled(false);
        backupButton.setEnabled(true);
        log.success("计划就绪：" + plan.mode().label() + "，输出名称 " + plan.output().getFileName());
        log.info("排除规则：" + (plan.excludes().isEmpty() ? "无" : String.join(", ", plan.excludes())));
        for (String warning : plan.warnings()) {
            log.warning(warning);
        }
        status.accept("备份计划就绪：" + plan.output().getFileName());
    }

    private void handlePlanError(ExecutionException ex) {
        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
        currentPlan = null;
        backupButton.setEnabled(true);
        log.error(cause.getMessage());
        UiKit.showError(this, "无法生成备份计划", cause.getMessage());
        status.accept("备份计划失败");
    }

    private void setBusy(boolean busy, String text) {
        this.busy = busy;
        previewButton.setEnabled(!busy);
        backupButton.setEnabled(!busy);
        progress.setVisible(busy);
        previewButton.setText(busy && text != null ? text : "预览备份");
        if (busy && text != null && text.startsWith("备份")) {
            backupButton.setText("备份中…");
        } else {
            backupButton.setText("开始备份");
        }
    }
}
