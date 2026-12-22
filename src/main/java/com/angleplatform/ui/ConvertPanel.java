package com.angleplatform.ui;

import com.angleplatform.core.ConversionResult;
import com.angleplatform.core.DocFormat;
import com.angleplatform.core.FormatConverter;
import com.angleplatform.util.FormatUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public final class ConvertPanel extends JPanel {

    private final Consumer<String> status;
    private final DefaultListModel<Path> fileModel = new DefaultListModel<>();
    private final JList<Path> fileList = new JList<>(fileModel);
    private final JLabel countBadge = UiKit.badge("0 个文件", new Color(0xF3F4F6), Theme.MUTED);
    private final JComboBox<String> targetCombo = UiKit.combo(
            "TXT 纯文本 (.txt)", "Markdown (.md)", "YAML (.yaml)", "YAML (.yml)", "XML (.xml)");
    private final JTextField outputField = UiKit.field("留空则输出到第一个源文件所在目录");
    private final JCheckBox overwriteBox = UiKit.check("覆盖同名输出", false);
    private final JButton convertButton = UiKit.primaryButton("开始转换");
    private final JButton openButton = UiKit.ghostButton("打开输出目录");
    private final JTextArea previewArea = new JTextArea();
    private final LogView log = new LogView("转换日志");
    private final JProgressBar progress = new JProgressBar(0, 100);
    private final FormatConverter converter = new FormatConverter();

    private Path lastOutputDir;
    private boolean busy;

    public ConvertPanel(Consumer<String> status) {
        this.status = status;
        setLayout(new BorderLayout(0, 16));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        wireActions();
        openButton.setEnabled(false);
        targetCombo.setSelectedIndex(1);
        status.accept("格式转换：添加文件并选择目标格式");
    }

    private JComponent buildHeader() {
        JPanel header = UiKit.transparent();
        header.setLayout(new BorderLayout());
        JPanel left = UiKit.transparent();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiKit.pageTitle("格式转换"));
        left.add(Box.createVerticalStrut(4));
        left.add(UiKit.pageDescription("TXT / Markdown / YAML / YML / XML 之间的粗略转换；统一输出 UTF-8。"));
        header.add(left, BorderLayout.WEST);

        JPanel right = UiKit.transparent();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.add(UiKit.badge("5 formats", Theme.PRIMARY_SOFT, Theme.PRIMARY));
        right.add(Box.createHorizontalStrut(8));
        right.add(UiKit.badge("UTF-8 输出", Theme.SUCCESS_SOFT, Theme.SUCCESS));
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildBody() {
        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setOpaque(false);
        body.add(buildSourceCard(), BorderLayout.NORTH);
        body.add(buildResultSplit(), BorderLayout.CENTER);
        return body;
    }

    private JComponent buildSourceCard() {
        CardPanel card = new CardPanel();
        card.setLayout(new BorderLayout(0, 10));

        JPanel header = UiKit.transparent();
        header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
        header.add(UiKit.sectionTitle("源文件"));
        header.add(Box.createHorizontalStrut(9));
        header.add(countBadge);
        header.add(Box.createHorizontalGlue());
        JButton add = UiKit.secondaryButton("添加文件");
        add.addActionListener(e -> addFiles());
        JButton remove = UiKit.ghostButton("移除所选");
        remove.addActionListener(e -> removeSelected());
        JButton clear = UiKit.ghostButton("清空");
        clear.addActionListener(e -> {
            fileModel.clear();
            updateCount();
        });
        header.add(add);
        header.add(Box.createHorizontalStrut(4));
        header.add(remove);
        header.add(Box.createHorizontalStrut(4));
        header.add(clear);
        card.add(header, BorderLayout.NORTH);

        fileList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        fileList.setFixedCellHeight(48);
        fileList.setCellRenderer(new SourceRenderer());
        fileList.setBackground(Theme.SURFACE);
        fileList.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        fileList.setDropMode(DropMode.ON);
        fileList.setTransferHandler(new DropHandler());
        fileList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    addFiles();
                }
            }
        });
        JScrollPane listScroll = UiKit.scroll(fileList);
        listScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        listScroll.setPreferredSize(new Dimension(200, 112));
        card.add(listScroll, BorderLayout.CENTER);
        card.add(buildConfigPanel(), BorderLayout.SOUTH);
        return card;
    }

    private JComponent buildConfigPanel() {
        JPanel wrapper = UiKit.transparent();
        wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));

        JPanel config = UiKit.transparent();
        config.setLayout(new GridBagLayout());
        GridBagConstraints label = new GridBagConstraints();
        label.gridx = 0;
        label.gridy = 0;
        label.anchor = GridBagConstraints.WEST;
        label.insets = new Insets(0, 0, 8, 8);
        config.add(UiKit.label("目标格式"), label);

        GridBagConstraints combo = new GridBagConstraints();
        combo.gridx = 1;
        combo.gridy = 0;
        combo.insets = new Insets(0, 0, 8, 18);
        combo.anchor = GridBagConstraints.WEST;
        config.add(targetCombo, combo);

        GridBagConstraints label2 = new GridBagConstraints();
        label2.gridx = 2;
        label2.gridy = 0;
        label2.anchor = GridBagConstraints.WEST;
        label2.insets = new Insets(0, 0, 8, 8);
        config.add(UiKit.label("输出目录"), label2);

        GridBagConstraints field = new GridBagConstraints();
        field.gridx = 3;
        field.gridy = 0;
        field.weightx = 1;
        field.fill = GridBagConstraints.HORIZONTAL;
        field.insets = new Insets(0, 0, 8, 8);
        config.add(outputField, field);

        GridBagConstraints browse = new GridBagConstraints();
        browse.gridx = 4;
        browse.gridy = 0;
        browse.insets = new Insets(0, 0, 8, 12);
        JButton browseButton = UiKit.secondaryButton("浏览…");
        browseButton.addActionListener(e -> chooseOutputDir());
        config.add(browseButton, browse);

        GridBagConstraints overwrite = new GridBagConstraints();
        overwrite.gridx = 5;
        overwrite.gridy = 0;
        overwrite.insets = new Insets(0, 0, 8, 0);
        config.add(overwriteBox, overwrite);

        JPanel actions = UiKit.transparent();
        actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
        JLabel hint = UiKit.hint("默认不覆盖；同名输出自动追加 -2、-3 后缀。");
        actions.add(hint);
        actions.add(Box.createHorizontalGlue());
        progress.setPreferredSize(new Dimension(130, 6));
        progress.setMaximumSize(new Dimension(150, 6));
        progress.setVisible(false);
        progress.setBorderPainted(false);
        actions.add(progress);
        actions.add(Box.createHorizontalStrut(12));
        actions.add(openButton);
        actions.add(Box.createHorizontalStrut(8));
        actions.add(convertButton);

        wrapper.add(config);
        wrapper.add(actions);
        return wrapper;
    }

    private JComponent buildResultSplit() {
        CardPanel previewCard = new CardPanel(16);
        previewCard.setLayout(new BorderLayout(0, 12));
        previewCard.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel previewHeader = UiKit.transparent();
        previewHeader.setLayout(new BoxLayout(previewHeader, BoxLayout.X_AXIS));
        previewHeader.add(UiKit.sectionTitle("转换结果预览"));
        previewHeader.add(Box.createHorizontalStrut(8));
        previewHeader.add(UiKit.badge("UTF-8", new Color(0xF3F4F6), Theme.MUTED));
        previewCard.add(previewHeader, BorderLayout.NORTH);

        previewArea.setEditable(false);
        previewArea.setLineWrap(true);
        previewArea.setWrapStyleWord(true);
        previewArea.setFont(Theme.font(Font.PLAIN, 12));
        previewArea.setBackground(Theme.SURFACE);
        previewArea.setForeground(Theme.TEXT);
        previewArea.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        previewArea.setText("选择文件并开始转换后，这里会显示最后一次成功输出的内容。");
        previewArea.setCaretPosition(0);
        JScrollPane previewScroll = UiKit.scroll(previewArea);
        previewScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        previewCard.add(previewScroll, BorderLayout.CENTER);

        CardPanel logCard = new CardPanel(16);
        logCard.setLayout(new BorderLayout());
        logCard.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        logCard.add(log, BorderLayout.CENTER);

        JSplitPane split = UiKit.split(previewCard, logCard, 0.58);
        return split;
    }

    private void wireActions() {
        convertButton.addActionListener(e -> startConvert());
        openButton.addActionListener(e -> UiKit.openDirectory(this, lastOutputDir));
    }

    private void addFiles() {
        String current = outputField.getText().isBlank()
                ? fileModel.isEmpty() ? "" : fileModel.getElementAt(0).toString()
                : outputField.getText();
        List<Path> paths = UiKit.chooseConvertFiles(this, current);
        addPaths(paths);
    }

    /**
     * 供命令行启动参数使用：把文件直接加入转换列表。
     */
    public void addExternalFiles(List<Path> paths) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        addPaths(paths);
    }

    private void addPaths(List<Path> paths) {
        Set<Path> existing = new LinkedHashSet<>();
        for (int i = 0; i < fileModel.size(); i++) {
            existing.add(fileModel.getElementAt(i));
        }
        int added = 0;
        int skipped = 0;
        for (Path path : paths) {
            Path normalized = path.toAbsolutePath().normalize();
            if (!Files.isRegularFile(normalized) || DocFormat.fromPath(normalized).isEmpty()) {
                skipped++;
                continue;
            }
            if (existing.add(normalized)) {
                fileModel.addElement(normalized);
                added++;
            } else {
                skipped++;
            }
        }
        updateCount();
        if (fileModel.size() > 0 && outputField.getText().isBlank()) {
            outputField.setText(fileModel.getElementAt(0).getParent().toString());
        }
        if (added > 0) {
            status.accept("已添加 " + added + " 个文件");
            log.info("添加 " + added + " 个源文件" + (skipped > 0 ? "，忽略 " + skipped + " 个" : ""));
        } else if (skipped > 0) {
            log.warning("没有添加新文件（" + skipped + " 个不支持、重复或不存在）");
        }
    }

    private void removeSelected() {
        int[] selected = fileList.getSelectedIndices();
        for (int i = selected.length - 1; i >= 0; i--) {
            fileModel.remove(selected[i]);
        }
        updateCount();
        if (fileModel.isEmpty()) {
            outputField.setText("");
        }
    }

    private void updateCount() {
        int count = fileModel.size();
        countBadge.setText(count + " 个文件");
        countBadge.setBackground(count > 0 ? Theme.PRIMARY_SOFT : new Color(0xF3F4F6));
        countBadge.setForeground(count > 0 ? Theme.PRIMARY : Theme.MUTED);
    }

    private void chooseOutputDir() {
        Path selected = UiKit.chooseDirectory(this, "选择转换输出目录", outputField.getText());
        if (selected != null) {
            outputField.setText(selected.toString());
            status.accept("输出目录：" + selected);
        }
    }

    private void startConvert() {
        if (busy) {
            return;
        }
        if (fileModel.isEmpty()) {
            UiKit.showWarning(this, "没有源文件", "请先添加至少一个 TXT / MD / YAML / YML / XML 文件。");
            return;
        }
        DocFormat target = targetFormat();
        Path outputDir;
        String raw = outputField.getText().trim();
        if (raw.isEmpty()) {
            outputDir = fileModel.getElementAt(0).getParent();
        } else {
            try {
                outputDir = Path.of(raw);
            } catch (RuntimeException ex) {
                UiKit.showError(this, "输出路径无效", raw);
                return;
            }
            if (!outputDir.isAbsolute()) {
                UiKit.showWarning(this, "需要绝对路径", "输出目录需要使用绝对路径。");
                return;
            }
        }
        if (outputDir == null) {
            UiKit.showError(this, "输出路径无效", "无法确定输出目录。");
            return;
        }
        List<Path> sources = new ArrayList<>();
        for (int i = 0; i < fileModel.size(); i++) {
            sources.add(fileModel.getElementAt(i));
        }
        boolean overwrite = overwriteBox.isSelected();
        setBusy(true);
        log.clear();
        previewArea.setText("");
        progress.setValue(0);
        progress.setMaximum(sources.size());
        log.info("开始转换 " + sources.size() + " 个文件 → " + target.displayName()
                + (overwrite ? "（允许覆盖）" : "（自动避让同名）"));
        status.accept("正在转换 " + sources.size() + " 个文件…");

        new SwingWorker<BatchResult, Update>() {
            private final List<ConversionResult> successes = new ArrayList<>();
            private final List<String> failures = new ArrayList<>();

            @Override
            protected BatchResult doInBackground() {
                for (int i = 0; i < sources.size(); i++) {
                    Path source = sources.get(i);
                    publish(new Update(i, sources.size(), source, false, null));
                    try {
                        ConversionResult result = converter.convert(source, outputDir, target, overwrite);
                        successes.add(result);
                        publish(new Update(i, sources.size(), source, true, result));
                    } catch (Exception ex) {
                        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                        failures.add(source.getFileName() + "：" + message);
                        publish(new Update(i, sources.size(), source, false, message));
                    }
                }
                return new BatchResult(successes, failures);
            }

            @Override
            protected void process(List<Update> chunks) {
                for (Update update : chunks) {
                    progress.setValue(update.index() + 1);
                    if (update.success() && update.result() != null) {
                        ConversionResult result = update.result();
                        log.success("[" + (update.index() + 1) + "/" + update.total() + "] "
                                + result.source().getFileName() + " → " + result.target().getFileName()
                                + " · " + FormatUtil.fileSize(result.outputBytes()));
                        log.info("编码：" + result.sourceEncoding() + "；输出："
                                + result.target().getParent());
                        previewArea.setText(result.preview());
                        previewArea.setCaretPosition(0);
                    } else if (!update.success() && update.error() != null) {
                        log.error("[" + (update.index() + 1) + "/" + update.total() + "] "
                                + update.source().getFileName() + "：" + update.error());
                    }
                }
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    BatchResult batch = get();
                    lastOutputDir = outputDir;
                    openButton.setEnabled(true);
                    progress.setValue(progress.getMaximum());
                    if (batch.failures().isEmpty()) {
                        log.success("转换完成：" + batch.successes().size() + " 个文件成功，输出到 " + outputDir);
                        status.accept("转换完成：" + batch.successes().size() + " 个文件");
                    } else {
                        log.warning("转换结束：成功 " + batch.successes().size()
                                + " 个，失败 " + batch.failures().size() + " 个");
                        status.accept("转换结束，部分文件失败");
                        String details = String.join("\n", batch.failures());
                        if (details.length() > 1600) {
                            details = details.substring(0, 1600) + "\n…";
                        }
                        UiKit.showWarning(ConvertPanel.this, "部分文件转换失败",
                                "成功 " + batch.successes().size() + " 个，失败 "
                                        + batch.failures().size() + " 个。\n\n" + details);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    log.error(cause.getMessage());
                    UiKit.showError(ConvertPanel.this, "转换失败", cause.getMessage());
                    status.accept("转换失败");
                }
            }
        }.execute();
    }

    private DocFormat targetFormat() {
        return switch (targetCombo.getSelectedIndex()) {
            case 0 -> DocFormat.TXT;
            case 1 -> DocFormat.MD;
            case 2 -> DocFormat.YAML;
            case 3 -> DocFormat.YML;
            case 4 -> DocFormat.XML;
            default -> DocFormat.MD;
        };
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        convertButton.setEnabled(!busy);
        convertButton.setText(busy ? "转换中…" : "开始转换");
        targetCombo.setEnabled(!busy);
        outputField.setEnabled(!busy);
        overwriteBox.setEnabled(!busy);
        progress.setVisible(busy);
    }

    private final class SourceRenderer extends JPanel implements ListCellRenderer<Path> {
        private final JLabel icon = new JLabel(UiKit.icon("file", new Color(0x64748B), 20));
        private final JLabel name = new JLabel();
        private final JLabel meta = new JLabel();

        private SourceRenderer() {
            super(new BorderLayout(9, 0));
            setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
            JPanel text = UiKit.transparent();
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            name.setFont(Theme.font(Font.PLAIN, 12));
            name.setForeground(Theme.TEXT);
            meta.setFont(Theme.font(Font.PLAIN, 10));
            meta.setForeground(Theme.FAINT);
            text.add(name);
            text.add(Box.createVerticalStrut(1));
            text.add(meta);
            add(icon, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Path> list, Path value,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            setBackground(isSelected ? Theme.PRIMARY_SOFT : Theme.SURFACE);
            setOpaque(true);
            name.setText(value.getFileName() == null ? value.toString() : value.getFileName().toString());
            meta.setText(value.getParent() + "  ·  " + FormatUtil.fileSize(sizeOf(value)));
            return this;
        }

        private long sizeOf(Path path) {
            try {
                return Files.size(path);
            } catch (Exception ex) {
                return -1;
            }
        }
    }

    private final class DropHandler extends TransferHandler {
        @Override
        public boolean canImport(TransferSupport support) {
            return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean importData(TransferSupport support) {
            if (!canImport(support)) {
                return false;
            }
            try {
                Transferable transferable = support.getTransferable();
                List<File> files = (List<File>) transferable.getTransferData(DataFlavor.javaFileListFlavor);
                List<Path> paths = files.stream().map(File::toPath).toList();
                addPaths(paths);
                return true;
            } catch (Exception ex) {
                UiKit.showError(ConvertPanel.this, "拖放失败", ex.getMessage());
                return false;
            }
        }
    }

    private record Update(int index, int total, Path source, boolean success,
                          Object payload) {
        private ConversionResult result() {
            return payload instanceof ConversionResult result ? result : null;
        }

        private String error() {
            return payload instanceof String message ? message : null;
        }
    }

    private record BatchResult(List<ConversionResult> successes, List<String> failures) {
    }
}
