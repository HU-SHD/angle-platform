package com.angleplatform.core;

import com.angleplatform.util.PathUtil;
import com.angleplatform.util.TextIO;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TXT / Markdown / YAML / YML / XML 之间的“粗略转换”。
 *
 * <p>设计目标是把常见结构快速变成可读、可继续编辑的文本，而不是做无损格式往返。
 * YAML 与 XML 使用安全的解析器；文本编码优先 UTF-8，必要时回退 GB18030。
 */
public final class FormatConverter {

    private static final int PREVIEW_LIMIT = 80_000;
    private static final long MAX_XML_CHARS = 10_000_000L;

    public ConversionResult convert(Path source, Path outputDir, DocFormat target, boolean overwrite)
            throws IOException, ConversionException {
        if (source == null) {
            throw new ConversionException("请选择源文件");
        }
        if (target == null) {
            throw new ConversionException("请选择目标格式");
        }
        Path sourceAbs = source.toAbsolutePath().normalize();
        if (!Files.isRegularFile(sourceAbs)) {
            throw new ConversionException("源文件不存在或不是普通文件：" + sourceAbs);
        }
        DocFormat sourceFormat = DocFormat.fromPath(sourceAbs)
                .orElseThrow(() -> new ConversionException(
                        "不支持的源格式，仅支持 txt / md / yaml / yml / xml：" + sourceAbs.getFileName()));
        Path outDir = outputDir == null
                ? sourceAbs.getParent()
                : outputDir.toAbsolutePath().normalize();
        if (outDir == null) {
            throw new ConversionException("无法确定输出目录");
        }
        if (Files.exists(outDir) && !Files.isDirectory(outDir)) {
            throw new ConversionException("输出路径不是目录：" + outDir);
        }
        Files.createDirectories(outDir);

        TextIO.TextFile textFile = TextIO.read(sourceAbs);
        String fileName = sourceAbs.getFileName().toString();
        String converted = convertContent(fileName, textFile.text(), target);

        String base = stripExtension(fileName);
        if (base.isBlank()) {
            base = "converted";
        }
        Path targetPath = outDir.resolve(base + "." + target.extension()).normalize();
        if (targetPath.equals(sourceAbs)) {
            targetPath = outDir.resolve(base + "-converted." + target.extension()).normalize();
        }
        if (!overwrite && Files.exists(targetPath)) {
            targetPath = PathUtil.uniqueFile(targetPath);
        }
        if (Files.exists(targetPath) && Files.isDirectory(targetPath)) {
            throw new ConversionException("目标位置是目录：" + targetPath);
        }
        PathUtil.writeUtf8(targetPath, converted, overwrite);

        String preview = converted.length() <= PREVIEW_LIMIT
                ? converted
                : converted.substring(0, PREVIEW_LIMIT) + "\n…（预览已截断）";
        return new ConversionResult(sourceAbs, targetPath, sourceFormat, target,
                textFile.encodingLabel(), converted.getBytes(StandardCharsets.UTF_8).length, preview);
    }

    /**
     * 不落盘的转换，供测试和界面内部复用。
     */
    public String convertContent(String sourceName, String sourceText, DocFormat target)
            throws ConversionException {
        if (sourceName == null || sourceName.isBlank()) {
            throw new ConversionException("缺少源文件名，无法判断格式");
        }
        if (sourceText == null) {
            sourceText = "";
        }
        if (target == null) {
            throw new ConversionException("请选择目标格式");
        }
        DocFormat source = DocFormat.fromPath(Path.of(sourceName))
                .orElseThrow(() -> new ConversionException(
                        "不支持的源格式，仅支持 txt / md / yaml / yml / xml：" + sourceName));
        String normalized = normalizeNewlines(sourceText);
        ParsedDocument parsed = parseDocument(source, normalized);
        String baseName = stripExtension(sourceName);
        String result = switch (target.contentType()) {
            case TXT -> toText(parsed, source, baseName);
            case MD -> toMarkdown(parsed, source, baseName);
            case YAML -> toYaml(parsed, source, baseName);
            case XML -> toXml(parsed, source, baseName);
            default -> throw new ConversionException("不支持的目标格式：" + target);
        };
        return withTrailingNewline(normalizeNewlines(result));
    }

    private ParsedDocument parseDocument(DocFormat source, String text) throws ConversionException {
        if (source.contentType() == DocFormat.TXT || source.contentType() == DocFormat.MD) {
            return new ParsedDocument(text, null, null);
        }
        if (source.isYaml()) {
            return new ParsedDocument(text, parseYaml(text), null);
        }
        return new ParsedDocument(text, null, parseXml(text));
    }

    private Object parseYaml(String text) throws ConversionException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(100);
        options.setCodePointLimit(20_000_000);
        options.setNestingDepthLimit(100);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (StringReader reader = new StringReader(text)) {
            return yaml.load(reader);
        } catch (MarkedYAMLException ex) {
            String location = ex.getProblemMark() == null ? ""
                    : "（第 " + (ex.getProblemMark().getLine() + 1) + " 行）";
            throw new ConversionException("YAML 解析失败" + location + "："
                    + (ex.getProblem() == null ? ex.getMessage() : ex.getProblem()), ex);
        } catch (YAMLException ex) {
            throw new ConversionException("YAML 解析失败：" + ex.getMessage(), ex);
        }
    }

    private Document parseXml(String text) throws ConversionException {
        if (text.length() > MAX_XML_CHARS) {
            throw new ConversionException("XML 文本过大，无法解析");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            try {
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            } catch (IllegalArgumentException ignored) {
                // 旧解析器可能不支持该属性；上面的 disallow-doctype / 外部实体开关仍然生效。
            }
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override
                public void error(SAXParseException ex) throws SAXException {
                    throw ex;
                }

                @Override
                public void fatalError(SAXParseException ex) throws SAXException {
                    throw ex;
                }
            });
            Document document = builder.parse(new InputSource(new StringReader(text)));
            if (document.getDocumentElement() == null) {
                throw new ConversionException("XML 没有根元素");
            }
            return document;
        } catch (SAXParseException ex) {
            throw new ConversionException("XML 解析失败（第 " + ex.getLineNumber()
                    + " 行，第 " + ex.getColumnNumber() + " 列）：" + ex.getMessage(), ex);
        } catch (SAXException | IOException ex) {
            throw new ConversionException("XML 解析失败：" + ex.getMessage(), ex);
        } catch (ParserConfigurationException ex) {
            throw new ConversionException("当前 Java 运行环境不支持安全 XML 解析：" + ex.getMessage(), ex);
        }
    }

    private String toText(ParsedDocument parsed, DocFormat source, String baseName) {
        if (source.contentType() == DocFormat.TXT) {
            return parsed.raw();
        }
        if (source.contentType() == DocFormat.MD) {
            return stripMarkdown(parsed.raw());
        }
        if (source.isYaml()) {
            return renderYamlAsText(parsed.yaml());
        }
        return renderXmlAsText(parsed.xml());
    }

    private String toMarkdown(ParsedDocument parsed, DocFormat source, String baseName)
            throws ConversionException {
        String title = "# " + (baseName.isBlank() ? "转换结果" : baseName) + "\n\n";
        if (source.contentType() == DocFormat.MD) {
            return parsed.raw();
        }
        if (source.contentType() == DocFormat.TXT) {
            return title + parsed.raw();
        }
        String language = source.isYaml() ? "yaml" : "xml";
        String body = source.isYaml() ? dumpYaml(parsed.yaml()) : prettyXml(parsed.xml());
        return title + "> 由 Angle Platform 从 " + source.label() + " 粗略转换。\n\n"
                + fencedCode(body, language);
    }

    private String toYaml(ParsedDocument parsed, DocFormat source, String baseName)
            throws ConversionException {
        if (source.contentType() == DocFormat.TXT || source.contentType() == DocFormat.MD) {
            return textToYaml(baseName, source, parsed.raw());
        }
        if (source.isYaml()) {
            return dumpYaml(parsed.yaml());
        }
        return xmlToYaml(parsed.xml());
    }

    private String toXml(ParsedDocument parsed, DocFormat source, String baseName)
            throws ConversionException {
        if (source.isXml()) {
            return prettyXml(parsed.xml());
        }
        if (source.isYaml()) {
            return yamlToXml(parsed.yaml(), baseName);
        }
        return textToXml(baseName, source, parsed.raw());
    }

    private String textToYaml(String baseName, DocFormat source, String text) {
        String normalized = normalizeNewlines(text);
        StringBuilder out = new StringBuilder(normalized.length() + 256);
        out.append("source: ").append(quoteYaml(baseName)).append('\n');
        out.append("source_format: ").append(quoteYaml(source.extension().toUpperCase())).append('\n');
        out.append("converted_by: \"Angle Platform\"\n");
        if (normalized.isEmpty()) {
            out.append("content: \"\"\n");
            return out.toString();
        }
        boolean endsWithNewline = normalized.endsWith("\n");
        String body = endsWithNewline ? normalized.substring(0, normalized.length() - 1) : normalized;
        out.append("content: ").append(endsWithNewline ? "|" : "|-").append('\n');
        for (String line : body.split("\n", -1)) {
            out.append("  ").append(line).append('\n');
        }
        return out.toString();
    }

    private String textToXml(String baseName, DocFormat source, String text)
            throws ConversionException {
        try {
            Document document = newDocument();
            Element root = document.createElement("document");
            root.setAttribute("format", source.extension().toLowerCase());
            root.setAttribute("source", baseName);
            Element content = document.createElement("content");
            appendCData(content, text);
            root.appendChild(content);
            document.appendChild(root);
            return prettyXml(document);
        } catch (ConversionException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new ConversionException("文本转 XML 失败：" + ex.getMessage(), ex);
        }
    }

    private String yamlToXml(Object value, String baseName) throws ConversionException {
        try {
            Document document = newDocument();
            Element root;
            if (value instanceof Map<?, ?> map && map.size() == 1) {
                Map.Entry<?, ?> only = map.entrySet().iterator().next();
                String name = sanitizeXmlName(String.valueOf(only.getKey()));
                root = document.createElement(name);
                if (!name.equals(String.valueOf(only.getKey()))) {
                    root.setAttribute("key", String.valueOf(only.getKey()));
                }
                appendValue(document, root, only.getValue());
            } else {
                root = document.createElement("root");
                if (baseName != null && !baseName.isBlank()) {
                    root.setAttribute("source", baseName);
                }
                appendValue(document, root, value);
            }
            document.appendChild(root);
            return prettyXml(document);
        } catch (RuntimeException ex) {
            throw new ConversionException("YAML 转 XML 失败：" + ex.getMessage(), ex);
        }
    }

    private String xmlToYaml(Document document) throws ConversionException {
        Element root = document.getDocumentElement();
        if (root == null) {
            throw new ConversionException("XML 没有根元素");
        }
        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put(root.getTagName(), elementToYaml(root));
        return dumpYaml(wrapper);
    }

    private Object elementToYaml(Element element) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        NamedNodeMap attrs = element.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node attr = attrs.item(i);
            attributes.put("@" + attr.getNodeName(), attr.getNodeValue());
        }

        Map<String, List<Element>> children = new LinkedHashMap<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element child) {
                children.computeIfAbsent(child.getTagName(), key -> new ArrayList<>()).add(child);
            }
        }

        String text = directText(element);
        if (attributes.isEmpty() && children.isEmpty()) {
            return text;
        }

        Map<String, Object> result = new LinkedHashMap<>(attributes);
        for (Map.Entry<String, List<Element>> entry : children.entrySet()) {
            List<Element> values = entry.getValue();
            if (values.size() == 1) {
                result.put(entry.getKey(), elementToYaml(values.get(0)));
            } else {
                List<Object> list = new ArrayList<>(values.size());
                for (Element child : values) {
                    list.add(elementToYaml(child));
                }
                result.put(entry.getKey(), list);
            }
        }
        if (!text.isBlank()) {
            result.put("#text", text);
        }
        return result;
    }

    private void appendValue(Document document, Element element, Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object childValue = entry.getValue();
                if (key.startsWith("@")) {
                    if (isScalar(childValue)) {
                        element.setAttribute(sanitizeXmlName(key.substring(1)),
                                childValue == null ? "" : String.valueOf(childValue));
                    }
                } else if (key.equals("#text") || key.equals("$text")) {
                    if (childValue != null) {
                        element.appendChild(document.createTextNode(String.valueOf(childValue)));
                    }
                } else {
                    appendMapEntry(document, element, key, childValue);
                }
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                Element child = document.createElement("item");
                appendValue(document, child, item);
                element.appendChild(child);
            }
        } else if (value != null) {
            element.appendChild(document.createTextNode(String.valueOf(value)));
        }
    }

    private void appendMapEntry(Document document, Element parent, String key, Object value) {
        String name = sanitizeXmlName(key);
        if (value instanceof List<?> list) {
            for (Object item : list) {
                Element child = document.createElement(name);
                if (!name.equals(key)) {
                    child.setAttribute("key", key);
                }
                appendValue(document, child, item);
                parent.appendChild(child);
            }
            return;
        }
        Element child = document.createElement(name);
        if (!name.equals(key)) {
            child.setAttribute("key", key);
        }
        appendValue(document, child, value);
        parent.appendChild(child);
    }

    private String renderYamlAsText(Object root) {
        StringBuilder out = new StringBuilder();
        out.append("YAML 结构视图\n");
        out.append("=".repeat(40)).append("\n");
        if (root instanceof Map<?, ?> map) {
            appendYamlMap(out, map, 0);
        } else if (root instanceof List<?> list) {
            appendYamlList(out, list, 0);
        } else {
            out.append(root == null ? "null" : String.valueOf(root)).append('\n');
        }
        return out.toString();
    }

    private void appendYamlMap(StringBuilder out, Map<?, ?> map, int indent) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            Object value = entry.getValue();
            indent(out, indent);
            if (value instanceof Map<?, ?> childMap) {
                out.append(key).append(":\n");
                appendYamlMap(out, childMap, indent + 2);
            } else if (value instanceof List<?> list) {
                out.append(key).append(":\n");
                appendYamlList(out, list, indent + 2);
            } else {
                out.append(key).append(": ").append(scalarText(value)).append('\n');
            }
        }
    }

    private void appendYamlList(StringBuilder out, List<?> list, int indent) {
        for (Object item : list) {
            indent(out, indent);
            if (item instanceof Map<?, ?> map) {
                out.append("-\n");
                appendYamlMap(out, map, indent + 2);
            } else if (item instanceof List<?> nested) {
                out.append("-\n");
                appendYamlList(out, nested, indent + 2);
            } else {
                out.append("- ").append(scalarText(item)).append('\n');
            }
        }
    }

    private String renderXmlAsText(Document document) {
        StringBuilder out = new StringBuilder();
        out.append("XML 结构视图\n");
        out.append("=".repeat(40)).append("\n");
        appendXmlElement(out, document.getDocumentElement(), 0);
        return out.toString();
    }

    private void appendXmlElement(StringBuilder out, Element element, int indent) {
        indent(out, indent);
        out.append(element.getTagName());
        NamedNodeMap attrs = element.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node attr = attrs.item(i);
            out.append(" [@").append(attr.getNodeName()).append("=\"")
                    .append(attr.getNodeValue()).append("\"]");
        }
        List<Element> children = childElements(element);
        String text = directText(element);
        if (children.isEmpty()) {
            if (!text.isEmpty()) {
                out.append(": ").append(text);
            }
            out.append('\n');
            return;
        }
        out.append('\n');
        for (Element child : children) {
            appendXmlElement(out, child, indent + 2);
        }
        if (!text.isEmpty()) {
            indent(out, indent + 2);
            out.append("#text: ").append(text).append('\n');
        }
    }

    private String stripMarkdown(String markdown) {
        StringBuilder out = new StringBuilder(markdown.length());
        boolean inFence = false;
        for (String rawLine : normalizeNewlines(markdown).split("\n", -1)) {
            String line = rawLine;
            String trimmed = line.trim();
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inFence = !inFence;
                continue;
            }
            if (!inFence) {
                line = line.replaceFirst("^\\s{0,3}#{1,6}\\s+", "");
                line = line.replaceFirst("^\\s{0,3}>\\s?", "");
                line = line.replaceAll("!\\[([^\\]]*)]\\(([^)]+)\\)", "[图片: $1]");
                line = line.replaceAll("\\[([^\\]]+)]\\(([^)]+)\\)", "$1 ($2)");
                line = line.replaceAll("`([^`]+)`", "$1");
                line = line.replaceAll("(\\*\\*|__)(.*?)\\1", "$2");
                line = line.replaceAll("(\\*|_)(.*?)\\1", "$2");
                line = line.replaceAll("~~(.*?)~~", "$1");
                line = line.replaceAll("<[^>]+>", "");
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }

    private String fencedCode(String content, String language) {
        String fence = "```";
        while (content.contains(fence)) {
            fence += "`";
        }
        return fence + language + "\n" + withTrailingNewline(content) + fence + "\n";
    }

    private String dumpYaml(Object value) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(true);
        options.setIndent(2);
        options.setIndicatorIndent(0);
        options.setWidth(120);
        options.setSplitLines(false);
        options.setAllowUnicode(true);
        Yaml yaml = new Yaml(options);
        String dumped = yaml.dump(value);
        return dumped == null || dumped.isBlank() ? "null\n" : dumped;
    }

    private Document newDocument() throws ConversionException {
        try {
            return DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
        } catch (ParserConfigurationException ex) {
            throw new ConversionException("无法创建 XML 文档：" + ex.getMessage(), ex);
        }
    }

    private String prettyXml(Document document) throws ConversionException {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            try {
                transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            } catch (IllegalArgumentException ignored) {
                // 某些实现不支持缩进宽度，使用默认值。
            }
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return withTrailingNewline(writer.toString());
        } catch (TransformerException | IllegalArgumentException ex) {
            throw new ConversionException("XML 序列化失败：" + ex.getMessage(), ex);
        }
    }

    private void appendCData(Element parent, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Document document = parent.getOwnerDocument();
        int start = 0;
        while (true) {
            int index = text.indexOf("]]>", start);
            if (index < 0) {
                parent.appendChild(document.createCDATASection(text.substring(start)));
                return;
            }
            parent.appendChild(document.createCDATASection(text.substring(start, index)));
            parent.appendChild(document.createTextNode("]]>"));
            start = index + 3;
        }
    }

    private static boolean isScalar(Object value) {
        return !(value instanceof Map<?, ?>) && !(value instanceof List<?>);
    }

    private static List<Element> childElements(Element element) {
        List<Element> elements = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element child) {
                elements.add(child);
            }
        }
        return elements;
    }

    private static String directText(Element element) {
        StringBuilder text = new StringBuilder();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
                text.append(node.getNodeValue());
            }
        }
        return text.toString().trim();
    }

    private static String sanitizeXmlName(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return "item";
        }
        StringBuilder out = new StringBuilder(value.length() + 1);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean valid = i == 0
                    ? (Character.isLetter(c) || c == '_')
                    : (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.');
            out.append(valid ? c : '_');
        }
        if (out.length() == 0 || !(Character.isLetter(out.charAt(0)) || out.charAt(0) == '_')) {
            out.insert(0, '_');
        }
        return out.toString();
    }

    private static String quoteYaml(String value) {
        if (value == null) {
            return "\"\"";
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    private static String scalarText(Object value) {
        if (value == null) {
            return "null";
        }
        return String.valueOf(value).replace("\r", "").replace("\n", "\\n");
    }

    private static void indent(StringBuilder out, int spaces) {
        out.append(" ".repeat(Math.max(0, spaces)));
    }

    private static String normalizeNewlines(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String withTrailingNewline(String text) {
        return text.endsWith("\n") ? text : text + "\n";
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private record ParsedDocument(String raw, Object yaml, Document xml) {
    }
}
