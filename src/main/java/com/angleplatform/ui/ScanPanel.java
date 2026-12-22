package com.angleplatform.ui;

import com.angleplatform.core.DirectoryScanner;
import com.angleplatform.core.DirectoryTreeWriter;
import com.angleplatform.core.ScanOptions;
import com.angleplatform.core.ScanResult;
import com.angleplatform.util.FormatUtil;
import com.angleplatform.util.PathUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public final class ScanPanel extends JPanel {

    private final Consumer<String> status;
    private final JTextField sourceField = UiKit.field("例如：D:\\work\\my-project");
    private final JTextField outputField = UiKit.field("留空则自动生成到源目录旁边");
    private final JTextField excludeField = UiKit.field("例如：.git, node_modules, *.log");
    private final JCheckBox hiddenBox = UiKit.check("包含隐藏项", true);
    private final JCheckBox sizeBox = UiKit.check("显示文件大小", true);
    private final JCheckBox ignoreBox = UiKit.check("忽略构建缓存", false);
    private final JSpinner depthSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 500, 1));
    private final JButton scanButton = UiKit.secondaryButton("扫描预览");
    private final JButton exportButton = UiKit.primaryButton("导出 TXT");
    private final JButton openButton = UiKit.ghostButton("打开输出目录");
    private final TreePreview preview = new TreePreview();
    private final LogView log = new LogView("扫描日志");
    private final JLabel dirValue = metricValue();
    private final JLabel fileValue = metricValue();
    private final JLabel sizeValue = metricValue();
    private final JLabel timeValue = metricValue();

    private ScanResult lastResult;
    private ScanOptions lastOptions;
    private Path lastOutput;

    public ScanPanel(Consumer<String> status) {
        this.status = status;
        setLayout(new BorderLayout(0, 16));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        wireActions();
        exportButton.setEnabled(false);
        openButton.setEnabled(false);
        status.accept("目录扫描：选择绝对路径后开始");
    }

    private JComponent buildHeader() {
        JPanel header = UiKit.transparent();
        header.setLayout(new BorderLayout());
        JPanel left = UiKit.transparent();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiKit.pageTitle("目录扫描"));
        left.add(Box.createVerticalStrut(4));
        left.add(UiKit.pageDescription("迭代读取任意绝对目录，生成可直接分享或提交的完整目录树 TXT。"));
        header.add(left, BorderLayout.WEST);

        JPanel right = UiKit.transparent();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.add(UiKit.badge("iterative scan", Theme.PRIMARY_SOFT, Theme.PRIMARY));
        right.add(Box.createHorizontalStrut(8));
        right.add(UiKit.badge("不修改源目录", Theme.SUCCESS_SOFT, Theme.SUCCESS));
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

        GridBagConstraints label = gbc(0, 0, 1, 0);
        label.anchor = GridBagConstraints.WEST;
        label.insets = new Insets(0, 0, 8, 10);
        card.add(fixedLabel("绝对目录"), label);

        GridBagConstraints field = gbc(1, 0, 1, 0);
        field.fill = GridBagConstraints.HORIZONTAL;
        field.weightx = 1;
        field.insets = new Insets(0, 0, 8, 8);
        card.add(sourceField, field);

        GridBagConstraints browse = gbc(2, 0, 1, 0);
        browse.insets = new Insets(0, 0, 8, 0);
        JButton sourceBrowse = UiKit.secondaryButton("浏览…");
        sourceBrowse.addActionListener(e -> chooseSource());
        card.add(sourceBrowse, browse);

        GridBagConstraints label2 = gbc(0, 1, 1, 0);
        label2.anchor = GridBagConstraints.WEST;
        label2.insets = new Insets(0, 0, 10, 10);
        card.add(fixedLabel("输出 TXT"), label2);

        GridBagConstraints field2 = gbc(1, 1, 1, 0);
        field2.fill = GridBagConstraints.HORIZONTAL;
        field2.weightx = 1;
        field2.insets = new Insets(0, 0, 10, 8);
        card.add(outputField, field2);

        GridBagConstraints browse2 = gbc(2, 1, 1, 0);
        browse2.insets = new Insets(0, 0, 10, 0);
        JButton outputBrowse = UiKit.secondaryButton("另存为…");
        outputBrowse.addActionListener(e -> chooseOutput());
        card.add(outputBrowse, browse2);

        GridBagConstraints options = gbc(0, 2, 3, 0);
        options.fill = GridBagConstraints.HORIZONTAL;
        options.weightx = 1;
        options.insets = new Insets(0, 0, 10, 0);
        card.add(buildOptionsRow(), options);

        GridBagConstraints actions = gbc(0, 3, 3, 0);
        actions.fill = GridBagConstraints.HORIZONTAL;
        actions.weightx = 1;
        card.add(buildActionRow(), actions);
        return card;
    }

    private JComponent buildOptionsRow() {
        JPanel row = UiKit.transparent();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.add(hiddenBox);
        row.add(Box.createHorizontalStrut(12));
        row.add(sizeBox);
        row.add(Box.createHorizontalStrut(12));
        row.add(ignoreBox);
        row.add(Box.createHorizontalStrut(16));
        row.add(UiKit.label("排除"));
        row.add(Box.createHorizontalStrut(7));
        excludeField.setPreferredSize(new Dimension(210, 34));
        excludeField.setMaximumSize(new Dimension(300, 34));
        row.add(excludeField);
        row.add(Box.createHorizontalStrut(14));
        row.add(UiKit.label("深度"));
        row.add(Box.createHorizontalStrut(6));
        depthSpinner.setPreferredSize(new Dimension(62, 34));
        depthSpinner.setMaximumSize(new Dimension(70, 34));
        depthSpinner.setToolTipText("0 表示不限制深度；1 表示只展开根目录的直接子项");
        depthSpinner.setFont(Theme.font(Font.PLAIN, 12));
        if (depthSpinner.getEditor() instanceof JSpinner.DefaultEditor editor) {
            editor.getTextField().setHorizontalAlignment(JTextField.CENTER);
        }
        row.add(depthSpinner);
        row.add(Box.createHorizontalStrut(7));
        row.add(UiKit.hint("0 = 不限"));
        row.add(Box.createHorizontalGlue());
        return row;
    }

    private JComponent buildActionRow() {
        JPanel row = UiKit.transparent();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        JLabel safe = UiKit.hint("扫描为只读操作；符号链接与目录联接不会跟随，避免循环。");
        row.add(safe);
        row.add(Box.createHorizontalGlue());
        row.add(openButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(scanButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(exportButton);
        return row;
    }

    private JComponent buildPreviewSplit() {
        CardPanel treeCard = new CardPanel(16);
        treeCard.setLayout(new BorderLayout());
        treeCard.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        treeCard.add(preview, BorderLayout.CENTER);

        CardPanel sideCard = new CardPanel(16);
        sideCard.setLayout(new BorderLayout(0, 14));
        sideCard.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        sideCard.add(buildMetrics(), BorderLayout.NORTH);
        sideCard.add(log, BorderLayout.CENTER);

        JSplitPane split = UiKit.split(treeCard, sideCard, 0.67);
        return split;
    }

    private JComponent buildMetrics() {
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        addMetric(grid, "目录", dirValue, 0, 0);
        addMetric(grid, "文件", fileValue, 1, 0);
        addMetric(grid, "总体积", sizeValue, 0, 1);
        addMetric(grid, "耗时", timeValue, 1, 1);
        return grid;
    }

    private void addMetric(JPanel grid, String label, JLabel value, int x, int y) {
        JPanel cell = new JPanel();
        cell.setOpaque(false);
        cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
        cell.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 8));
        value.setAlignmentX(LEFT_ALIGNMENT);
        JLabel caption = new JLabel(label);
        caption.setFont(Theme.font(Font.PLAIN, 10));
        caption.setForeground(Theme.FAINT);
        caption.setAlignmentX(LEFT_ALIGNMENT);
        cell.add(value);
        cell.add(Box.createVerticalStrut(1));
        cell.add(caption);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = x;
        gbc.gridy = y;
        gbc.weightx = 1;
        gbc.anchor = GridBagConstraints.WEST;
        grid.add(cell, gbc);
    }

    private static JLabel metricValue() {
        JLabel label = new JLabel("—");
        label.setFont(Theme.font(Font.BOLD, 19));
        label.setForeground(Theme.TEXT);
        return label;
    }

    private static JLabel fixedLabel(String text) {
        JLabel label = UiKit.label(text);
        label.setPreferredSize(new Dimension(72, 34));
        label.setMinimumSize(new Dimension(72, 34));
        return label;
    }

    private static GridBagConstraints gbc(int x, int y, int width, double weighty) {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = x;
        gbc.gridy = y;
        gbc.gridwidth = width;
        gbc.weighty = weighty;
        gbc.anchor = GridBagConstraints.WEST;
        return gbc;
    }

    private void wireActions() {
        scanButton.addActionListener(e -> startScan());
        exportButton.addActionListener(e -> exportText());
        sourceField.addActionListener(e -> startScan());
        openButton.addActionListener(e -> {
            Path target = lastOutput != null ? lastOutput.getParent()
                    : lastResult != null ? lastResult.source() : null;
            UiKit.openDirectory(this, target);
        });
    }

    private void chooseSource() {
        Path selected = UiKit.chooseDirectory(this, "选择要扫描的绝对目录", sourceField.getText());
        if (selected != null) {
            boolean outputWasAuto = outputField.getText().isBlank()
                    || (lastResult != null && outputField.getText().equals(defaultOutput(lastResult.source()).toString()));
            sourceField.setText(selected.toString());
            if (outputWasAuto) {
                outputField.setText(defaultOutput(selected).toString());
            }
            status.accept("已选择目录：" + selected);
        }
    }

    private void chooseOutput() {
        Path suggested = outputField.getText().isBlank()
                ? defaultOutput(currentSourceOrNull())
                : safePath(outputField.getText());
        Path selected = UiKit.chooseSaveFile(this, "保存目录结构 TXT", suggested,
                "project-structure.txt");
        if (selected != null) {
            outputField.setText(selected.toString());
        }
    }

    private Path currentSourceOrNull() {
        String text = sourceField.getText().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Path.of(text);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private ScanOptions readOptions() {
        String patterns = excludeField.getText().trim();
        List<String> excludes = patterns.isEmpty()
                ? List.of()
                : List.of(patterns.split("[,，;；\\n]")).stream()
                        .map(String::trim).filter(s -> !s.isEmpty()).toList();
        return new ScanOptions(hiddenBox.isSelected(), sizeBox.isSelected(),
                ignoreBox.isSelected(), excludes, (Integer) depthSpinner.getValue());
    }

    private void startScan() {
        String raw = sourceField.getText().trim();
        if (raw.isEmpty()) {
            UiKit.showWarning(this, "请选择目录", "请输入或选择一个绝对目录路径。");
            return;
        }
        Path source;
        try {
            source = Path.of(raw);
        } catch (RuntimeException ex) {
            UiKit.showError(this, "路径无效", "无法识别该路径：\n" + raw);
            return;
        }
        if (!source.isAbsolute()) {
            UiKit.showWarning(this, "需要绝对路径", "请输入绝对路径，例如 D:\\work\\my-project。");
            return;
        }
        if (!Files.isDirectory(source)) {
            UiKit.showError(this, "目录不存在", "目录不存在或不是文件夹：\n" + source);
            return;
        }
        ScanOptions options = readOptions();
        scanButton.setEnabled(false);
        scanButton.setText("扫描中…");
        exportButton.setEnabled(false);
        log.clear();
        log.info("开始扫描：" + source);
        log.info("选项：隐藏项=" + (options.includeHidden() ? "包含" : "排除")
                + "，最大深度=" + (options.maxDepth() == 0 ? "不限" : options.maxDepth())
                + "，排除规则=" + (options.effectivePatterns().isEmpty() ? "无"
                : String.join(", ", options.effectivePatterns())));
        status.accept("正在扫描：" + source);
        preview.setPlaceholder("正在读取目录…");

        new SwingWorker<ScanResult, Void>() {
            @Override
            protected ScanResult doInBackground() throws Exception {
                return new DirectoryScanner(options).scan(source);
            }

            @Override
            protected void done() {
                scanButton.setEnabled(true);
                scanButton.setText("重新扫描");
                try {
                    ScanResult result = get();
                    lastResult = result;
                    lastOptions = options;
                    applyResult(result, options);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    log.error("扫描被中断");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    preview.setPlaceholder("扫描失败");
                    log.error(cause.getMessage());
                    UiKit.showError(ScanPanel.this, "扫描失败", cause.getMessage());
                    status.accept("扫描失败");
                }
            }
        }.execute();
    }

    private void applyResult(ScanResult result, ScanOptions options) {
        preview.setTree(result.root(), result.directories() + " 目录 · " + result.files() + " 文件", false);
        dirValue.setText(String.valueOf(result.directories()));
        fileValue.setText(String.valueOf(result.files()));
        sizeValue.setText(FormatUtil.fileSize(result.totalBytes()));
        timeValue.setText(FormatUtil.duration(result.durationMillis()));
        String summary = "扫描完成：" + result.directories() + " 个目录，" + result.files()
                + " 个文件，" + FormatUtil.fileSize(result.totalBytes())
                + "，耗时 " + FormatUtil.duration(result.durationMillis())
                + "；忽略 " + result.ignored() + " 项。";
        log.success(summary);
        for (String warning : result.warnings()) {
            log.warning(warning);
        }
        if (outputField.getText().isBlank()) {
            outputField.setText(defaultOutput(result.source()).toString());
        }
        exportButton.setEnabled(true);
        openButton.setEnabled(true);
        status.accept(summary);
    }

    private void exportText() {
        if (lastResult == null || lastOptions == null) {
            UiKit.showWarning(this, "尚未扫描", "请先扫描目录，再导出 TXT。");
            return;
        }
        Path output = resolveOutputPath();
        if (output == null) {
            return;
        }
        if (Files.exists(output) && !UiKit.confirm(this, "文件已存在",
                "目标文件已存在，是否覆盖？\n\n" + output)) {
            return;
        }
        exportButton.setEnabled(false);
        exportButton.setText("正在写入…");
        status.accept("正在写入 TXT：" + output);
        new SwingWorker<Path, Void>() {
            @Override
            protected Path doInBackground() throws Exception {
                String text = DirectoryTreeWriter.render(lastResult, lastOptions);
                PathUtil.writeUtf8(output, text, true);
                return output;
            }

            @Override
            protected void done() {
                exportButton.setEnabled(true);
                exportButton.setText("导出 TXT");
                try {
                    Path written = get();
                    lastOutput = written;
                    log.success("目录结构已写入：" + written);
                    outputField.setText(written.toString());
                    openButton.setEnabled(true);
                    status.accept("已导出：" + written);
                    UiKit.showInfo(ScanPanel.this, "导出成功",
                            "目录结构 TXT 已生成：\n\n" + written
                                    + "\n\n共 " + lastResult.totalEntries() + " 个条目。");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    log.error("写入失败：" + cause.getMessage());
                    UiKit.showError(ScanPanel.this, "写入失败", cause.getMessage());
                }
            }
        }.execute();
    }

    private Path resolveOutputPath() {
        String raw = outputField.getText().trim();
        Path output;
        if (raw.isEmpty()) {
            output = defaultOutput(lastResult.source());
        } else {
            try {
                output = Path.of(raw).toAbsolutePath().normalize();
            } catch (RuntimeException ex) {
                UiKit.showError(this, "输出路径无效", raw);
                return null;
            }
        }
        if (output.getFileName() == null) {
            UiKit.showError(this, "输出路径无效", "请指定一个 TXT 文件名。");
            return null;
        }
        if (!output.getFileName().toString().toLowerCase().endsWith(".txt")) {
            output = output.resolveSibling(output.getFileName() + ".txt");
        }
        return output;
    }

    private static Path defaultOutput(Path source) {
        if (source == null) {
            return Path.of(System.getProperty("user.home"), "project-structure.txt");
        }
        Path absolute = source.toAbsolutePath().normalize();
        Path fileName = absolute.getFileName();
        String base = fileName == null ? "root" : fileName.toString();
        Path parent = absolute.getParent();
        return parent == null
                ? Path.of(System.getProperty("user.home"), base + "-structure.txt")
                : parent.resolve(base + "-structure.txt");
    }

    private static Path safePath(String text) {
        try {
            return Path.of(text).toAbsolutePath().normalize();
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
