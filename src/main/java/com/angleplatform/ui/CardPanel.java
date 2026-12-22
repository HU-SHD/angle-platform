package com.angleplatform.ui;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 带圆角、细边框和轻微投影的白色卡片。
 */
public class CardPanel extends JPanel {

    private final int arc;

    public CardPanel() {
        this(18);
    }

    public CardPanel(int arc) {
        this.arc = arc;
        setOpaque(false);
        setBackground(Theme.SURFACE);
        setBorder(new javax.swing.border.EmptyBorder(20, 22, 20, 22));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();
            g.setColor(new Color(15, 23, 42, 10));
            g.fillRoundRect(1, 3, width - 2, height - 4, arc, arc);
            g.setColor(new Color(15, 23, 42, 8));
            g.fillRoundRect(1, 2, width - 2, height - 3, arc, arc);
            g.setColor(getBackground());
            g.fillRoundRect(0, 0, width - 2, height - 3, arc, arc);
            g.setColor(Theme.BORDER);
            g.drawRoundRect(0, 0, width - 3, height - 4, arc, arc);
        } finally {
            g.dispose();
        }
        super.paintComponent(graphics);
    }
}
