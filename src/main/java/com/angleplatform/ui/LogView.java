package com.angleplatform.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 带时间戳和颜色区分的运行日志。
 */
public final class LogView extends JPanel {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_CHARS = 240_000;

    private final JTextPane textPane = new JTextPane();
    private final SimpleAttributeSet timeStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet infoStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet successStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet warningStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet errorStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet mutedStyle = new SimpleAttributeSet();
    private boolean placeholderShowing = true;

    public LogView(String title) {
        super(new BorderLayout(0, 10));
        setOpaque(false);

        JPanel header = UiKit.transparent();
        header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
        header.add(UiKit.sectionTitle(title));
        header.add(Box.createHorizontalGlue());
        JButton clear = UiKit.ghostButton("清空");
        clear.addActionListener(e -> clear());
        header.add(clear);
        add(header, BorderLayout.NORTH);

        configureStyles();
        textPane.setEditable(false);
        textPane.setFont(Theme.font(Font.PLAIN, 12));
        textPane.setBackground(Theme.LOG_BG);
        textPane.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JScrollPane scroll = UiKit.scroll(textPane, Theme.LOG_BG);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        add(scroll, BorderLayout.CENTER);
        showPlaceholder("等待操作…");
    }

    private void configureStyles() {
        StyleConstants.setFontFamily(timeStyle, Theme.fontFamily());
        StyleConstants.setFontSize(timeStyle, 11);
        StyleConstants.setForeground(timeStyle, Theme.FAINT);

        StyleConstants.setFontFamily(infoStyle, Theme.fontFamily());
        StyleConstants.setFontSize(infoStyle, 12);
        StyleConstants.setForeground(infoStyle, Theme.TEXT);

        StyleConstants.setFontFamily(successStyle, Theme.fontFamily());
        StyleConstants.setFontSize(successStyle, 12);
        StyleConstants.setForeground(successStyle, Theme.SUCCESS);
        StyleConstants.setBold(successStyle, true);

        StyleConstants.setFontFamily(warningStyle, Theme.fontFamily());
        StyleConstants.setFontSize(warningStyle, 12);
        StyleConstants.setForeground(warningStyle, Theme.WARNING);

        StyleConstants.setFontFamily(errorStyle, Theme.fontFamily());
        StyleConstants.setFontSize(errorStyle, 12);
        StyleConstants.setForeground(errorStyle, Theme.DANGER);

        StyleConstants.setFontFamily(mutedStyle, Theme.fontFamily());
        StyleConstants.setFontSize(mutedStyle, 12);
        StyleConstants.setForeground(mutedStyle, Theme.MUTED);
        StyleConstants.setItalic(mutedStyle, true);
    }

    public void clear() {
        textPane.setText("");
        placeholderShowing = true;
        showPlaceholder("等待操作…");
    }

    public void showPlaceholder(String text) {
        StyledDocument document = textPane.getStyledDocument();
        try {
            document.insertString(document.getLength(), text + "\n", mutedStyle);
            placeholderShowing = true;
        } catch (BadLocationException ignored) {
            // 不会发生在文档末尾。
        }
    }

    public void info(String message) {
        append(message, infoStyle, null);
    }

    public void success(String message) {
        append(message, successStyle, null);
    }

    public void warning(String message) {
        append(message, warningStyle, null);
    }

    public void error(String message) {
        append(message, errorStyle, "[错误] ");
    }

    private void append(String message, SimpleAttributeSet style, String prefix) {
        Runnable task = () -> {
            if (placeholderShowing) {
                textPane.setText("");
                placeholderShowing = false;
            }
            StyledDocument document = textPane.getStyledDocument();
            try {
                document.insertString(document.getLength(),
                        LocalTime.now().format(TIME) + "  ", timeStyle);
                if (prefix != null) {
                    document.insertString(document.getLength(), prefix, errorStyle);
                }
                document.insertString(document.getLength(),
                        message == null ? "" : message, style);
                document.insertString(document.getLength(), "\n", infoStyle);
                trimIfNeeded();
            } catch (BadLocationException ignored) {
                // 不会发生在文档末尾。
            }
            textPane.setCaretPosition(document.getLength());
        };
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }

    private void trimIfNeeded() throws BadLocationException {
        StyledDocument document = textPane.getStyledDocument();
        if (document.getLength() > MAX_CHARS) {
            int remove = document.getLength() - MAX_CHARS + 10_000;
            document.remove(0, remove);
            document.insertString(0, "… 更早的日志已清理 …\n", mutedStyle);
        }
    }
}
