package com.angleplatform.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupServiceTest {

    @TempDir
    Path temp;

    private final BackupService service = new BackupService();
    private final List<String> excludes = List.of(".git", "target", "node_modules", "*.log");

    private Path createProject() throws IOException {
        Path project = temp.resolve("demo-project");
        Files.createDirectories(project.resolve("src/main"));
        Files.createDirectories(project.resolve("docs/empty"));
        Files.createDirectories(project.resolve("target"));
        Files.createDirectories(project.resolve("node_modules"));
        Files.createDirectories(project.resolve(".git"));
        Files.writeString(project.resolve("README.md"), "# demo");
        Files.writeString(project.resolve(".gitignore"), "target/");
        Files.writeString(project.resolve("src/main/App.java"), "class App {}");
        Files.writeString(project.resolve("target/ignored.txt"), "ignored");
        Files.writeString(project.resolve("node_modules/package.json"), "{}");
        Files.writeString(project.resolve("debug.log"), "ignored");
        Files.writeString(project.resolve(".git/config"), "git");
        return project;
    }

    private BackupOptions options(Path source, BackupMode mode, String suffix) {
        return new BackupOptions(source, temp.resolve("backups"), suffix, false, mode,
                excludes, true);
    }

    @Test
    void copiesProjectWithManifestAndExclusions() throws Exception {
        Path project = createProject();
        BackupPlan plan = service.plan(options(project, BackupMode.COPY, "-backup"));
        assertEquals("demo-project-backup", plan.backupName());
        assertEquals(3, plan.files()); // README, .gitignore, App.java
        assertEquals(4, plan.directories());

        BackupResult result = service.backup(plan, progress -> { });
        assertTrue(Files.isDirectory(result.output()));
        assertTrue(Files.isRegularFile(result.output().resolve("src/main/App.java")));
        assertTrue(Files.isDirectory(result.output().resolve("docs/empty")));
        assertFalse(Files.exists(result.output().resolve("target/ignored.txt")));
        assertFalse(Files.exists(result.output().resolve("node_modules/package.json")));
        assertFalse(Files.exists(result.output().resolve("debug.log")));
        assertTrue(Files.isRegularFile(result.output().resolve(".angle-backup-manifest.txt")));
        String manifest = Files.readString(result.output().resolve(".angle-backup-manifest.txt"));
        assertTrue(manifest.contains(project.toString()));
        assertEquals("ignored", Files.readString(project.resolve("target/ignored.txt")));
    }

    @Test
    void createsZipWithRootFolderAndManifest() throws Exception {
        Path project = createProject();
        BackupPlan plan = service.plan(options(project, BackupMode.ZIP, "-zip"));
        BackupResult result = service.backup(plan, progress -> { });
        assertTrue(Files.isRegularFile(result.output()));
        List<String> entries = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(result.output()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.add(entry.getName());
            }
        }
        assertTrue(entries.contains("demo-project-zip/src/main/App.java"));
        assertTrue(entries.contains("demo-project-zip/.angle-backup-manifest.txt"));
        assertTrue(entries.contains("demo-project-zip/docs/empty/"));
        assertFalse(entries.contains("demo-project-zip/target/ignored.txt"));
    }

    @Test
    void resolvesTimestampTokensAndAvoidsExistingNames() throws Exception {
        Path project = createProject();
        Path backups = temp.resolve("backups");
        Files.createDirectories(backups);
        Files.writeString(backups.resolve("demo-project-b-1.zip"), "old");
        BackupOptions options = new BackupOptions(project, backups, "-b-${date}", true,
                BackupMode.ZIP, excludes, true);
        BackupPlan plan = service.plan(options);
        LocalDateTime now = LocalDateTime.now();
        assertTrue(plan.backupName().contains(now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"))));
        BackupResult first = service.backup(plan, progress -> { });
        assertTrue(Files.isRegularFile(first.output()));

        BackupPlan secondPlan = service.plan(options);
        BackupResult second = service.backup(secondPlan, progress -> { });
        assertNotEquals(first.output(), second.output());
    }

    @Test
    void rejectsTargetInsideSource() throws Exception {
        Path project = createProject();
        BackupOptions options = new BackupOptions(project, project.resolve("backup"), "-x",
                false, BackupMode.COPY, excludes, true);
        BackupException error = assertThrows(BackupException.class, () -> service.plan(options));
        assertTrue(error.getMessage().contains("源项目"));
    }
}
