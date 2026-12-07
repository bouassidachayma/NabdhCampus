package com.nabdh.client.gui;

import com.nabdh.common.model.Severity;

import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;
import java.awt.Color;
import java.awt.Font;

/** Dark theme. Uses FlatLaf when it is on the classpath, otherwise a dark-tuned Nimbus. */
final class Theme {
    static final Color BG = new Color(0x12161c);
    static final Color PANEL = new Color(0x1a2029);
    static final Color CARD = new Color(0x222a35);
    static final Color BORDER = new Color(0x2f3947);
    static final Color TEXT = new Color(0xe6edf3);
    static final Color MUTED = new Color(0x8b98a9);
    static final Color ACCENT = new Color(0x4da3ff);
    static final Color OK = new Color(0x2ea043);
    static final Color DOWN = new Color(0xf85149);

    private Theme() { }

    /** Colour of a severity; null means "no active incident". */
    static Color of(Severity severity) {
        if (severity == null) {
            return OK;
        }
        switch (severity) {
            case LOW: return new Color(0xe3b341);
            case MEDIUM: return new Color(0xf0883e);
            case HIGH: return new Color(0xf85149);
            default: return new Color(0xd63384);
        }
    }

    static Font font(int style, float size) {
        return new Font("SansSerif", style, Math.round(size));
    }

    static String hex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    static Color blend(Color base, Color over, float amount) {
        float a = Math.max(0f, Math.min(1f, amount));
        return new Color(
                Math.round(base.getRed() * (1 - a) + over.getRed() * a),
                Math.round(base.getGreen() * (1 - a) + over.getGreen() * a),
                Math.round(base.getBlue() * (1 - a) + over.getBlue() * a));
    }

    static void install() {
        try {
            Class<?> flat = Class.forName("com.formdev.flatlaf.FlatDarkLaf");
            flat.getMethod("setup").invoke(null);
            UIManager.put("Component.arc", 10);
            UIManager.put("Button.arc", 10);
            UIManager.put("TextComponent.arc", 8);
            UIManager.put("TabbedPane.selectedBackground", PANEL);
        } catch (Exception | LinkageError e) {
            installNimbusDark();
        }
        UIManager.put("Panel.background", new ColorUIResource(BG));
        UIManager.put("Table.background", new ColorUIResource(PANEL));
        UIManager.put("Table.alternateRowColor", new ColorUIResource(new Color(0x1e2530)));
        UIManager.put("Table.gridColor", new ColorUIResource(BORDER));
        UIManager.put("TableHeader.background", new ColorUIResource(CARD));
        UIManager.put("TableHeader.foreground", new ColorUIResource(TEXT));
        UIManager.put("List.background", new ColorUIResource(PANEL));
        UIManager.put("TextArea.background", new ColorUIResource(PANEL));
        UIManager.put("TextField.background", new ColorUIResource(CARD));
        UIManager.put("ScrollPane.background", new ColorUIResource(PANEL));
    }

    private static void installNimbusDark() {
        try {
            UIManager.put("control", new ColorUIResource(CARD));
            UIManager.put("info", new ColorUIResource(CARD));
            UIManager.put("nimbusBase", new ColorUIResource(new Color(0x2b3544)));
            UIManager.put("nimbusBlueGrey", new ColorUIResource(new Color(0x2f3947)));
            UIManager.put("nimbusLightBackground", new ColorUIResource(PANEL));
            UIManager.put("nimbusSelectionBackground", new ColorUIResource(new Color(0x2a5d9f)));
            UIManager.put("nimbusSelectedText", new ColorUIResource(Color.WHITE));
            UIManager.put("nimbusFocus", new ColorUIResource(ACCENT));
            UIManager.put("nimbusDisabledText", new ColorUIResource(MUTED));
            UIManager.put("text", new ColorUIResource(TEXT));
            UIManager.put("menuText", new ColorUIResource(TEXT));
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
        } catch (Exception ignored) {
            // keep the default look and feel
        }
    }
}
