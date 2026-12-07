package com.nabdh.client.gui;

import com.nabdh.client.udp.FleetSimulator;
import com.nabdh.client.udp.HeartbeatSender;
import com.nabdh.common.model.DeviceStatus;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;

/**
 * Devices seen through UDP heartbeats. The built-in simulator can start a small fleet of devices and
 * cut one of them: after 3 missed heartbeats the server opens an incident by itself.
 */
final class DevicesPanel extends JPanel {
    private static final String[] COLUMNS = {"Équipement", "Salle", "Type", "État", "Dernier signal", "Période"};

    private final ServerConnection connection;
    private final CampusModel model;
    private final StatusSink status;
    private final List<DeviceStatus> rows = new ArrayList<>();
    private final AbstractTableModel tableModel;
    private final JTable table;
    private final JLabel summary = new JLabel(" ");
    private final JButton startButton = new JButton("Démarrer le parc simulé");
    private final JButton stopButton = new JButton("Arrêter le parc");
    private final JButton failButton = new JButton("Simuler une panne");
    private final JButton restoreButton = new JButton("Rétablir");
    private List<HeartbeatSender> fleet;

    DevicesPanel(ServerConnection connection, CampusModel model, StatusSink status) {
        this.connection = connection;
        this.model = model;
        this.status = status;
        setLayout(new BorderLayout());
        setBackground(Theme.BG);

        tableModel = new AbstractTableModel() {
            @Override
            public int getRowCount() { return rows.size(); }

            @Override
            public int getColumnCount() { return COLUMNS.length; }

            @Override
            public String getColumnName(int c) { return COLUMNS[c]; }

            @Override
            public Object getValueAt(int r, int c) {
                DeviceStatus d = rows.get(r);
                switch (c) {
                    case 0: return d.getDeviceId();
                    case 1: return d.getRoomId();
                    case 2: return d.getCategory().getLabel();
                    case 3: return d.isUp() ? "● EN LIGNE" : "● HORS LIGNE";
                    case 4: return Formats.time(d.getLastSeen());
                    default: return d.getIntervalMs() + " ms";
                }
            }
        };
        table = new JTable(tableModel);
        table.setRowHeight(28);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, focus, r, c);
                setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                if (!sel) {
                    setForeground(Theme.TEXT);
                    if (c == 3) {
                        setForeground(rows.get(r).isUp() ? Theme.OK : Theme.DOWN);
                    }
                }
                setFont(Theme.font(c == 3 ? java.awt.Font.BOLD : java.awt.Font.PLAIN, 13));
                return this;
            }
        });

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        bar.setBackground(Theme.PANEL);
        summary.setForeground(Theme.MUTED);
        bar.add(startButton);
        bar.add(stopButton);
        bar.add(failButton);
        bar.add(restoreButton);
        bar.add(summary);
        startButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                startFleet();
            }
        });
        stopButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                stopFleet();
            }
        });
        failButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                toggleSelected(false);
            }
        });
        restoreButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                toggleSelected(true);
            }
        });
        JLabel help = new JLabel("<html>Les équipements envoient un datagramme UDP par seconde. Sélectionnez-en un puis « Simuler une panne » : "
                + "après <b>3 battements manqués</b> le serveur ouvre un incident tout seul.</html>");
        help.setForeground(Theme.MUTED);
        help.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        add(bar, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(help, BorderLayout.SOUTH);
        model.addListener(new Runnable() {
            @Override
            public void run() {
                reload();
            }
        });
    }

    private void reload() {
        String selectedId = null;
        int sel = table.getSelectedRow();
        if (sel >= 0 && sel < rows.size()) {
            selectedId = rows.get(sel).getDeviceId();
        }
        rows.clear();
        rows.addAll(model.devices());
        tableModel.fireTableDataChanged();
        for (int r = 0; r < rows.size(); r++) {
            if (rows.get(r).getDeviceId().equals(selectedId)) {
                table.setRowSelectionInterval(r, r);
            }
        }
        int down = model.devicesDown();
        summary.setText(rows.size() + " équipement(s) · " + down + " hors ligne");
        summary.setForeground(down > 0 ? Theme.DOWN : Theme.MUTED);
    }

    private void startFleet() {
        try {
            if (fleet == null) {
                fleet = FleetSimulator.defaultFleet(connection.host(), Integer.getInteger("nabdh.udpPort", 9876), 1000);
            }
            for (HeartbeatSender s : fleet) {
                s.start();
            }
            status.show("Parc simulé démarré : " + fleet.size() + " équipements envoient un battement par seconde en UDP.", false);
            model.refresh();
        } catch (SocketException e) {
            status.show("Impossible de démarrer le simulateur : " + e.getMessage(), true);
        }
    }

    private void stopFleet() {
        if (fleet != null) {
            for (HeartbeatSender s : fleet) {
                s.stop();
            }
            status.show("Parc simulé arrêté : tous les équipements vont être déclarés hors ligne dans 3 s.", false);
        }
    }

    private void toggleSelected(boolean start) {
        int r = table.getSelectedRow();
        if (r < 0) {
            status.show("Sélectionnez d'abord un équipement dans le tableau.", true);
            return;
        }
        String id = rows.get(r).getDeviceId();
        if (fleet != null) {
            for (HeartbeatSender s : fleet) {
                if (s.getDeviceId().equals(id)) {
                    try {
                        if (start) {
                            s.start();
                            status.show(id + " rétabli : il recommence à émettre.", false);
                        } else {
                            s.stop();
                            status.show(id + " en panne simulée : incident automatique dans ~3 s.", false);
                        }
                    } catch (SocketException e) {
                        status.show(e.getMessage(), true);
                    }
                    return;
                }
            }
        }
        status.show("« " + id + " » n'est pas piloté par ce simulateur (démarrez d'abord le parc simulé).", true);
    }

    void shutdown() {
        stopFleetQuietly();
    }

    private void stopFleetQuietly() {
        if (fleet != null) {
            for (HeartbeatSender s : fleet) {
                s.stop();
            }
        }
    }
}
