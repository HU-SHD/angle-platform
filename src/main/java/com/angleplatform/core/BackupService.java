package com.angleplatform.core;

import com.angleplatform.util.FormatUtil;
import com.angleplatform.util.PathUtil;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileStore;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 简易项目备份：生成 ZIP 压缩包或完整副本。
 *
 * <p>不跟随符号链接；支持排除目录/通配符；会在备份根目录写入清单文件，
 * 记录源路径、时间、数量和排除规则，方便以后识别快照。
 */
public final class BackupService {

    private static final int MAX_ENTRIES = 300_000;
    private static final int MAX_WARNINGS = 50;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmmss");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MANIFEST = ".angle-backup-manifest.txt";

    public BackupPlan plan(BackupOptions options) throws IOException, BackupException {
        if (options == null) {
            throw new BackupException("缺少备份参数");
        }
        Path source = requireDirectory(options.source(), "源项目目录");
        Path target = options.target() == null
                ? null : options.target().toAbsolutePath().normalize();
        if (target == null) {
            throw new BackupException("请选择备份目标目录");
        }
        if (Files.exists(target) && !Files.isDirectory(target)) {
            throw new BackupException("备份目标不是目录：" + target);
        }
        Path sourceReal = source.toRealPath();
        Path targetReal = realPathFor(target);
        if (targetReal.equals(sourceReal) || targetReal.startsWith(sourceReal)
                || target.equals(source) || target.startsWith(source)) {
            throw new BackupException("备份目标不能是源项目本身或源项目内部目录");
        }

        LocalDateTime now = LocalDateTime.now();
        String projectName = source.getFileName() == null
                ? "project" : PathUtil.sanitizeFolderName(source.getFileName().toString(), "project");
        String suffix = resolveSuffix(options.suffix(), options.appendTimestamp(), now);
        String backupName = projectName + suffix;
        if (backupName.length() > 120) {
            backupName = backupName.substring(0, 120);
        }
        Path output = options.mode() == BackupMode.ZIP
                ? uniqueFile(target.resolve(backupName + ".zip"))
                : uniqueDirectory(target.resolve(backupName));

        ScanStats stats = scan(source, options);
        List<String> warnings = new ArrayList<>(stats.warnings);
        checkSpace(target, stats.bytes, warnings);
        if (stats.files == 0 && stats.directories == 0) {
            addWarning(warnings, "项目为空，只会生成清单文件。");
        }
        return new BackupPlan(source, target, output, options.mode(), backupName, suffix,
                stats.files, stats.directories, stats.bytes,
                options.excludePatterns(), options.includeHidden(), warnings, now);
    }

    public BackupResult backup(BackupPlan plan, Consumer<BackupProgress> progress)
            throws IOException, BackupException {
        if (plan == null) {
            throw new BackupException("请先预览备份计划");
        }
        long started = System.nanoTime();
        Files.createDirectories(plan.targetDir());
        List<String> warnings = new ArrayList<>(plan.warnings());
        Path output = plan.output();
        if (Files.exists(output)) {
            output = plan.mode() == BackupMode.ZIP
                    ? uniqueFile(output) : uniqueDirectory(output);
            addWarning(warnings, "目标已存在，已自动改用：" + output.getFileName());
        }
        String manifest = buildManifest(plan);
        if (plan.mode() == BackupMode.ZIP) {
            output = writeZip(plan, output, manifest, progress, warnings);
        } else {
            output = writeCopy(plan, output, manifest, progress, warnings);
        }
        long elapsed = (System.nanoTime() - started) / 1_000_000L;
        return new BackupResult(output, plan.mode(), plan.files(), plan.directories(),
                plan.bytes(), elapsed, warnings);
    }

    private ScanStats scan(Path source, BackupOptions options) throws IOException, BackupException {
        ScanStats stats = new ScanStats();
        try {
            Files.walkFileTree(source, EnumSet.noneOf(java.nio.file.FileVisitOption.class),
                    Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                            if (dir.equals(source)) {
                                return FileVisitResult.CONTINUE;
                            }
                            stats.visited++;
                            if (stats.visited > MAX_ENTRIES) {
                                stats.limitExceeded = true;
                                return FileVisitResult.TERMINATE;
                            }
                            if (shouldSkip(dir, source, options, stats.warnings)) {
                                stats.skipped++;
                                return FileVisitResult.SKIP_SUBTREE;
                            }
                            stats.directories++;
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            stats.visited++;
                            if (stats.visited > MAX_ENTRIES) {
                                stats.limitExceeded = true;
                                return FileVisitResult.TERMINATE;
                            }
                            if (attrs.isSymbolicLink()) {
                                stats.skipped++;
                                addWarning(stats.warnings, "跳过符号链接：" + relative(source, file));
                                return FileVisitResult.CONTINUE;
                            }
                            if (shouldSkip(file, source, options, stats.warnings)) {
                                stats.skipped++;
                                return FileVisitResult.CONTINUE;
                            }
                            stats.files++;
                            stats.bytes += Math.max(0L, attrs.size());
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) {
                            stats.skipped++;
                            addWarning(stats.warnings, "无法读取：" + relative(source, file)
                                    + "（" + shortMessage(exc) + "）");
                            return FileVisitResult.CONTINUE;
                        }
                    });
        } catch (IOException ex) {
            throw new BackupException("扫描源项目失败：" + ex.getMessage(), ex);
        }
        if (stats.limitExceeded) {
            throw new BackupException("项目条目超过 " + MAX_ENTRIES
                    + "，请先添加排除规则或缩小备份范围。");
        }
        return stats;
    }

    private Path writeZip(BackupPlan plan, Path output, String manifest,
                          Consumer<BackupProgress> progress, List<String> warnings)
            throws IOException, BackupException {
        Path parent = output.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = Files.createTempFile(parent == null ? Path.of(".") : parent,
                ".angle-backup-", ".zip");
        int[] done = {0};
        try {
            try (ZipOutputStream zip = new ZipOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(temp)), StandardCharsets.UTF_8)) {
                zip.setLevel(Deflater.DEFAULT_COMPRESSION);
                String root = plan.backupName() + "/";
                zip.putNextEntry(new ZipEntry(root));
                zip.closeEntry();
                Path source = plan.source();
                Files.walkFileTree(source, EnumSet.noneOf(java.nio.file.FileVisitOption.class),
                        Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                            @Override
                            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                                    throws IOException {
                                if (dir.equals(source)) {
                                    return FileVisitResult.CONTINUE;
                                }
                                if (shouldSkip(dir, source, plan, warnings)) {
                                    return FileVisitResult.SKIP_SUBTREE;
                                }
                                String name = root + relative(source, dir) + "/";
                                ZipEntry entry = new ZipEntry(name);
                                Long time = modified(dir);
                                if (time != null) {
                                    entry.setTime(time);
                                }
                                zip.putNextEntry(entry);
                                zip.closeEntry();
                                return FileVisitResult.CONTINUE;
                            }

                            @Override
                            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                                    throws IOException {
                                if (attrs.isSymbolicLink()
                                        || shouldSkip(file, source, plan, warnings)) {
                                    return FileVisitResult.CONTINUE;
                                }
                                String name = root + relative(source, file);
                                ZipEntry entry = new ZipEntry(name);
                                Long time = modified(file);
                                if (time != null) {
                                    entry.setTime(time);
                                }
                                zip.putNextEntry(entry);
                                try (InputStream input = Files.newInputStream(file)) {
                                    input.transferTo(zip);
                                }
                                zip.closeEntry();
                                done[0]++;
                                if (progress != null) {
                                    progress.accept(new BackupProgress(done[0], plan.files(), file));
                                }
                                return FileVisitResult.CONTINUE;
                            }

                            @Override
                            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                                addWarning(warnings, "无法读取：" + relative(source, file));
                                return FileVisitResult.CONTINUE;
                            }
                        });
                ZipEntry manifestEntry = new ZipEntry(root + MANIFEST);
                zip.putNextEntry(manifestEntry);
                zip.write(manifest.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            if (Files.exists(output)) {
                throw new BackupException("备份文件已存在：" + output);
            }
            Files.move(temp, output);
            return output;
        } catch (BackupException ex) {
            Files.deleteIfExists(temp);
            throw ex;
        } catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(temp);
            throw new BackupException("创建 ZIP 备份失败：" + shortMessage(ex), ex);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private Path writeCopy(BackupPlan plan, Path output, String manifest,
                           Consumer<BackupProgress> progress, List<String> warnings)
            throws IOException, BackupException {
        Path root = output;
        if (Files.exists(root)) {
            root = uniqueDirectory(root);
        }
        Files.createDirectories(root);
        int[] done = {0};
        try {
            Path source = plan.source();
            Path finalRoot = root;
            Files.walkFileTree(source, EnumSet.noneOf(java.nio.file.FileVisitOption.class),
                    Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                                throws IOException {
                            if (dir.equals(source)) {
                                return FileVisitResult.CONTINUE;
                            }
                            if (shouldSkip(dir, source, plan, warnings)) {
                                return FileVisitResult.SKIP_SUBTREE;
                            }
                            Path destination = finalRoot.resolve(relative(source, dir));
                            Files.createDirectories(destination);
                            copyAttributes(dir, destination);
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                                throws IOException {
                            if (attrs.isSymbolicLink()
                                    || shouldSkip(file, source, plan, warnings)) {
                                return FileVisitResult.CONTINUE;
                            }
                            Path destination = finalRoot.resolve(relative(source, file));
                            Path parent = destination.getParent();
                            if (parent != null) {
                                Files.createDirectories(parent);
                            }
                            try {
                                Files.copy(file, destination, StandardCopyOption.REPLACE_EXISTING,
                                        StandardCopyOption.COPY_ATTRIBUTES);
                            } catch (UnsupportedOperationException ex) {
                                Files.copy(file, destination, StandardCopyOption.REPLACE_EXISTING);
                            }
                            done[0]++;
                            if (progress != null) {
                                progress.accept(new BackupProgress(done[0], plan.files(), file));
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) {
                            addWarning(warnings, "无法读取：" + relative(source, file));
                            return FileVisitResult.CONTINUE;
                        }
                    });
            Files.writeString(root.resolve(MANIFEST), manifest, StandardCharsets.UTF_8);
            return root;
        } catch (IOException | RuntimeException ex) {
            deleteRecursively(root);
            throw new BackupException("复制备份失败：" + shortMessage(ex), ex);
        }
    }

    private boolean shouldSkip(Path path, Path source, BackupOptions options, List<String> warnings) {
        String name = path.getFileName() == null ? path.toString() : path.getFileName().toString();
        if (!options.includeHidden() && (name.startsWith(".") || isHidden(path))) {
            return true;
        }
        String relative = relative(source, path);
        for (String pattern : options.excludePatterns()) {
            if (WildcardMatcher.matches(pattern, name, relative)) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldSkip(Path path, Path source, BackupPlan plan, List<String> warnings) {
        String name = path.getFileName() == null ? path.toString() : path.getFileName().toString();
        if (!plan.includeHidden() && (name.startsWith(".") || isHidden(path))) {
            return true;
        }
        String relative = relative(source, path);
        for (String pattern : plan.excludes()) {
            if (WildcardMatcher.matches(pattern, name, relative)) {
                return true;
            }
        }
        return false;
    }

    private static String buildManifest(BackupPlan plan) {
        StringBuilder out = new StringBuilder();
        out.append("Angle Platform 项目备份\n");
        out.append("版本      : 1.1.0\n");
        out.append("源目录    : ").append(plan.source()).append('\n');
        out.append("创建时间  : ").append(plan.createdAt().format(ISO)).append('\n');
        out.append("备份方式  : ").append(plan.mode().label()).append('\n');
        out.append("备份名称  : ").append(plan.backupName()).append('\n');
        out.append("文件数量  : ").append(plan.files()).append('\n');
        out.append("目录数量  : ").append(plan.directories()).append('\n');
        out.append("原始大小  : ").append(FormatUtil.fileSize(plan.bytes())).append('\n');
        out.append("排除规则  : ").append(plan.excludes().isEmpty()
                ? "无" : String.join(", ", plan.excludes())).append('\n');
        out.append("说明      : 本备份由 Angle Platform 生成，符号链接不会跟随。\n");
        return out.toString();
    }

    private static void checkSpace(Path target, long bytes, List<String> warnings) {
        try {
            Path probe = target;
            while (probe != null && !Files.exists(probe)) {
                probe = probe.getParent();
            }
            if (probe == null) {
                return;
            }
            FileStore store = Files.getFileStore(probe);
            long usable = store.getUsableSpace();
            if (usable > 0 && bytes > usable - 5L * 1024 * 1024) {
                addWarning(warnings, "目标磁盘可用空间约 " + FormatUtil.fileSize(usable)
                        + "，可能不足以容纳 " + FormatUtil.fileSize(bytes) + " 的备份。");
            }
        } catch (IOException | SecurityException ignored) {
            // 空间检查失败不影响备份。
        }
    }

    private static Path requireDirectory(Path path, String label) throws BackupException {
        if (path == null) {
            throw new BackupException("请选择" + label);
        }
        Path absolute = path.toAbsolutePath().normalize();
        if (!Files.exists(absolute)) {
            throw new BackupException(label + "不存在：" + absolute);
        }
        if (!Files.isDirectory(absolute)) {
            throw new BackupException(label + "不是目录：" + absolute);
        }
        return absolute;
    }

    private static Path realPathFor(Path path) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        Path existing = absolute;
        List<Path> missing = new ArrayList<>();
        while (existing != null && !Files.exists(existing)) {
            Path name = existing.getFileName();
            if (name != null) {
                missing.add(0, name);
            }
            existing = existing.getParent();
        }
        if (existing == null) {
            return absolute;
        }
        Path real = existing.toRealPath();
        for (Path part : missing) {
            real = real.resolve(part);
        }
        return real.normalize();
    }

    private static String resolveSuffix(String raw, boolean appendTimestamp, LocalDateTime now) {        String suffix = raw == null ? "" : raw.trim();
        boolean hasDate = suffix.contains("${date}");
        boolean hasTime = suffix.contains("${time}");
        boolean hasDateTime = suffix.contains("${datetime}");
        suffix = suffix.replace("${date}", now.format(DATE))
                .replace("${time}", now.format(TIME))
                .replace("${datetime}", now.format(DATE_TIME));
        if (appendTimestamp && !hasDate && !hasTime && !hasDateTime) {
            suffix += "-" + now.format(DATE_TIME);
        }
        suffix = suffix.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-")
                .replaceAll("[. ]+$", "");
        if (suffix.length() > 80) {
            suffix = suffix.substring(0, 80);
        }
        return suffix;
    }

    private static String relative(Path source, Path path) {
        try {
            return source.relativize(path).toString().replace('\\', '/');
        } catch (IllegalArgumentException ex) {
            return path.getFileName() == null ? path.toString() : path.getFileName().toString();
        }
    }

    private static boolean isHidden(Path path) {
        try {
            return Files.isHidden(path);
        } catch (IOException | SecurityException ex) {
            return false;
        }
    }

    private static Long modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException ex) {
            return null;
        }
    }

    private static void copyAttributes(Path source, Path target) {
        try {
            Files.setLastModifiedTime(target, Files.getLastModifiedTime(source));
        } catch (IOException ignored) {
            // 时间戳不是关键数据。
        }
    }

    private static Path uniqueFile(Path desired) {
        return PathUtil.uniqueFile(desired);
    }

    private static Path uniqueDirectory(Path desired) {
        if (!Files.exists(desired)) {
            return desired;
        }
        String base = desired.getFileName().toString();
        Path parent = desired.getParent();
        for (int i = 2; i < 10_000; i++) {
            Path candidate = parent.resolve(base + "-" + i);
            if (!Files.exists(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("无法生成不重复的目录名：" + desired);
    }

    private static void deleteRecursively(Path root) {
        try {
            if (!Files.exists(root)) {
                return;
            }
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                        throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc)
                        throws IOException {
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
            // 尽量清理失败时的半成品。
        }
    }

    private static String shortMessage(Throwable ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        int newline = message.indexOf('\n');
        return newline > 0 ? message.substring(0, newline) : message;
    }

    private static void addWarning(List<String> warnings, String warning) {
        if (warnings.size() < MAX_WARNINGS) {
            warnings.add(warning);
        } else if (warnings.size() == MAX_WARNINGS) {
            warnings.add("… 其余警告已省略");
        }
    }

    private static final class ScanStats {
        int files;
        int directories;
        long bytes;
        int visited;
        int skipped;
        boolean limitExceeded;
        final List<String> warnings = new ArrayList<>();
    }
}
