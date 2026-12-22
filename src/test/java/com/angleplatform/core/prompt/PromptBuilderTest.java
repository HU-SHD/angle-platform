package com.angleplatform.core.prompt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptBuilderTest {

    @TempDir
    Path temp;

    private final PromptBuilder builder = new PromptBuilder();

    @Test
    void buildsProjectOverviewPromptFromReadmeAndDirectory() throws Exception {
        Path project = temp.resolve("demo");
        Files.createDirectories(project.resolve("src/main/java/com/example"));
        Files.writeString(project.resolve("README.md"),
                "# Demo\n\n这是一个带 Spring Boot 的示例项目。\n");
        Files.writeString(project.resolve("pom.xml"), """
                <project>
                  <properties><java.version>17</java.version></properties>
                  <dependencies>
                    <dependency><artifactId>spring-boot-starter-web</artifactId></dependency>
                    <dependency><artifactId>mybatis-spring-boot-starter</artifactId></dependency>
                  </dependencies>
                </project>
                """);
        Files.writeString(project.resolve("src/main/java/com/example/App.java"), "class App {}");

        ProjectPrompt prompt = builder.build(new PromptOptions(project.resolve("README.md"), project,
                PromptStyle.PROJECT_OVERVIEW, "请特别关注模块边界。"));

        assertTrue(prompt.text().contains("这是一个带 Spring Boot 的示例项目"));
        assertTrue(prompt.text().contains("App.java"));
        assertTrue(prompt.text().contains("Spring Boot"));
        assertTrue(prompt.text().contains("MyBatis"));
        assertTrue(prompt.text().contains("项目解读"));
        assertTrue(prompt.text().contains("请特别关注模块边界"));
        assertTrue(prompt.text().contains("不要编造"));
        assertTrue(prompt.text().contains("需查看源码确认"));
        assertTrue(prompt.treeLines() > 0);
    }

    @Test
    void supportsOnboardingAndTruncatesLongReadme() throws Exception {
        Path project = temp.resolve("large");
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("README.md"), "A".repeat(13_000));
        Files.writeString(project.resolve("src/Main.java"), "class Main {}");

        ProjectPrompt prompt = builder.build(new PromptOptions(project.resolve("README.md"), project,
                PromptStyle.ONBOARDING, ""));

        assertTrue(prompt.readmeTruncated());
        assertTrue(prompt.text().contains("README 已截断"));
        assertTrue(prompt.text().contains("3 天新人上手计划"));
        assertTrue(prompt.treeLines() >= 1);
    }
}
