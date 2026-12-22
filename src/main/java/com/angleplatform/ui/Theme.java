package com.angleplatform.ui;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.util.HashSet;
import java.util.Set;

public final class Theme {

    public static final Color BG = new Color(0xF4F6FA);
    public static final Color SURFACE = Color.WHITE;
    public static final Color TEXT = new Color(0x111827);
    public static final Color MUTED = new Color(0x6B7280);
    public static final Color FAINT = new Color(0x9CA3AF);
    public static final Color BORDER = new Color(0xE5E7EB);
    public static final Color PRIMARY = new Color(0x4F46E5);
    public static final Color PRIMARY_DARK = new Color(0x4338CA);
    public static final Color PRIMARY_SOFT = new Color(0xEEF2FF);
    public static final Color ACCENT = new Color(0x0EA5E9);
    public static final Color SUCCESS = new Color(0x059669);
    public static final Color SUCCESS_SOFT = new Color(0xECFDF5);
    public static final Color WARNING = new Color(0xB45309);
    public static final Color WARNING_SOFT = new Color(0xFFFBEB);
    public static final Color DANGER = new Color(0xDC2626);
    public static final Color DANGER_SOFT = new Color(0xFEF2F2);
    public static final Color LOG_BG = new Color(0xF8FAFC);
    public static final Color HOVER = new Color(0xF3F4F6);

    private static final String FONT_FAMILY = resolveFontFamily();
    private static final String MONO_FAMILY = resolveMonoFamily();

    private Theme() {
    }

    public static void install() {
        FlatLightLaf.setup();
        UIManager.put("defaultFont", new Font(FONT_FAMILY, Font.PLAIN, 13));
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.innerFocusWidth", 1);
        UIManager.put("Component.arc", 12);
        UIManager.put("Component.borderColor", BORDER);
        UIManager.put("Component.focusColor", PRIMARY);
        UIManager.put("Component.disabledBorderColor", new Color(0xE5E7EB));
        UIManager.put("Button.arc", 10);
        UIManager.put("Button.margin", new Insets(8, 16, 8, 16));
        UIManager.put("Button.focusedBackground", PRIMARY_DARK);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("TextComponent.selectionBackground", new Color(0xC7D2FE));
        UIManager.put("CheckBox.arc", 5);
        UIManager.put("CheckBox.icon.style", "filled");
        UIManager.put("ProgressBar.arc", 999);
        UIManager.put("ProgressBar.height", 6);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("Tree.rowHeight", 28);
        UIManager.put("Tree.selectionBackground", PRIMARY_SOFT);
        UIManager.put("Tree.selectionForeground", TEXT);
        UIManager.put("Tree.selectionInactiveBackground", PRIMARY_SOFT);
        UIManager.put("Tree.expandedIcon", UiKit.icon("chevronDown", FAINT, 10));
        UIManager.put("Tree.collapsedIcon", UiKit.icon("chevronRight", FAINT, 10));
        UIManager.put("List.selectionBackground", PRIMARY_SOFT);
        UIManager.put("List.selectionForeground", TEXT);
        UIManager.put("Panel.background", BG);
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("ToolTip.background", new Color(0x111827));
        UIManager.put("ToolTip.foreground", Color.WHITE);
        UIManager.put("ToolTip.font", new Font(FONT_FAMILY, Font.PLAIN, 12));
        UIManager.put("Table.showHorizontalLines", false);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("SplitPane.dividerSize", 10);
        UIManager.put("SplitPane.background", BG);
    }

    public static Font font(int style, int size) {
        return new Font(FONT_FAMILY, style, size);
    }

    public static Font mono(int style, int size) {
        return new Font(MONO_FAMILY, style, size);
    }

    public static String fontFamily() {
        return FONT_FAMILY;
    }

    private static String resolveFontFamily() {
        Set<String> available = new HashSet<>(Set.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String candidate : new String[]{
                "Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC",
                "Noto Sans CJK SC", "Source Han Sans SC", "Segoe UI", "Dialog"}) {
            if (available.contains(candidate)) {
                return candidate;
            }
        }
        return "SansSerif";
    }

    private static String resolveMonoFamily() {
        Set<String> available = new HashSet<>(Set.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String candidate : new String[]{
                "JetBrains Mono", "Cascadia Mono", "Consolas", "Microsoft YaHei UI",
                "Monospaced"}) {
            if (available.contains(candidate)) {
                return candidate;
            }
        }
        return "Monospaced";
    }
}
