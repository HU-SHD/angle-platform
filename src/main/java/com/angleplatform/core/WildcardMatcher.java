package com.angleplatform.core;

/**
 * 将目录排除规则中的 * ? 转换为不区分大小写的通配匹配器。
 */
public final class WildcardMatcher {

    private WildcardMatcher() {
    }

    public static boolean matches(String pattern, String fileName, String relativePath) {        if (pattern == null || pattern.isBlank()) {
            return false;
        }
        String regex = toRegex(pattern.trim());
        String normalizedPath = relativePath.replace('\\', '/');
        return fileName.matches(regex) || normalizedPath.matches(regex);
    }

    private static String toRegex(String glob) {
        StringBuilder regex = new StringBuilder("(?i)^");
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*' -> {
                    if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                        i++;
                        if (i + 1 < glob.length()
                                && (glob.charAt(i + 1) == '/' || glob.charAt(i + 1) == '\\')) {
                            regex.append("(?:.*[/\\\\])?");
                            i++;
                        } else {
                            regex.append(".*");
                        }
                    } else {
                        regex.append("[^/\\\\]*");
                    }
                }
                case '?' -> regex.append("[^/\\\\]");
                case '\\', '/', '.' -> regex.append('\\').append(c == '\\' ? '/' : c);
                default -> {
                    if ("+()^$|{}[]".indexOf(c) >= 0) {
                        regex.append('\\');
                    }
                    regex.append(c);
                }
            }
        }
        return regex.append('$').toString();
    }
}
