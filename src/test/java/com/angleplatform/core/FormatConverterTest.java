package com.angleplatform.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormatConverterTest {

    private final FormatConverter converter = new FormatConverter();

    @TempDir
    Path temp;

    @Test
    void convertsTextToMarkdownAndBack() throws Exception {
        String markdown = converter.convertContent("notes.txt", "第一行\n第二行\n", DocFormat.MD);
        assertTrue(markdown.startsWith("# notes"));
        assertTrue(markdown.contains("第一行"));

        String text = converter.convertContent("notes.md",
                "# 标题\n\n这是 **粗体** 和 [链接](https://example.com)。\n", DocFormat.TXT);
        assertTrue(text.contains("标题"));
        assertTrue(text.contains("粗体"));
        assertTrue(text.contains("链接 (https://example.com)"));
        assertFalse(text.contains("**"));
    }

    @Test
    void convertsTextToYamlWithLiteralBlock() throws Exception {
        String yaml = converter.convertContent("readme.txt", "hello\nworld\n", DocFormat.YAML);
        assertTrue(yaml.contains("source: \"readme\""));
        assertTrue(yaml.contains("content: |"));
        assertTrue(yaml.contains("  hello"));
        assertTrue(yaml.contains("  world"));
    }

    @Test
    void convertsYamlToXmlAndBack() throws Exception {
        String yaml = """
                project:
                  "@id": "1"
                  name: Demo
                  module:
                    - core
                    - web
                """;
        String xml = converter.convertContent("project.yaml", yaml, DocFormat.XML);
        assertTrue(xml.contains("<project id=\"1\">"));
        assertTrue(xml.contains("<name>Demo</name>"));
        assertTrue(xml.contains("<module>core</module>"));
        assertTrue(xml.contains("<module>web</module>"));

        String roundTrip = converter.convertContent("project.xml", xml, DocFormat.YAML);
        assertTrue(roundTrip.contains("project:"));
        assertTrue(roundTrip.contains("name: Demo"));
        assertTrue(roundTrip.contains("module:"));
    }

    @Test
    void convertsXmlToReadableText() throws Exception {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <project id="p1">
                  <name>Demo</name>
                  <modules>
                    <module>core</module>
                    <module>web</module>
                  </modules>
                </project>
                """;
        String text = converter.convertContent("project.xml", xml, DocFormat.TXT);
        assertTrue(text.contains("project [@id=\"p1\"]"));
        assertTrue(text.contains("name: Demo"));
        assertTrue(text.contains("modules"));
        assertTrue(text.contains("module: core"));
    }

    @Test
    void rejectsDoctypeAndExternalEntities() throws Exception {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE root [<!ENTITY xxe SYSTEM "file:///c:/windows/win.ini">]>
                <root>&xxe;</root>
                """;
        ConversionException error = assertThrows(ConversionException.class,
                () -> converter.convertContent("evil.xml", xxe, DocFormat.TXT));
        assertTrue(error.getMessage().contains("XML"));
    }

    @Test
    void writesOutputsWithoutOverwritingByDefault() throws Exception {
        Path source = temp.resolve("hello.txt");
        Files.writeString(source, "你好\n");
        ConversionResult first = converter.convert(source, temp, DocFormat.MD, false);
        ConversionResult second = converter.convert(source, temp, DocFormat.MD, false);

        assertTrue(Files.exists(first.target()));
        assertTrue(Files.exists(second.target()));
        assertFalse(first.target().equals(second.target()));
        assertTrue(second.target().getFileName().toString().contains("-2"));
        assertTrue(Files.readString(first.target()).contains("你好"));
    }

    @Test
    void writesYmlExtension() throws Exception {
        Path source = temp.resolve("data.yaml");
        Files.writeString(source, "name: demo\n");
        ConversionResult result = converter.convert(source, temp, DocFormat.YML, false);
        assertTrue(result.target().getFileName().toString().endsWith(".yml"));
        assertTrue(Files.readString(result.target()).contains("name: demo"));
    }

    @Test
    void fallsBackToGb18030ForChineseText() throws Exception {
        Path source = temp.resolve("gbk.txt");
        Files.write(source, "中文内容\n".getBytes(Charset.forName("GB18030")));
        ConversionResult result = converter.convert(source, temp, DocFormat.MD, false);
        String content = Files.readString(result.target(), StandardCharsets.UTF_8);
        assertTrue(content.contains("中文内容"));
        assertTrue(result.sourceEncoding().contains("GB18030"));
    }

    @Test
    void convertsEverySupportedPairWithoutCrashing() throws Exception {
        String[] sourceNames = {"sample.txt", "sample.md", "sample.yaml", "sample.yml", "sample.xml"};
        String[] sourceTexts = {
                "hello\nworld\n",
                "# title\n\n**bold**\n",
                "name: demo\nitems:\n  - a\n  - b\n",
                "name: demo\n",
                "<root id=\"1\"><name>demo</name><item>a</item><item>b</item></root>"
        };
        for (int i = 0; i < sourceNames.length; i++) {
            for (DocFormat target : DocFormat.values()) {
                String output = converter.convertContent(sourceNames[i], sourceTexts[i], target);
                assertFalse(output.isBlank(), sourceNames[i] + " -> " + target);
            }
        }
    }

    @Test
    void rejectsUnsupportedFormat() {
        assertThrows(ConversionException.class,
                () -> converter.convertContent("data.json", "{}", DocFormat.TXT));
    }
}
