package com.angleplatform.core.prompt;

import com.angleplatform.core.DirectoryScanner;
import com.angleplatform.core.DirectoryTreeWriter;
import com.angleplatform.core.ScanOptions;
import com.angleplatform.core.ScanResult;
import com.angleplatform.util.FormatUtil;
import com.angleplatform.util.TextIO;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 把 README 与项目目录转换为可直接粘贴给大模型的结构化 Prompt。
 */
public final class PromptBuilder {

    private static final int MAX_README_CHARS = 12_000;
    private static final int MAX_TREE_CHARS = 16_000;
    private static final int MAX_EXTRA_CHARS = 4_000;
    private static final int MAX_TECH_MARKERS = 24;

    public ProjectPrompt build(PromptOptions options) throws IOException, PromptException {
        if (options == null) {
            throw new PromptException("缺少 Prompt 参数");
        }
        if (options.readme() == null) {
            throw new PromptException("请选择 README 文件");
        }
        Path readme = options.readme().toAbsolutePath().normalize();
        if (!Files.isRegularFile(readme)) {
            throw new PromptException("README 文件不存在：" + readme);
        }
        Path project = options.projectDir() == null ? null : options.projectDir().toAbsolutePath().normalize();
        if (project == null || !Files.isDirectory(project)) {
            throw new PromptException("项目目录不存在：" + project);
        }

        String readmeText = TextIO.read(readme).text();
        Truncated readmePart = truncate(readmeText, MAX_README_CHARS, "\n… README 已截断");
        ScanResult scan = new DirectoryScanner(new ScanOptions(true, false, true,
                List.of(), 0)).scan(project);
        String fullTree = DirectoryTreeWriter.renderTree(scan.root(), false);
        Truncated treePart = truncate(fullTree, MAX_TREE_CHARS, "\n… 目录树已截断");
        List<String> techMarkers = detectTechnologies(project);
        String extra = options.extraRequirements() == null ? "" : options.extraRequirements().strip();
        if (extra.length() > MAX_EXTRA_CHARS) {
            extra = extra.substring(0, MAX_EXTRA_CHARS) + "\n… 补充要求已截断";
        }

        String prompt = compose(options.style(), project, readme, readmePart, treePart,
                scan, techMarkers, extra);
        int treeLines = fullTree.isEmpty() ? 0 : fullTree.split("\n", -1).length;
        return new ProjectPrompt(prompt, treeLines, readmeText.length(), techMarkers,
                treePart.truncated(), readmePart.truncated());
    }

    private String compose(PromptStyle style, Path project, Path readme, Truncated readmePart,
                           Truncated treePart, ScanResult scan, List<String> techMarkers,
                           String extra) {
        StringBuilder out = new StringBuilder(24_000);
        out.append("你是一名资深软件架构师和项目导师。请仅基于我提供的 README 与目录结构材料，")
                .append("帮助我理解这个真实项目。\n\n");

        out.append("## 一、任务类型：").append(style.label()).append("\n\n");
        out.append(styleTask(style)).append("\n\n");

        out.append("## 二、项目材料\n\n");
        out.append("- 项目根目录：`").append(project).append("`\n");
        out.append("- README：`").append(readme).append("`\n");
        out.append("- 目录统计：").append(scan.directories()).append(" 个目录，")
                .append(scan.files()).append(" 个文件，约 ")
                .append(FormatUtil.fileSize(scan.totalBytes())).append("\n");
        out.append("- 目录扫描已忽略常见构建/缓存目录（如 .git、node_modules、target、build、dist 等）；")
                .append("符号链接不会跟随。\n");
        out.append("- 检测到的技术标记：\n");
        if (techMarkers.isEmpty()) {
            out.append("  - 未从根目录识别到明显技术标记，请以 README 和目录结构为准。\n");
        } else {
            for (String marker : techMarkers) {
                out.append("  - ").append(marker).append('\n');
            }
        }
        if (treePart.truncated()) {
            out.append("- 注意：目录树超过 ").append(MAX_TREE_CHARS).append(" 字符，已截断。\n");
        }
        if (readmePart.truncated()) {
            out.append("- 注意：README 超过 ").append(MAX_README_CHARS).append(" 字符，已截断。\n");
        }
        out.append('\n');

        out.append("### README 内容\n\n");
        out.append(fenced(readmePart.text().isBlank() ? "（README 为空）" : readmePart.text(),
                languageOf(readme.getFileName().toString()))).append('\n');

        out.append("### 目录结构\n\n");
        out.append(fenced(treePart.text(), "text")).append('\n');

        out.append("## 三、输出要求\n\n");
        out.append(outputRequirements(style)).append("\n\n");

        out.append("## 四、事实约束\n\n");
        out.append("- 只使用 README、目录结构和其中能直接确认的信息；")
                .append("不要编造不存在的类名、模块名、接口、版本号或依赖。\n");
        out.append("- 无法从材料确认的内容，明确写“需查看源码确认”，并说明需要看哪个文件。\n");
        out.append("- 每条结论尽量给出证据：README 原文、目录路径或文件名。\n");
        out.append("- 区分“事实”和“推测”；推测必须标注为推测。\n");
        out.append("- 如果材料不足以完成某项输出，先说明缺口，不要用常识填充。\n");
        out.append("- 使用中文回答，表格列名清晰，避免空泛的套话。\n\n");

        out.append("## 五、补充要求\n\n");
        out.append(extra.isBlank() ? "（无额外要求）\n" : extra + "\n");
        return out.toString();
    }

    private static String styleTask(PromptStyle style) {
        return switch (style) {
            case PROJECT_OVERVIEW -> """
                    请完成一份面向新成员的项目解读，至少包含：
                    1. 一句话项目定位：它解决什么问题、面向谁。
                    2. 模块职责表：模块名 | 负责的业务 | 关键包/类（无法确认则写需查看源码确认）。
                    3. 模块依赖关系：依赖方 | 被依赖方 | 复用/调用方式 | 证据。
                    4. 技术栈清单：技术 | 版本 | 作用 | 证据。
                    5. 目录结构优点与问题：各至少 3 条，说明对团队分工、构建和部署的影响。
                    6. 新人建议阅读顺序：按文件/目录给出 5～8 步。
                    7. 不确定项清单：列出必须进源码确认的点。
                    """;
            case ARCHITECTURE -> """
                    请完成一次架构梳理，至少包含：
                    1. 架构风格判断：分层/模块化/微服务/单体等，并说明判断依据。
                    2. 模块边界与职责：模块 | 对外能力 | 内部关键包 | 边界风险。
                    3. 关键数据流或请求链路：从入口到存储，标出经过的目录/模块。
                    4. 依赖与耦合：内部模块依赖、第三方依赖、潜在循环或跨层调用。
                    5. 配置与部署：环境配置、构建方式、运行入口、部署单元。
                    6. 架构风险：按高/中/低列出，附证据与重构建议。
                    7. 仍需进源码确认的问题清单。
                    """;
            case ONBOARDING -> """
                    请制定一份 3 天新人上手计划，至少包含：
                    1. 第一天：环境准备、启动方式、目录导览，按步骤列出。
                    2. 第二天：核心业务流程与对应代码入口，给出阅读路径。
                    3. 第三天：完成一个低风险小任务，说明修改点、验证方式和提交检查项。
                    4. 常见坑：配置、依赖、构建、数据库、端口、权限等，附证据。
                    5. 必读文件清单：按优先级排序，并说明每个文件解决什么问题。
                    6. 无法从材料确认的启动步骤或命令。
                    """;
            case CODE_REVIEW -> """
                    请做一次“材料级”代码审查，至少包含：
                    1. 审查范围与限制：说明只基于 README 和目录结构，未读取全部源码。
                    2. 风险表：严重级别 | 位置/模块 | 问题 | 影响 | 建议 | 证据。
                    3. 结构性问题：分层、模块边界、循环依赖、配置分散、测试缺口。
                    4. 安全与运维风险：密钥、权限、日志、构建产物、依赖治理。
                    5. 可执行的改进顺序：先做什么、后做什么，以及验证方式。
                    6. 必须查看源码后才能确认的审查项。
                    """;
        };
    }

    private static String outputRequirements(PromptStyle style) {
        String common = """
                优先使用 Markdown 表格；每个表格后附 1～3 句结论。
                如果某项无法从材料判断，保留表头并填写“需查看源码确认”，不要省略该项。
                """;
        return switch (style) {
            case PROJECT_OVERVIEW -> common + """
                    最后给出“如果只读 5 个文件，应该读哪 5 个”的建议。
                    """;
            case ARCHITECTURE -> common + """
                    最后给出“最值得优先验证的 3 个架构假设”。
                    """;
            case ONBOARDING -> common + """
                    最后给出一份可直接执行的每日 checklist。
                    """;
            case CODE_REVIEW -> common + """
                    最后按 P0/P1/P2 汇总问题数量，并说明哪些结论需要源码复核。
                    """;
        };
    }

    private static List<String> detectTechnologies(Path project) {
        Set<String> markers = new LinkedHashSet<>();
        addFileMarker(project, markers, "pom.xml", "Maven");
        addFileMarker(project, markers, "build.gradle", "Gradle");
        addFileMarker(project, markers, "build.gradle.kts", "Gradle (Kotlin DSL)");
        addFileMarker(project, markers, "settings.gradle", "Gradle");
        addFileMarker(project, markers, "package.json", "Node.js");
        addFileMarker(project, markers, "pnpm-lock.yaml", "pnpm");
        addFileMarker(project, markers, "yarn.lock", "Yarn");
        addFileMarker(project, markers, "package-lock.json", "npm");
        addFileMarker(project, markers, "requirements.txt", "Python");
        addFileMarker(project, markers, "pyproject.toml", "Python");
        addFileMarker(project, markers, "go.mod", "Go");
        addFileMarker(project, markers, "Cargo.toml", "Rust");
        addFileMarker(project, markers, "composer.json", "PHP / Composer");
        addFileMarker(project, markers, "Dockerfile", "Docker");
        addFileMarker(project, markers, "docker-compose.yml", "Docker Compose");
        addFileMarker(project, markers, "application.yml", "YAML 配置");
        addFileMarker(project, markers, "application.properties", "Properties 配置");
        if (Files.isDirectory(project.resolve(".github/workflows"))) {
            markers.add("GitHub Actions");
        }

        String pom = readSnippet(project.resolve("pom.xml"));
        if (!pom.isBlank()) {
            if (containsIgnoreCase(pom, "spring-boot")) {
                markers.add("Spring Boot");
            }
            if (containsIgnoreCase(pom, "spring-webmvc") || containsIgnoreCase(pom, "springmvc")) {
                markers.add("Spring MVC");
            }
            if (containsIgnoreCase(pom, "mybatis")) {
                markers.add("MyBatis");
            }
            if (containsIgnoreCase(pom, "mysql")) {
                markers.add("MySQL");
            }
            if (containsIgnoreCase(pom, "redis")) {
                markers.add("Redis");
            }
            if (containsIgnoreCase(pom, "junit")) {
                markers.add("JUnit");
            }
            String javaVersion = regexValue(pom, "<java.version>([^<]+)</java.version>");
            if (javaVersion != null) {
                markers.add("Java " + javaVersion);
            }
        }

        String packageJson = readSnippet(project.resolve("package.json"));
        if (!packageJson.isBlank()) {
            for (String framework : List.of("react", "vue", "@angular/core", "next", "nuxt",
                    "express", "nestjs", "typescript", "vite", "webpack", "element-plus", "antd")) {
                if (packageJson.contains("\"" + framework + "\"")) {
                    markers.add(framework);
                }
            }
        }

        String requirements = readSnippet(project.resolve("requirements.txt")).toLowerCase(Locale.ROOT);
        if (!requirements.isBlank()) {
            for (String framework : List.of("flask", "django", "fastapi", "pandas", "numpy",
                    "pytorch", "tensorflow", "sqlalchemy")) {
                if (requirements.contains(framework)) {
                    markers.add(framework);
                }
            }
        }

        String goMod = readSnippet(project.resolve("go.mod"));
        if (!goMod.isBlank()) {
            String module = regexValue(goMod, "(?m)^module\\s+(\\S+)");
            if (module != null) {
                markers.add("Go module: " + module);
            }
        }
        return markers.stream().limit(MAX_TECH_MARKERS).toList();
    }

    private static void addFileMarker(Path project, Set<String> markers, String file, String label) {
        if (Files.exists(project.resolve(file))) {
            markers.add(label + " (" + file + ")");
        }
    }

    private static String readSnippet(Path path) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > 2L * 1024 * 1024) {
                return "";
            }
            String text = TextIO.read(path, 2L * 1024 * 1024).text();
            return text.length() > 500_000 ? text.substring(0, 500_000) : text;
        } catch (IOException | RuntimeException ex) {
            return "";
        }
    }

    private static boolean containsIgnoreCase(String text, String needle) {
        return text.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
    }

    private static String regexValue(String text, String regex) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(regex).matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private static String languageOf(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
            return "markdown";
        }
        if (lower.endsWith(".rst")) {
            return "rst";
        }
        return "text";
    }

    private static String fenced(String content, String language) {
        String fence = "```";
        while (content.contains(fence)) {
            fence += "`";
        }
        return fence + language + "\n" + content + (content.endsWith("\n") ? "" : "\n") + fence;
    }

    private static Truncated truncate(String text, int maxChars, String marker) {
        if (text == null) {
            return new Truncated("", false);
        }
        if (text.length() <= maxChars) {
            return new Truncated(text, false);
        }
        int cut = text.lastIndexOf('\n', maxChars);
        if (cut < maxChars / 2) {
            cut = maxChars;
        }
        return new Truncated(text.substring(0, cut) + marker, true);
    }

    private record Truncated(String text, boolean truncated) {
    }
}
