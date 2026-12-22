package com.angleplatform.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlScaffolderTest {

    @TempDir
    Path temp;

    private final YamlScaffolder scaffolder = new YamlScaffolder();

    @Test
    void createsCanonicalTree() throws Exception {
        Path yaml = temp.resolve("project.yaml");
        Files.writeString(yaml, """
                demo-project:
                  pom.xml:
                  README.md:
                  src:
                    main:
                      java:
                        com/example/App.java:
                      resources:
                        application.yml:
                    test:
                      java:
                """);

        ScaffoldPlan plan = scaffolder.load(yaml, temp, "");
        assertEquals("demo-project", plan.rootName());
        assertEquals(8, plan.directoryCount());
        assertEquals(4, plan.fileCount());
        assertTrue(plan.preview().children().stream()
                .anyMatch(node -> node.name().equals("src")));

        ScaffoldResult result = scaffolder.create(plan, line -> { });
        assertTrue(result.isSuccess());
        assertEquals(4, result.createdFiles());
        assertTrue(Files.isDirectory(temp.resolve("demo-project/src/main/java/com/example")));
        assertTrue(Files.isRegularFile(temp.resolve("demo-project/src/main/resources/application.yml")));
        assertEquals(0, Files.size(temp.resolve("demo-project/pom.xml")));
    }

    @Test
    void createsFromExplicitDirectoriesAndFiles() throws Exception {
        Path yaml = temp.resolve("structure.yaml");
        Files.writeString(yaml, """
                name: sample
                root: sample-app
                directories:
                  - src/main/java/
                  - docs
                files:
                  - pom.xml
                  - src/main/resources/application.yml
                """);

        ScaffoldPlan plan = scaffolder.load(yaml, temp, "");
        assertEquals("sample-app", plan.rootName());
        assertTrue(plan.directories().stream()
                .anyMatch(entry -> entry.path().equals("src/main/resources")));

        ScaffoldResult result = scaffolder.create(plan, line -> { });
        assertTrue(result.isSuccess());
        assertTrue(Files.isDirectory(temp.resolve("sample-app/docs")));
        assertTrue(Files.isRegularFile(temp.resolve("sample-app/pom.xml")));
        assertTrue(Files.isRegularFile(temp.resolve("sample-app/src/main/resources/application.yml")));
    }

    @Test
    void overrideRootAndSkipExistingWithoutOverwriting() throws Exception {
        Path yaml = temp.resolve("flat.yaml");
        Files.writeString(yaml, """
                directories:
                  - src
                files:
                  - README.md
                """);
        Path existingRoot = temp.resolve("custom-root");
        Files.createDirectories(existingRoot);
        Path readme = existingRoot.resolve("README.md");
        Files.writeString(readme, "keep me");

        ScaffoldPlan plan = scaffolder.load(yaml, temp, "custom-root");
        ScaffoldResult result = scaffolder.create(plan, line -> { });

        assertEquals("custom-root", plan.rootName());
        assertEquals(2, result.skipped()); // 根目录 + 已存在的 README.md
        assertEquals("keep me", Files.readString(readme));
    }

    @Test
    void treatsRootMetadataAsMetadataInTreeForm() throws Exception {
        Path yaml = temp.resolve("meta-tree.yaml");
        Files.writeString(yaml, """
                name: demo
                root: demo-app
                src:
                  main:
                    java:
                """);
        ScaffoldPlan plan = scaffolder.load(yaml, temp, "");
        assertEquals("demo-app", plan.rootName());
        assertEquals(3, plan.directoryCount());
        assertTrue(plan.files().isEmpty());
        assertTrue(plan.directories().stream().noneMatch(entry ->
                entry.path().equals("name") || entry.path().equals("root")));
    }

    @Test
    void rejectsPathTraversal() throws IOException {
        Path yaml = temp.resolve("bad.yaml");
        Files.writeString(yaml, """
                files:
                  - ../evil.txt
                """);
        ScaffoldException error = assertThrows(ScaffoldException.class,
                () -> scaffolder.load(yaml, temp, "safe"));
        assertTrue(error.getMessage().contains(".."));
        assertFalse(Files.exists(temp.getParent().resolve("evil.txt")));
    }

    @Test
    void rejectsConflictingFileAndDirectory() throws IOException {
        Path yaml = temp.resolve("conflict.yaml");
        Files.writeString(yaml, """
                directories:
                  - config
                files:
                  - config
                """);
        assertThrows(ScaffoldException.class, () -> scaffolder.load(yaml, temp, "conflict"));
    }

    @Test
    void reportsYamlSyntaxErrors() throws IOException {
        Path yaml = temp.resolve("broken.yaml");
        Files.writeString(yaml, "src: [unclosed");
        ScaffoldException error = assertThrows(ScaffoldException.class,
                () -> scaffolder.load(yaml, temp, "broken"));
        assertTrue(error.getMessage().contains("YAML"));
    }
}
