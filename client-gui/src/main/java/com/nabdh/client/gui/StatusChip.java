package com.nabdh.client.gui;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** Small pill showing the state of one technology (coloured dot + text). */
final class StatusChip extends JComponent {
    private String text = "";
    private Color color = Theme.MUTED;

    StatusChip(String text, Color color) {
        set(text, color);
    }

    void set(String newText, Color newColor) {
        this.text = newText;
        this.color = newColor;
        FontMetrics fm = getFontMetrics(Theme.font(java.awt.Font.BOLD, 12));
        setPreferredSize(new Dimension(fm.stringWidth(newText) + 36, 28));
        revalidate();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Theme.blend(Theme.CARD, color, 0.16f));
        g.fillRoundRect(0, 2, getWidth() - 1, getHeight() - 5, 24, 24);
        g.setColor(Theme.blend(Theme.BORDER, color, 0.55f));
        g.drawRoundRect(0, 2, getWidth() - 1, getHeight() - 5, 24, 24);
        g.setColor(color);
        g.fillOval(10, getHeight() / 2 - 4, 8, 8);
        g.setFont(Theme.font(java.awt.Font.BOLD, 12));
        g.setColor(Theme.TEXT);
        g.drawString(text, 24, getHeight() / 2 + 4);
        g.dispose();
    }
}
