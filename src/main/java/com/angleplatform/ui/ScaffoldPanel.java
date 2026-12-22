package com.angleplatform.ui;

import com.angleplatform.core.ScaffoldPlan;
import com.angleplatform.core.ScaffoldResult;
import com.angleplatform.core.YamlScaffolder;
import com.angleplatform.util.FormatUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public final class ScaffoldPanel extends JPanel {

    private static final String SAMPLE = """
            # 方式一：嵌套目录树（推荐）
            demo-project:
              pom.xml:
              README.md:
              .gitignore:
              src:
                main:
                  java:
                    com/example/App.java:
                  resources:
                    application.yml:
                test:
                  java:

            # 方式二：显式清单
            # name: demo-project
            # root: demo-project
            # directories:
            #   - src/main/java
            #   - docs
            # files:
            #   - pom.xml
            #   - README.md

            # 规则：
            # 1. 值为对象 => 目录；值为标量/空 => 按名称推断文件或目录。
            # 2. 名称以 / 结尾 => 强制目录；pom.xml / README.md 等自动视为文件。
            # 3. 路径里的父目录会自动补齐；只创建空文件，不写入内容。
            # 4. 已存在的同名项会跳过，不覆盖原文件。
            # 5. 根目录名可在界面单独覆盖；留空则使用 root/name 或文件名。
            """;

    private final Consumer<String> status;
    private final JTextField yamlField = UiKit.field("选择 .yaml 或 .yml 文件");
    private final JTextField parentField = UiKit.field("例如：D:\\work\\projects");
    private final JTextField rootField = UiKit.field("可选；留空则使用 YAML 中的 root/name 或文件名");
    private final JButton parseButton = UiKit.secondaryButton("解析预览");
    private final JButton createButton = UiKit.primaryButton("创建空结构");
    private final JButton openButton = UiKit.ghostButton("打开根目录");
    private final TreePreview preview = new TreePreview();
    private final LogView log = new LogView("执行日志");
    private final JLabel rootValue = new JLabel("—");
    private final JLabel dirsValue = new JLabel("0");
    private final JLabel filesValue = new JLabel("0");
    private final YamlScaffolder scaffolder = new YamlScaffolder();

    private ScaffoldPlan currentPlan;
    private Path lastCreatedRoot;
    private boolean busy;

    public ScaffoldPanel(Consumer<String> status) {
        this.status = status;
        setLayout(new BorderLayout(0, 16));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        wireActions();
        openButton.setEnabled(false);
        status.accept("YAML 建目录：选择 YAML 与目标父目录");
    }

    private JComponent buildHeader() {
        JPanel header = UiKit.transparent();
        header.setLayout(new BorderLayout());
        JPanel left = UiKit.transparent();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiKit.pageTitle("YAML 建目录"));
        left.add(Box.createVerticalStrut(4));
        left.add(UiKit.pageDescription("按 YAML 描述的层级和父路径批量创建空目录、空文件，不改动已有内容。"));
        header.add(left, BorderLayout.WEST);

        JPanel right = UiKit.transparent();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.add(UiKit.badge("safe create", Theme.PRIMARY_SOFT, Theme.PRIMARY));
        right.add(Box.createHorizontalStrut(8));
        right.add(UiKit.badge("不覆盖已有文件", Theme.SUCCESS_SOFT, Theme.SUCCESS));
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

        addRow(card, 0, "YAML 文件", yamlField, browseButton("浏览…", this::chooseYaml));
        addRow(card, 1, "目标父目录", parentField, browseButton("浏览…", this::chooseParent));
        addRow(card, 2, "根目录名", rootField, UiKit.hint("可覆盖 YAML 中的根目录名"));

        GridBagConstraints actions = new GridBagConstraints();
        actions.gridx = 0;
        actions.gridy = 3;
        actions.gridwidth = 3;
        actions.weightx = 1;
        actions.fill = GridBagConstraints.HORIZONTAL;
        actions.insets = new Insets(2, 0, 0, 0);
        card.add(buildActionRow(), actions);
        return card;
    }

    private void addRow(CardPanel card, int row, String labelText, JTextField field, JComponent trailing) {
        GridBagConstraints label = new GridBagConstraints();
        label.gridx = 0;
        label.gridy = row;
        label.anchor = GridBagConstraints.WEST;
        label.insets = new Insets(0, 0, 8, 10);
        JLabel text = UiKit.label(labelText);
        text.setPreferredSize(new Dimension(72, 34));
        text.setMinimumSize(new Dimension(72, 34));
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

    private JComponent buildActionRow() {
        JPanel row = UiKit.transparent();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        JButton sampleButton = UiKit.ghostButton("查看 YAML 写法");
        sampleButton.addActionListener(e -> UiKit.showLongText(this, "YAML 项目结构写法", SAMPLE));
        row.add(sampleButton);
        row.add(Box.createHorizontalGlue());
        row.add(openButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(parseButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(createButton);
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
        sideCard.add(buildSummary(), BorderLayout.NORTH);
        sideCard.add(log, BorderLayout.CENTER);

        JSplitPane split = UiKit.split(treeCard, sideCard, 0.67);
        return split;
    }

    private JComponent buildSummary() {
        JPanel summary = new JPanel();
        summary.setOpaque(false);
        summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));

        JPanel top = UiKit.row(10, UiKit.sectionTitle("计划摘要"));
        summary.add(top);
        summary.add(Box.createVerticalStrut(6));
        rootValue.setFont(Theme.font(Font.PLAIN, 11));
        rootValue.setForeground(Theme.MUTED);
        rootValue.setText("根目录：—");
        rootValue.setToolTipText(null);
        summary.add(rootValue);
        summary.add(Box.createVerticalStrut(7));

        JPanel counts = UiKit.transparent();
        counts.setLayout(new BoxLayout(counts, BoxLayout.X_AXIS));
        counts.add(metric("目录", dirsValue));
        counts.add(Box.createHorizontalStrut(18));
        counts.add(metric("空文件", filesValue));
        counts.add(Box.createHorizontalGlue());
        summary.add(counts);
        summary.add(Box.createVerticalStrut(7));
        JLabel hint = UiKit.hint("已存在项自动跳过，绝不覆盖。");
        summary.add(hint);
        return summary;
    }

    private JComponent metric(String label, JLabel value) {
        JPanel panel = UiKit.transparent();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        value.setFont(Theme.font(Font.BOLD, 18));
        value.setForeground(Theme.TEXT);
        panel.add(value);
        JLabel caption = UiKit.hint(label);
        caption.setBorder(BorderFactory.createEmptyBorder(4, 5, 0, 0));
        panel.add(caption);
        return panel;
    }

    private void wireActions() {
        parseButton.addActionListener(e -> parsePreview());
        createButton.addActionListener(e -> prepareCreate());
        openButton.addActionListener(e -> {
            Path root = lastCreatedRoot != null ? lastCreatedRoot
                    : currentPlan != null ? currentPlan.rootDir() : null;
            UiKit.openDirectory(this, root);
        });
        yamlField.addActionListener(e -> parsePreview());
        parentField.addActionListener(e -> parsePreview());
    }

    private void chooseYaml() {
        Path selected = UiKit.chooseYamlFile(this, yamlField.getText());
        if (selected != null) {
            yamlField.setText(selected.toString());
            if (parentField.getText().isBlank() && selected.getParent() != null) {
                parentField.setText(selected.getParent().toString());
            }
            status.accept("已选择 YAML：" + selected);
        }
    }

    private void chooseParent() {
        Path selected = UiKit.chooseDirectory(this, "选择创建项目的父目录", parentField.getText());
        if (selected != null) {
            parentField.setText(selected.toString());
            status.accept("目标父目录：" + selected);
        }
    }

    private Input readInput() {
        String yamlText = yamlField.getText().trim();
        String parentText = parentField.getText().trim();
        if (yamlText.isEmpty()) {
            throw new IllegalArgumentException("请选择 YAML 文件。");
        }
        if (parentText.isEmpty()) {
            throw new IllegalArgumentException("请选择目标父目录。");
        }
        Path yaml;
        Path parent;
        try {
            yaml = Path.of(yamlText);
            parent = Path.of(parentText);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("路径格式不正确。");
        }
        if (!yaml.isAbsolute() || !parent.isAbsolute()) {
            throw new IllegalArgumentException("YAML 文件和目标父目录都需要使用绝对路径。");
        }
        return new Input(yaml, parent, rootField.getText().trim());
    }

    private void parsePreview() {
        if (busy) {
            return;
        }
        Input input;
        try {
            input = readInput();
        } catch (IllegalArgumentException ex) {
            UiKit.showWarning(this, "输入不完整", ex.getMessage());
            return;
        }
        setBusy(true, "解析中…");
        log.clear();
        log.info("解析 YAML：" + input.yaml());
        status.accept("正在解析 YAML…");
        new SwingWorker<ScaffoldPlan, Void>() {
            @Override
            protected ScaffoldPlan doInBackground() throws Exception {
                return scaffolder.load(input.yaml(), input.parent(), input.rootOverride());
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

    private void prepareCreate() {
        if (busy) {
            return;
        }
        Input input;
        try {
            input = readInput();
        } catch (IllegalArgumentException ex) {
            UiKit.showWarning(this, "输入不完整", ex.getMessage());
            return;
        }
        setBusy(true, "检查计划…");
        log.clear();
        log.info("重新解析 YAML，确保使用最新配置…");
        new SwingWorker<ScaffoldPlan, Void>() {
            @Override
            protected ScaffoldPlan doInBackground() throws Exception {
                return scaffolder.load(input.yaml(), input.parent(), input.rootOverride());
            }

            @Override
            protected void done() {
                setBusy(false, null);
                try {
                    ScaffoldPlan plan = get();
                    applyPlan(plan);
                    boolean confirmed = UiKit.confirm(ScaffoldPanel.this, "确认创建目录结构",
                            "即将创建以下空结构：\n\n"
                                    + "根目录：" + plan.rootDir() + "\n"
                                    + "目录：" + plan.directoryCount() + " 个\n"
                                    + "空文件：" + plan.fileCount() + " 个\n\n"
                                    + "已存在的同名项会自动跳过，不会覆盖任何已有文件。\n"
                                    + "是否继续？");
                    if (confirmed) {
                        runCreate(plan);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    handlePlanError(ex);
                }
            }
        }.execute();
    }

    private void runCreate(ScaffoldPlan plan) {
        setBusy(true, "创建中…");
        log.clear();
        log.info("开始创建：" + plan.rootDir());
        status.accept("正在创建目录结构…");
        new SwingWorker<ScaffoldResult, String>() {
            @Override
            protected ScaffoldResult doInBackground() {
                return scaffolder.create(plan, this::publish);
            }

            @Override
            protected void process(java.util.List<String> chunks) {
                for (String chunk : chunks) {
                    if (chunk.startsWith("[错误]")) {
                        log.error(chunk.substring(4).trim());
                    } else if (chunk.startsWith("[完成]")) {
                        log.success(chunk.substring(4).trim());
                    } else if (chunk.startsWith("[跳过]")) {
                        log.warning(chunk);
                    } else {
                        log.info(chunk);
                    }
                }
            }

            @Override
            protected void done() {
                setBusy(false, null);
                try {
                    ScaffoldResult result = get();
                    lastCreatedRoot = result.rootDir();
                    currentPlan = plan;
                    openButton.setEnabled(true);
                    if (result.errors() == 0) {
                        log.success("创建完成：目录 " + result.createdDirectories()
                                + "，文件 " + result.createdFiles() + "，跳过 " + result.skipped());
                        status.accept("已创建：" + result.rootDir());
                        UiKit.showInfo(ScaffoldPanel.this, "创建完成",
                                "空项目结构已创建：\n\n" + result.rootDir()
                                        + "\n\n新建目录 " + result.createdDirectories()
                                        + " 个，空文件 " + result.createdFiles()
                                        + " 个，跳过 " + result.skipped() + " 项。");
                    } else {
                        log.warning("创建结束，但有 " + result.errors() + " 个错误，请查看日志。");
                        status.accept("创建结束，存在错误");
                        UiKit.showWarning(ScaffoldPanel.this, "部分项目未创建",
                                "共发生 " + result.errors() + " 个错误。\n"
                                        + "已创建目录 " + result.createdDirectories()
                                        + " 个，文件 " + result.createdFiles()
                                        + " 个。\n\n详细信息请查看右侧执行日志。");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    log.error(cause.getMessage());
                    UiKit.showError(ScaffoldPanel.this, "创建失败", cause.getMessage());
                    status.accept("创建失败");
                }
            }
        }.execute();
    }

    private void applyPlan(ScaffoldPlan plan) {
        currentPlan = plan;
        lastCreatedRoot = null;
        preview.setTree(plan.preview(), plan.directoryCount() + " 目录 · " + plan.fileCount() + " 文件", true);
        rootValue.setText("根目录：" + FormatUtil.oneLine(plan.rootDir().toString(), 44));
        rootValue.setToolTipText(plan.rootDir().toString());
        dirsValue.setText(String.valueOf(plan.directoryCount()));
        filesValue.setText(String.valueOf(plan.fileCount()));
        createButton.setEnabled(true);
        openButton.setEnabled(false);
        log.success("解析完成：根目录 " + plan.rootName() + "，目录 "
                + plan.directoryCount() + " 个，空文件 " + plan.fileCount() + " 个。");
        for (String note : plan.notes()) {
            log.warning(note);
        }
        status.accept("计划就绪：" + plan.rootDir());
    }

    private void handlePlanError(ExecutionException ex) {
        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
        preview.setPlaceholder("YAML 解析失败");
        createButton.setEnabled(false);
        log.error(cause.getMessage());
        UiKit.showError(this, "YAML 解析失败", cause.getMessage());
        status.accept("YAML 解析失败");
    }

    private void setBusy(boolean busy, String text) {
        this.busy = busy;
        parseButton.setEnabled(!busy);
        createButton.setEnabled(!busy && currentPlan != null);
        parseButton.setText(busy && text != null ? text : "解析预览");
        if (busy && text != null && text.startsWith("创建")) {
            createButton.setText("创建中…");
        } else {
            createButton.setText("创建空结构");
        }
    }

    private record Input(Path yaml, Path parent, String rootOverride) {
    }
}
