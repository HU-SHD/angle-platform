package com.angleplatform.util;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class PathUtil {

    private PathUtil() {
    }

    public static Path uniqueFile(Path desired) {
        if (!Files.exists(desired)) {
            return desired;
        }
        String name = desired.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        Path parent = desired.getParent();
        for (int i = 2; i < 10_000; i++) {
            Path candidate = parent.resolve(base + "-" + i + extension);
            if (!Files.exists(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("无法生成不重复的文件名：" + desired);
    }

    public static void writeUtf8(Path target, String content, boolean overwrite) throws IOException {
        Path parent = target.toAbsolutePath().normalize().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = Files.createTempFile(parent, ".angle-platform-", ".tmp");
        try {
            Files.writeString(temp, content, java.nio.charset.StandardCharsets.UTF_8);
            if (overwrite) {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else {
                try {
                    Files.move(temp, target);
                } catch (FileAlreadyExistsException ex) {
                    throw new IOException("目标文件已存在：" + target, ex);
                }
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * 只允许相对路径；拒绝绝对路径、盘符、.. 以及 Windows 非法字符。
     */
    public static String validateRelativePath(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("路径不能为空");
        }
        String path = raw.trim().replace('\\', '/');
        while (path.startsWith("./")) {
            path = path.substring(2);
        }
        if (path.isEmpty()) {
            throw new IllegalArgumentException("路径不能为空");
        }
        if (path.startsWith("/") || path.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("必须使用相对路径：" + raw);
        }
        String[] segments = path.split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("路径不能包含空段、. 或 ..：" + raw);
            }
            if (segment.indexOf(':') >= 0 || segment.indexOf('\0') >= 0
                    || segment.matches(".*[<>\"|?*].*")) {
                throw new IllegalArgumentException("路径包含 Windows 非法字符：" + segment);
            }
            if (segment.endsWith(".") || segment.endsWith(" ")) {
                throw new IllegalArgumentException("Windows 不允许名称以点或空格结尾：" + segment);
            }
            String base = segment.contains(".") ? segment.substring(0, segment.indexOf('.')) : segment;
            if (base.equalsIgnoreCase("CON") || base.equalsIgnoreCase("PRN")
                    || base.equalsIgnoreCase("AUX") || base.equalsIgnoreCase("NUL")
                    || base.matches("(?i)COM[1-9]") || base.matches("(?i)LPT[1-9]")) {
                throw new IllegalArgumentException("Windows 保留名称不可用：" + segment);
            }
        }
        return String.join("/", segments);
    }

    public static String sanitizeFolderName(String raw, String fallback) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return fallback;
        }
        value = value.replace('/', '-').replace('\\', '-');
        value = value.replaceAll("[<>:\"|?*\\p{Cntrl}]", "-");
        value = value.replaceAll("[. ]+$", "");
        if (value.isEmpty() || value.equals(".") || value.equals("..")) {
            return fallback;
        }
        return value;
    }

    public static boolean hasExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1;
    }

    public static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }
}
