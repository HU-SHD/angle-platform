package com.angleplatform.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirectoryScannerTest {

    @TempDir
    Path temp;

    @Test
    void scansIterativelyAndRendersTree() throws IOException {
        Path root = temp.resolve("demo");
        Files.createDirectories(root.resolve("src/main/java/com/example"));
        Files.createDirectories(root.resolve(".hidden"));
        Files.createDirectories(root.resolve("node_modules"));
        Files.writeString(root.resolve("README.md"), "# demo");
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.writeString(root.resolve("src/main/java/com/example/App.java"), "class App {}");
        Files.writeString(root.resolve("node_modules/package.json"), "{}");
        Files.writeString(root.resolve(".hidden/secret.txt"), "secret");
        Files.writeString(root.resolve("build.log"), "log");

        ScanOptions options = new ScanOptions(true, true, false, List.of(), 0);
        ScanResult result = new DirectoryScanner(options).scan(root);

        assertEquals(8, result.directories());
        assertEquals(6, result.files());
        assertFalse(result.root().children().isEmpty());
        String text = DirectoryTreeWriter.render(result, options);
        assertTrue(text.contains("src/"));
        assertTrue(text.contains("└── App.java"));
        assertTrue(text.contains("README.md"));
        assertTrue(text.contains(".hidden/"));
        assertTrue(text.contains("扫描警告") == false);
    }

    @Test
    void excludesBuildCachesAndPatterns() throws IOException {
        Path root = temp.resolve("demo");
        Files.createDirectories(root.resolve("src"));
        Files.createDirectories(root.resolve("node_modules"));
        Files.createDirectories(root.resolve("target"));
        Files.writeString(root.resolve("src/App.java"), "class App {}");
        Files.writeString(root.resolve("app.log"), "log");
        Files.writeString(root.resolve("main.txt"), "text");

        ScanOptions options = new ScanOptions(true, true, true, List.of("*.log"), 0);
        ScanResult result = new DirectoryScanner(options).scan(root);

        assertEquals(2, result.directories()); // 根 + src
        assertEquals(2, result.files());       // App.java + main.txt
        assertEquals(3, result.ignored());     // node_modules + target + app.log
        String text = DirectoryTreeWriter.render(result, options);
        assertFalse(text.contains("├── node_modules"));
        assertFalse(text.contains("├── app.log"));
        assertTrue(text.contains("排除规则"));
    }

    @Test
    void respectsMaxDepth() throws IOException {
        Path root = temp.resolve("deep");
        Files.createDirectories(root.resolve("a/b/c"));
        Files.writeString(root.resolve("a/b/c/file.txt"), "x");
        Files.writeString(root.resolve("a/one.txt"), "1");

        ScanOptions options = new ScanOptions(true, false, false, List.of(), 1);
        ScanResult result = new DirectoryScanner(options).scan(root);
        String text = DirectoryTreeWriter.render(result, options);

        assertEquals(2, result.directories());
        assertEquals(0, result.files());
        assertTrue(text.contains("已达到最大深度"));
        assertFalse(text.contains("b/"));
    }
}
