package com.angleplatform.util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文本读取工具：识别 BOM / XML 声明编码，UTF-8 失败时回退到 GB18030，
 * 让 Windows 上常见的中文 TXT 也能直接转换。
 */
public final class TextIO {

    public static final long DEFAULT_MAX_BYTES = 20L * 1024 * 1024;
    private static final Pattern XML_ENCODING = Pattern.compile(
            "encoding\\s*=\\s*[\"']([A-Za-z0-9._:-]+)[\"']", Pattern.CASE_INSENSITIVE);

    private TextIO() {
    }

    public record TextFile(String text, Charset charset, String encodingLabel) {
    }

    public static TextFile read(Path path) throws IOException {
        return read(path, DEFAULT_MAX_BYTES);
    }

    public static TextFile read(Path path, long maxBytes) throws IOException {
        long size = Files.size(path);
        if (size > maxBytes) {
            throw new IOException("文件过大（" + FormatUtil.fileSize(size) + "），上限为 "
                    + FormatUtil.fileSize(maxBytes));
        }
        byte[] bytes = Files.readAllBytes(path);
        Decoded decoded = decode(bytes);
        return new TextFile(decoded.text(), decoded.charset(), decoded.label());
    }

    private static Decoded decode(byte[] bytes) throws IOException {
        if (startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
            return new Decoded(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8),
                    StandardCharsets.UTF_8, "UTF-8 BOM");
        }
        if (startsWith(bytes, 0xFF, 0xFE)) {
            return new Decoded(new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE),
                    StandardCharsets.UTF_16LE, "UTF-16 LE");
        }
        if (startsWith(bytes, 0xFE, 0xFF)) {
            return new Decoded(new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE),
                    StandardCharsets.UTF_16BE, "UTF-16 BE");
        }

        Charset declared = declaredXmlCharset(bytes);
        if (declared != null) {
            try {
                return new Decoded(new String(bytes, declared), declared, declared.name());
            } catch (RuntimeException ignored) {
                // 继续尝试 UTF-8 / GB18030。
            }
        }

        try {
            return new Decoded(strictDecode(bytes, StandardCharsets.UTF_8),
                    StandardCharsets.UTF_8, "UTF-8");
        } catch (CharacterCodingException ignored) {
            Charset gb18030 = Charset.forName("GB18030");
            try {
                return new Decoded(strictDecode(bytes, gb18030), gb18030, "GB18030");
            } catch (CharacterCodingException ex) {
                return new Decoded(new String(bytes, StandardCharsets.ISO_8859_1),
                        StandardCharsets.ISO_8859_1, "ISO-8859-1");
            }
        }
    }

    private static Charset declaredXmlCharset(byte[] bytes) {
        int headerLength = Math.min(bytes.length, 512);
        String header = new String(bytes, 0, headerLength, StandardCharsets.ISO_8859_1);
        if (!header.stripLeading().startsWith("<?xml")) {
            return null;
        }
        Matcher matcher = XML_ENCODING.matcher(header);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Charset.forName(matcher.group(1).toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String strictDecode(byte[] bytes, Charset charset) throws CharacterCodingException {
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        CharBuffer buffer = decoder.decode(ByteBuffer.wrap(bytes));
        return buffer.toString();
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((bytes[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private record Decoded(String text, Charset charset, String label) {
    }
}
