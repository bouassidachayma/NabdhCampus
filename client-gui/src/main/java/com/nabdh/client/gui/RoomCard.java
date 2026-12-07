package com.nabdh.client.gui;

import com.nabdh.common.model.Incident;
import com.nabdh.common.model.Room;
import com.nabdh.common.model.Severity;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/** One room of the campus radar: its colour tells how healthy the room is. */
final class RoomCard extends JComponent {
    private final Room room;
    private Severity severity;          // null = no active incident
    private int reports;
    private String problem = "";
    private int devices;
    private boolean deviceDown;
    private boolean selected;
    private boolean hover;
    private float pulse;

    RoomCard(Room room, final Runnable onClick) {
        this.room = room;
        setPreferredSize(new Dimension(176, 122));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText(room.getId() + " - bâtiment " + room.getBuilding() + ", étage " + room.getFloor()
                + ", " + room.getCapacity() + " places. Équipements : " + room.getEquipment());
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                onClick.run();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                hover = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = false;
                repaint();
            }
        });
    }

    String roomId() { return room.getId(); }
    boolean hasIncident() { return severity != null; }

    void update(CampusModel model, boolean isSelected) {
        List<Incident> active = model.activeFor(room.getId());
        severity = model.worstSeverity(room.getId());
        reports = 0;
        problem = "";
        for (Incident i : active) {
            reports += i.getReportCount();
        }
        if (!active.isEmpty()) {
            problem = active.get(0).getCategory().getLabel() + (active.size() > 1 ? " +" + (active.size() - 1) : "");
        }
        devices = model.devicesIn(room.getId());
        deviceDown = model.hasDeviceDown(room.getId());
        selected = isSelected;
        repaint();
    }

    void setPulse(float pulse) {
        this.pulse = pulse;
        if (severity != null) {
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth() - 6;
        int h = getHeight() - 6;
        g.translate(3, 3);
        Color accent = Theme.of(severity);
        RoundRectangle2D shape = new RoundRectangle2D.Float(0, 0, w, h, 20, 20);

        g.setColor(Theme.blend(Theme.CARD, accent, severity == null ? 0.10f : 0.30f + 0.10f * pulse));
        g.fill(shape);

        if (severity != null) {   // pulsing glow, the "nabdh" of the campus
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), (int) (60 + 120 * pulse)));
            g.setStroke(new BasicStroke(5f));
            g.draw(new RoundRectangle2D.Float(-1, -1, w + 2, h + 2, 22, 22));
        }
        g.setColor(selected ? Theme.ACCENT : (hover ? Theme.MUTED : accent));
        g.setStroke(new BasicStroke(selected ? 3f : 2f));
        g.draw(shape);

        g.setFont(Theme.font(java.awt.Font.BOLD, 19));
        g.setColor(Theme.TEXT);
        g.drawString(room.getId(), 14, 30);

        g.setFont(Theme.font(java.awt.Font.PLAIN, 12));
        g.setColor(Theme.MUTED);
        g.drawString("Étage " + room.getFloor() + "  ·  " + room.getCapacity() + " places", 14, 50);

        g.setFont(Theme.font(java.awt.Font.BOLD, 13));
        g.setColor(accent);
        if (severity == null) {
            g.drawString("Opérationnelle", 14, 78);
        } else {
            g.drawString(problem, 14, 78);
            g.setFont(Theme.font(java.awt.Font.PLAIN, 12));
            g.setColor(Theme.TEXT);
            g.drawString(severity.getLabel() + " · " + reports + " signalement" + (reports > 1 ? "s" : ""), 14, 96);
        }

        if (devices > 0) {   // device badge (UDP heartbeats)
            String text = devices + " équip.";
            g.setFont(Theme.font(java.awt.Font.PLAIN, 11));
            FontMetrics fm = g.getFontMetrics();
            int tw = fm.stringWidth(text);
            g.setColor(deviceDown ? Theme.DOWN : Theme.OK);
            g.fillOval(w - tw - 28, 21, 9, 9);
            g.setColor(deviceDown ? Theme.DOWN : Theme.MUTED);
            g.drawString(text, w - tw - 14, 30);
        }
        g.dispose();
    }
}
