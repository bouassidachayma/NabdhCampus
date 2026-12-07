package com.nabdh.client.gui;

import com.nabdh.common.model.Room;
import com.nabdh.common.model.Severity;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Live map of the campus: one card per room, grouped by building, colour = health. */
final class RadarPanel extends JPanel {

    interface SelectionListener {
        void roomSelected(String roomId);
    }

    private final CampusModel model;
    private final Map<String, RoomCard> cards = new LinkedHashMap<>();
    private SelectionListener listener;
    private String selected;
    private int builtForRooms = -1;
    private double phase;

    RadarPanel(CampusModel model) {
        this.model = model;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(Theme.BG);
        setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        model.addListener(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        });
        new Timer(70, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                phase += 0.16;
                float pulse = (float) ((Math.sin(phase) + 1) / 2);
                for (RoomCard c : cards.values()) {
                    c.setPulse(pulse);
                }
            }
        }).start();
    }

    void setSelectionListener(SelectionListener l) {
        this.listener = l;
    }

    void select(String roomId) {
        selected = roomId;
        refresh();
    }

    private void refresh() {
        List<Room> rooms = model.rooms();
        if (rooms.size() != builtForRooms) {
            rebuild(rooms);
        }
        for (RoomCard c : cards.values()) {
            c.update(model, c.roomId().equals(selected));
        }
    }

    private void rebuild(List<Room> rooms) {
        removeAll();
        cards.clear();
        Map<String, List<Room>> byBuilding = new TreeMap<>();
        for (Room r : rooms) {
            if (!byBuilding.containsKey(r.getBuilding())) {
                byBuilding.put(r.getBuilding(), new ArrayList<Room>());
            }
            byBuilding.get(r.getBuilding()).add(r);
        }
        JPanel columns = new JPanel(new FlowLayout(FlowLayout.LEFT, 28, 0));
        columns.setOpaque(false);
        columns.setAlignmentX(LEFT_ALIGNMENT);
        for (Map.Entry<String, List<Room>> e : byBuilding.entrySet()) {
            JLabel title = new JLabel("BÂTIMENT " + e.getKey());
            title.setFont(Theme.font(java.awt.Font.BOLD, 12));
            title.setForeground(Theme.MUTED);
            title.setBorder(BorderFactory.createEmptyBorder(0, 4, 4, 0));
            JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
            grid.setOpaque(false);
            for (final Room r : e.getValue()) {
                RoomCard card = new RoomCard(r, new Runnable() {
                    @Override
                    public void run() {
                        select(r.getId());
                        if (listener != null) {
                            listener.roomSelected(r.getId());
                        }
                    }
                });
                cards.put(r.getId(), card);
                grid.add(card);
            }
            JPanel column = new JPanel(new BorderLayout());
            column.setOpaque(false);
            column.add(title, BorderLayout.NORTH);
            column.add(grid, BorderLayout.CENTER);
            columns.add(column);
        }
        add(columns);
        add(Box.createVerticalStrut(6));
        add(legend());
        builtForRooms = rooms.size();
        revalidate();
        repaint();
    }

    private JPanel legend() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        p.setOpaque(false);
        p.setAlignmentX(LEFT_ALIGNMENT);
        p.add(dot(null, "Opérationnelle"));
        for (Severity s : Severity.values()) {
            p.add(dot(s, s.getLabel()));
        }
        JLabel hint = new JLabel("   Point en haut à droite d'une carte : équipements UDP (vert = en ligne, rouge = hors ligne)");
        hint.setForeground(Theme.MUTED);
        hint.setFont(Theme.font(java.awt.Font.PLAIN, 11));
        p.add(hint);
        return p;
    }

    private static JLabel dot(final Severity s, String text) {
        JLabel l = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.of(s));
                g.fillOval(0, getHeight() / 2 - 5, 10, 10);
                g.dispose();
                super.paintComponent(g0);
            }
        };
        l.setForeground(Theme.MUTED);
        l.setFont(Theme.font(java.awt.Font.PLAIN, 11));
        l.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 0));
        return l;
    }
}
