package com.angleplatform.core;

import com.angleplatform.util.PathUtil;
import com.angleplatform.util.TextIO;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 解析 YAML 项目结构，并只创建空目录 / 空文件，不覆盖已有内容。
 *
 * <p>支持的 YAML 形态见 README，核心规则：
 * <ul>
 *   <li>嵌套映射：值为映射 → 目录；值为标量 → 文件；空值按名称推断。</li>
 *   <li>显式清单：{@code directories}/{@code dirs} 与 {@code files}。</li>
 *   <li>路径可包含 /，缺少的父目录会自动补齐。</li>
 * </ul>
 */
public final class YamlScaffolder {

    private static final int MAX_ENTRIES = 20_000;
    private static final int MAX_PATH_LENGTH = 1_024;
    private static final int MAX_MESSAGES = 2_000;
    private static final Set<String> KNOWN_FILE_NAMES = Set.of(
            "license", "licence", "readme", "changelog", "contributing", "codeowners",
            "makefile", "dockerfile", "containerfile", "procfile", "gemfile", "rakefile",
            "jenkinsfile", "vagrantfile", "cmakelists.txt", ".gitignore", ".gitattributes",
            ".gitmodules", ".dockerignore", ".editorconfig", ".npmrc", ".nvmrc", ".prettierrc",
            ".eslintrc", ".env", ".env.example", ".htaccess");

    public ScaffoldPlan load(Path yamlFile, Path parentDir, String rootOverride)
            throws IOException, ScaffoldException {
        try {
            return loadInternal(yamlFile, parentDir, rootOverride);
        } catch (IllegalArgumentException ex) {
            throw new ScaffoldException(ex.getMessage() == null ? "YAML 路径不合法" : ex.getMessage(), ex);
        }
    }

    private ScaffoldPlan loadInternal(Path yamlFile, Path parentDir, String rootOverride)
            throws IOException, ScaffoldException {
        if (yamlFile == null) {
            throw new ScaffoldException("请选择 YAML 文件");
        }
        if (parentDir == null) {
            throw new ScaffoldException("请选择目标父目录");
        }
        Path yaml = yamlFile.toAbsolutePath().normalize();
        if (!Files.isRegularFile(yaml)) {
            throw new ScaffoldException("YAML 文件不存在：" + yaml);
        }
        Path parent = parentDir.toAbsolutePath().normalize();
        if (Files.exists(parent) && !Files.isDirectory(parent)) {
            throw new ScaffoldException("目标父路径不是目录：" + parent);
        }

        String text = TextIO.read(yaml).text();
        Object document = parseYaml(text, yaml);
        if (document == null) {
            throw new ScaffoldException("YAML 内容为空");
        }

        String yamlBase = stripExtension(yaml.getFileName().toString());
        List<String> notes = new ArrayList<>();
        PlanBuilder builder = new PlanBuilder(notes);

        String rootName;
        Object structure;
        if (document instanceof Map<?, ?> rawMap) {            Map<String, Object> map = stringKeyMap(rawMap);
            boolean explicit = hasStructuralKeys(map);
            String metadataRoot = scalar(map.get("root"));
            String metadataName = scalar(map.get("name"));
            String baseCandidate = firstNonBlank(rootOverride, metadataRoot, metadataName, yamlBase);

            if (explicit) {
                rootName = PathUtil.sanitizeFolderName(baseCandidate, yamlBase);
                addIgnoredRootKeys(map, notes);
                for (String key : List.of("structure", "tree")) {
                    if (map.containsKey(key)) {
                        structure = map.get(key);
                        parseStructure(structure, builder, "");
                    }
                }
                for (String key : List.of("directories", "dirs", "folders")) {
                    if (map.containsKey(key)) {
                        parseDirectoryGroup(map.get(key), builder, "");
                    }
                }
                if (map.containsKey("files")) {
                    parseFileGroup(map.get("files"), builder, "");
                }
            } else if (map.size() == 1) {
                Map.Entry<String, Object> only = map.entrySet().iterator().next();
                Object value = only.getValue();
                if (value instanceof Map<?, ?> nested) {
                    rootName = PathUtil.sanitizeFolderName(
                            firstNonBlank(rootOverride, metadataRoot, metadataName, only.getKey()),
                            yamlBase);
                    if (!rootName.equals(only.getKey()) && isBlank(rootOverride)
                            && isBlank(metadataRoot) && isBlank(metadataName)) {
                        notes.add("顶层项目名已规范化为目录名：" + rootName);
                    }
                    parseTree(nested, builder, "");
                } else if (value instanceof List<?> list) {
                    rootName = PathUtil.sanitizeFolderName(
                            firstNonBlank(rootOverride, metadataRoot, metadataName, only.getKey()),
                            yamlBase);
                    parseList(list, builder, "");
                } else {
                    throw new ScaffoldException("YAML 顶层只有字段 “" + only.getKey()
                            + "”，但没有找到目录结构。请使用嵌套映射、directories/files 或数组。");
                }
            } else {
                rootName = PathUtil.sanitizeFolderName(baseCandidate, yamlBase);
                Map<String, Object> treeMap = new LinkedHashMap<>(map);
                if (map.containsKey("name") || map.containsKey("root")) {
                    treeMap.remove("name");
                    treeMap.remove("root");
                    treeMap.remove("description");
                    treeMap.remove("version");
                    treeMap.remove("author");
                    if (treeMap.isEmpty()) {
                        throw new ScaffoldException("YAML 只有元数据，没有目录结构");
                    }
                    notes.add("根级 name/root 视为元数据，其余字段作为目录树。");
                }
                parseTree(treeMap, builder, "");
            }
        } else if (document instanceof List<?> list) {
            rootName = PathUtil.sanitizeFolderName(
                    firstNonBlank(rootOverride, yamlBase), yamlBase);
            parseList(list, builder, "");
        } else {
            throw new ScaffoldException("YAML 顶层必须是对象或数组，当前为："
                    + document.getClass().getSimpleName());
        }

        if (builder.entries.isEmpty()) {
            throw new ScaffoldException("YAML 解析成功，但没有发现任何目录或文件条目");
        }

        Path rootDir = parent.resolve(rootName).normalize();
        if (!rootDir.startsWith(parent)) {
            throw new ScaffoldException("根目录名导致路径越界：" + rootName);
        }

        List<ScaffoldEntry> directories = builder.entries.values().stream()
                .filter(entry -> entry.isDirectory())
                .sorted(Comparator.comparingInt(ScaffoldEntry::depth)
                        .thenComparing(ScaffoldEntry::path, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<ScaffoldEntry> files = builder.entries.values().stream()
                .filter(entry -> !entry.isDirectory())
                .sorted(Comparator.comparing(ScaffoldEntry::path, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return new ScaffoldPlan(yaml, parent, rootName, rootDir, directories, files, notes);
    }

    private Object parseYaml(String text, Path yaml) throws ScaffoldException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(50);
        options.setCodePointLimit(20_000_000);
        options.setNestingDepthLimit(100);
        Yaml yamlParser = new Yaml(new SafeConstructor(options));
        try (StringReader reader = new StringReader(text)) {
            return yamlParser.load(reader);
        } catch (MarkedYAMLException ex) {
            String location = "";
            if (ex.getProblemMark() != null) {
                location = "（第 " + (ex.getProblemMark().getLine() + 1)
                        + " 行，第 " + (ex.getProblemMark().getColumn() + 1) + " 列）";
            }
            String problem = ex.getProblem() == null ? ex.getMessage() : ex.getProblem();
            throw new ScaffoldException("YAML 语法错误" + location + "：" + problem, ex);
        } catch (YAMLException ex) {
            throw new ScaffoldException("YAML 解析失败：" + ex.getMessage(), ex);
        }
    }

    private static boolean hasStructuralKeys(Map<String, Object> map) {
        return map.containsKey("structure") || map.containsKey("tree")
                || map.containsKey("directories") || map.containsKey("dirs")
                || map.containsKey("folders") || map.containsKey("files");
    }

    private static void addIgnoredRootKeys(Map<String, Object> map, List<String> notes) {
        for (String key : map.keySet()) {
            if (!Set.of("structure", "tree", "directories", "dirs", "folders", "files",
                    "name", "root", "description", "version", "author").contains(key)) {
                notes.add("已忽略根级字段：" + key + "（未识别的结构字段）");
            }
        }
    }

    private void parseStructure(Object value, PlanBuilder builder, String base)
            throws ScaffoldException {
        if (value instanceof Map<?, ?> map) {
            parseTree(map, builder, base);
        } else if (value instanceof List<?> list) {
            parseList(list, builder, base);
        } else if (value == null) {
            throw new ScaffoldException("structure/tree 不能为空");
        } else {
            throw new ScaffoldException("structure/tree 必须是对象或数组");
        }
    }

    private void parseTree(Map<?, ?> map, PlanBuilder builder, String base)
            throws ScaffoldException {
        for (Map.Entry<?, ?> rawEntry : map.entrySet()) {
            if (rawEntry.getKey() == null) {
                throw new ScaffoldException("目录树中不能有空键");
            }
            String rawKey = String.valueOf(rawEntry.getKey()).trim();
            boolean forceDirectory = rawKey.endsWith("/") || rawKey.endsWith("\\");
            String cleanedKey = forceDirectory ? rawKey.substring(0, rawKey.length() - 1) : rawKey;
            String path = join(base, PathUtil.validateRelativePath(cleanedKey));
            Object value = rawEntry.getValue();

            if (value instanceof Map<?, ?> childMap) {
                builder.addDirectory(path);
                parseTree(childMap, builder, path);
            } else if (value instanceof List<?> list) {
                builder.addDirectory(path);
                parseList(list, builder, path);
            } else if (value == null) {
                if (forceDirectory || !looksLikeFile(lastSegment(path))) {
                    builder.addDirectory(path);
                } else {
                    builder.addFile(path);
                }
            } else {
                if (forceDirectory) {
                    builder.addDirectory(path);
                    builder.note("字段 “" + rawKey + "” 以 / 结尾，标量值已忽略。");
                } else {
                    builder.addFile(path);
                    builder.note("字段 “" + rawKey + "” 的标量值未写入文件内容。");
                }
            }
        }
    }

    private void parseList(List<?> list, PlanBuilder builder, String base)
            throws ScaffoldException {
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                parseTree(map, builder, base);
            } else if (item instanceof List<?> nested) {
                parseList(nested, builder, base);
            } else if (item != null) {
                String raw = String.valueOf(item).trim();
                if (raw.isEmpty()) {
                    continue;
                }
                boolean directory = raw.endsWith("/") || raw.endsWith("\\");
                String cleaned = directory ? raw.substring(0, raw.length() - 1) : raw;
                String path = join(base, PathUtil.validateRelativePath(cleaned));
                if (directory || !looksLikeFile(lastSegment(path))) {
                    builder.addDirectory(path);
                } else {
                    builder.addFile(path);
                }
            }
        }
    }

    private void parseDirectoryGroup(Object group, PlanBuilder builder, String base)
            throws ScaffoldException {
        if (group == null) {
            return;
        }
        if (group instanceof String path) {
            builder.addDirectory(join(base, PathUtil.validateRelativePath(stripTrailingSlash(path))));
        } else if (group instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String path) {
                    builder.addDirectory(join(base, PathUtil.validateRelativePath(
                            stripTrailingSlash(path))));
                } else if (item instanceof Map<?, ?> map) {
                    parseDirectoryTree(map, builder, base);
                } else if (item != null) {
                    builder.addDirectory(join(base, PathUtil.validateRelativePath(
                            stripTrailingSlash(String.valueOf(item)))));
                }
            }
        } else if (group instanceof Map<?, ?> map) {
            parseDirectoryTree(map, builder, base);
        } else {
            throw new ScaffoldException("directories 必须是数组、对象或字符串");
        }
    }

    private void parseDirectoryTree(Map<?, ?> map, PlanBuilder builder, String base)
            throws ScaffoldException {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = stripTrailingSlash(String.valueOf(entry.getKey()).trim());
            String path = join(base, PathUtil.validateRelativePath(key));
            builder.addDirectory(path);
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> child) {
                parseDirectoryTree(child, builder, path);
            } else if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item != null) {
                        builder.addDirectory(join(path, PathUtil.validateRelativePath(
                                stripTrailingSlash(String.valueOf(item)))));
                    }
                }
            }
        }
    }

    private void parseFileGroup(Object group, PlanBuilder builder, String base)
            throws ScaffoldException {
        if (group == null) {
            return;
        }
        if (group instanceof String path) {
            builder.addFile(join(base, PathUtil.validateRelativePath(path)));
        } else if (group instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String path) {
                    builder.addFile(join(base, PathUtil.validateRelativePath(path)));
                } else if (item instanceof Map<?, ?> map) {
                    addFileMap(map, builder, base);
                } else if (item != null) {
                    builder.addFile(join(base, PathUtil.validateRelativePath(
                            String.valueOf(item))));
                }
            }
        } else if (group instanceof Map<?, ?> map) {
            addFileMap(map, builder, base);
        } else {
            throw new ScaffoldException("files 必须是数组、对象或字符串");
        }
    }

    private void addFileMap(Map<?, ?> map, PlanBuilder builder, String base)
            throws ScaffoldException {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String path = join(base, PathUtil.validateRelativePath(
                    String.valueOf(entry.getKey())));
            builder.addFile(path);
            if (entry.getValue() != null) {
                builder.note("files 中 “" + entry.getKey() + "” 的值未写入（仅创建空文件）。");
            }
        }
    }

    private static String join(String base, String path) throws ScaffoldException {
        String cleaned = path.trim().replace('\\', '/');
        if (cleaned.isEmpty()) {
            throw new ScaffoldException("路径不能为空");
        }
        String result = base == null || base.isEmpty() ? cleaned : base + "/" + cleaned;
        if (result.length() > MAX_PATH_LENGTH) {
            throw new ScaffoldException("路径过长：" + result);
        }
        return result;
    }

    private static String lastSegment(String path) {
        int index = path.lastIndexOf('/');
        return index >= 0 ? path.substring(index + 1) : path;
    }

    private static String stripTrailingSlash(String raw) {
        String value = raw == null ? "" : raw.trim();
        while (value.endsWith("/") || value.endsWith("\\")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static boolean looksLikeFile(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (KNOWN_FILE_NAMES.contains(name.toLowerCase(Locale.ROOT))) {
            return true;
        }
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1;
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static Map<String, Object> stringKeyMap(Map<?, ?> map) throws ScaffoldException {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                throw new ScaffoldException("YAML 顶层不能有空键");
            }
            String key = String.valueOf(entry.getKey());
            if (result.containsKey(key)) {
                throw new ScaffoldException("YAML 存在重复字段：" + key);
            }
            result.put(key, entry.getValue());
        }
        return result;
    }

    private static String scalar(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> || value instanceof List<?>) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "angle-project";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public ScaffoldResult create(ScaffoldPlan plan, Consumer<String> progress) {
        List<String> messages = new ArrayList<>();
        int createdDirs = 0;
        int createdFiles = 0;
        int skipped = 0;
        int errors = 0;

        Path root = plan.rootDir();
        Path parent = plan.parentDir();
        try {
            Files.createDirectories(parent);
            if (Files.exists(root, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(root)) {
                errors++;
                addMessage(messages, "根路径已存在且不是目录：" + root);
                progress.accept("[错误] 根路径不是目录：" + root);
                return new ScaffoldResult(root, 0, 0, 0, errors, messages);
            }
            if (Files.isSymbolicLink(root)) {
                errors++;
                addMessage(messages, "根路径是符号链接，为避免写错位置已取消：" + root);
                progress.accept("[错误] 根路径是符号链接：" + root);
                return new ScaffoldResult(root, 0, 0, 0, errors, messages);
            }
            if (!Files.exists(root)) {
                Files.createDirectories(root);
                progress.accept("[目录] " + root);
            } else {
                skipped++;
                addMessage(messages, "跳过已存在的根目录：" + root);
                progress.accept("[跳过] 根目录已存在：" + root);
            }
        } catch (IOException | SecurityException ex) {
            errors++;
            String message = "创建根目录失败：" + ex.getMessage();
            addMessage(messages, message);
            progress.accept("[错误] " + message);
            return new ScaffoldResult(root, 0, 0, 0, errors, messages);
        }

        for (ScaffoldEntry entry : plan.directories()) {
            Path target = root.resolve(entry.path()).normalize();
            if (!target.startsWith(root)) {
                errors++;
                addMessage(messages, "拒绝越界路径：" + entry.path());
                progress.accept("[错误] 拒绝越界路径：" + entry.path());
                continue;
            }
            try {
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                    if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
                        skipped++;
                    } else {
                        errors++;
                        String message = "同名文件已存在，无法创建目录：" + entry.path();
                        addMessage(messages, message);
                        progress.accept("[错误] " + message);
                    }
                } else {
                    Files.createDirectories(target);
                    createdDirs++;
                    progress.accept("[目录] " + entry.path());
                }
            } catch (IOException | SecurityException ex) {
                errors++;
                String message = "创建目录失败 " + entry.path() + "：" + ex.getMessage();
                addMessage(messages, message);
                progress.accept("[错误] " + message);
            }
        }

        for (ScaffoldEntry entry : plan.files()) {
            Path target = root.resolve(entry.path()).normalize();
            if (!target.startsWith(root)) {
                errors++;
                addMessage(messages, "拒绝越界路径：" + entry.path());
                progress.accept("[错误] 拒绝越界路径：" + entry.path());
                continue;
            }
            try {
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                    if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
                        errors++;
                        String message = "同名目录已存在，无法创建文件：" + entry.path();
                        addMessage(messages, message);
                        progress.accept("[错误] " + message);
                    } else {
                        skipped++;
                    }
                    continue;
                }
                Path parentDir = target.getParent();
                if (parentDir != null) {
                    Files.createDirectories(parentDir);
                }
                Files.createFile(target);
                createdFiles++;
                progress.accept("[文件] " + entry.path());
            } catch (FileAlreadyExistsException ex) {
                skipped++;
            } catch (IOException | SecurityException ex) {
                errors++;
                String message = "创建文件失败 " + entry.path() + "：" + ex.getMessage();
                addMessage(messages, message);
                progress.accept("[错误] " + message);
            }
        }

        String summary = "完成：新建目录 " + createdDirs + " 个，空文件 " + createdFiles
                + " 个，跳过 " + skipped + " 项，错误 " + errors + " 项。";
        addMessage(messages, summary);
        progress.accept("[" + (errors == 0 ? "完成" : "结束") + "] " + summary);
        return new ScaffoldResult(root, createdDirs, createdFiles, skipped, errors, messages);
    }

    private static void addMessage(List<String> messages, String message) {
        if (messages.size() < MAX_MESSAGES) {
            messages.add(message);
        } else if (messages.size() == MAX_MESSAGES) {
            messages.add("… 日志过多，其余条目已省略");
        }
    }

    private static final class PlanBuilder {
        private final LinkedHashMap<String, ScaffoldEntry> entries = new LinkedHashMap<>();
        private final List<String> notes;
        private final Set<String> seenNotes = new LinkedHashSet<>();

        private PlanBuilder(List<String> notes) {
            this.notes = notes;
        }

        void addDirectory(String rawPath) throws ScaffoldException {
            String normalized = PathUtil.validateRelativePath(rawPath);
            String[] segments = normalized.split("/");
            StringBuilder current = new StringBuilder();
            for (String segment : segments) {
                if (current.length() > 0) {
                    current.append('/');
                }
                current.append(segment);
                addEntry(current.toString(), ScaffoldEntry.Kind.DIRECTORY);
            }
        }

        void addFile(String rawPath) throws ScaffoldException {
            String normalized = PathUtil.validateRelativePath(rawPath);
            int slash = normalized.lastIndexOf('/');
            if (slash > 0) {
                addDirectory(normalized.substring(0, slash));
            }
            addEntry(normalized, ScaffoldEntry.Kind.FILE);
        }

        private void addEntry(String path, ScaffoldEntry.Kind kind) throws ScaffoldException {
            if (entries.size() >= MAX_ENTRIES) {
                throw new ScaffoldException("YAML 条目超过 " + MAX_ENTRIES + " 个，已停止解析");
            }
            String key = path.toLowerCase(Locale.ROOT);
            ScaffoldEntry existing = entries.get(key);
            if (existing != null) {
                if (existing.kind() != kind) {
                    throw new ScaffoldException("同一路径既被声明为目录又被声明为文件：" + path);
                }
                if (!existing.path().equals(path)) {
                    throw new ScaffoldException("路径大小写冲突（Windows 不区分大小写）："
                            + existing.path() + " / " + path);
                }
                return;
            }
            entries.put(key, new ScaffoldEntry(path, kind));
        }

        void note(String note) {
            if (seenNotes.add(note)) {
                notes.add(note);
            }
        }
    }
}
