package com.nabdh.client.gui;

import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.Severity;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Supplier;

/** Main window of Nabdh Campus. Every tab shows one of the distributed technologies at work. */
final class NabdhFrame extends JFrame implements StatusSink {

    private final ServerConnection connection;
    private final CampusModel model;
    private final JTextField nameField = new JTextField(12);
    private final JLabel statusBar = new JLabel(" ");
    private final StatusChip rmiChip = new StatusChip("RMI + JNDI", Theme.MUTED);
    private final StatusChip jmsChip = new StatusChip("JMS", Theme.MUTED);
    private final StatusChip tcpChip = new StatusChip("TCP + TLS", Theme.MUTED);
    private final StatusChip udpChip = new StatusChip("UDP", Theme.MUTED);
    private final StatusChip incidentChip = new StatusChip("Incidents", Theme.MUTED);
    private final RadarPanel radar;
    private final IncidentPanel incidents;
    private final AlertFeedPanel alerts;
    private final OperatorPanel operator;
    private final DevicesPanel devices;
    private final JTabbedPane tabs = new JTabbedPane();
    private final Timer poller;

    NabdhFrame(ServerConnection connection, String initialName) {
        super("Nabdh Campus - radar de pannes réparti");
        this.connection = connection;
        this.model = new CampusModel(connection);
        nameField.setText(initialName);

        final Supplier<String> userName = new Supplier<String>() {
            @Override
            public String get() {
                String n = nameField.getText().trim();
                return n.isEmpty() ? "etudiant" : n;
            }
        };
        Runnable chipsUpdater = new Runnable() {
            @Override
            public void run() {
                updateChips();
            }
        };

        radar = new RadarPanel(model);
        incidents = new IncidentPanel(connection, model, userName, this);
        alerts = new AlertFeedPanel(userName, chipsUpdater);
        operator = new OperatorPanel(connection, userName, chipsUpdater);
        devices = new DevicesPanel(connection, model, this);
        radar.setSelectionListener(new RadarPanel.SelectionListener() {
            @Override
            public void roomSelected(String roomId) {
                incidents.selectRoom(roomId);
            }
        });

        // --- layout
        getContentPane().setBackground(Theme.BG);
        setLayout(new BorderLayout());
        add(header(), BorderLayout.NORTH);
        tabs.addTab("Tableau de bord", dashboard(userName));
        tabs.addTab("Alertes en direct (JMS)", alerts);
        tabs.addTab("Salle opérateur (TCP + TLS)", operator);
        tabs.addTab("Équipements (UDP)", devices);
        add(tabs, BorderLayout.CENTER);
        statusBar.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
        statusBar.setOpaque(true);
        statusBar.setBackground(Theme.PANEL);
        statusBar.setForeground(Theme.MUTED);
        add(statusBar, BorderLayout.SOUTH);

        model.addListener(chipsUpdater);
        connection.addListener(new ServerConnection.EventListener() {
            @Override
            public void onEvent(final IncidentEvent event) {
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        show("RMI callback · " + event.getMessage(), false);
                        model.refresh();   // live update pushed by the server
                    }
                });
            }
        });
        poller = new Timer(2000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                model.refresh();
            }
        });

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });
        setSize(1320, 880);
        setMinimumSize(new Dimension(1000, 700));
        setLocationRelativeTo(null);
    }

    /** Starts refreshing and subscribes to the JMS alerts. */
    void start() {
        model.refresh();
        poller.start();
        alerts.restart();
        updateChips();
    }

    /** Focuses a room: highlights its card and selects its worst active incident. */
    void selectRoom(String roomId) {
        radar.select(roomId);
        incidents.selectRoom(roomId);
    }

    CampusModel model() { return model; }
    JTabbedPane tabs() { return tabs; }
    AlertFeedPanel alerts() { return alerts; }
    OperatorPanel operator() { return operator; }

    private JPanel header() {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setBackground(Theme.PANEL);
        p.setBorder(BorderFactory.createEmptyBorder(10, 16, 6, 16));

        JPanel titles = new JPanel(new java.awt.GridLayout(2, 1));
        titles.setOpaque(false);
        JLabel title = new JLabel("Nabdh Campus  نبض");
        title.setFont(Theme.font(java.awt.Font.BOLD, 22));
        title.setForeground(Theme.TEXT);
        JLabel subtitle = new JLabel("Le pouls du campus : pannes signalées, regroupées, analysées en direct");
        subtitle.setFont(Theme.font(java.awt.Font.PLAIN, 12));
        subtitle.setForeground(Theme.MUTED);
        titles.add(title);
        titles.add(subtitle);

        JPanel who = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 8));
        who.setOpaque(false);
        JLabel l = new JLabel("Mon nom :");
        l.setForeground(Theme.MUTED);
        who.add(l);
        who.add(nameField);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(titles, BorderLayout.WEST);
        top.add(who, BorderLayout.EAST);

        JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        chips.setOpaque(false);
        chips.add(rmiChip);
        chips.add(jmsChip);
        chips.add(tcpChip);
        chips.add(udpChip);
        chips.add(incidentChip);

        p.add(top, BorderLayout.NORTH);
        p.add(chips, BorderLayout.CENTER);
        return p;
    }

    private JPanel dashboard(final Supplier<String> userName) {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        bar.setBackground(Theme.BG);
        JButton report = new JButton("Signaler un problème");
        JButton simulate = new JButton("Simuler 20 étudiants");
        JButton refresh = new JButton("Actualiser");
        report.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                ReportDialog.show(NabdhFrame.this, connection, model, null, userName.get(), NabdhFrame.this);
            }
        });
        simulate.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                GuiSimulation.wave(connection, 20, model, NabdhFrame.this);
            }
        });
        refresh.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                model.refresh();
            }
        });
        bar.add(report);
        bar.add(simulate);
        bar.add(refresh);

        JScrollPane radarScroll = new JScrollPane(radar);
        radarScroll.setBorder(null);
        radarScroll.getViewport().setBackground(Theme.BG);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, radarScroll, incidents);
        split.setResizeWeight(0.48);
        split.setBorder(null);
        split.setDividerLocation(372);

        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(Theme.BG);
        p.add(bar, BorderLayout.NORTH);
        p.add(split, BorderLayout.CENTER);
        return p;
    }

    private void updateChips() {
        if (model.isOnline()) {
            rmiChip.set("RMI + JNDI · connecté à " + connection.host(), Theme.OK);
        } else {
            rmiChip.set("RMI + JNDI · serveur injoignable", Theme.DOWN);
        }
        if (alerts.isSubscribed()) {
            jmsChip.set("JMS · " + alerts.receivedCount() + " alerte(s) reçue(s)", Theme.OK);
        } else {
            jmsChip.set("JMS · non abonné", Theme.MUTED);
        }
        if (operator.isConnected()) {
            tcpChip.set("TCP · " + operator.securityText(), Theme.OK);
        } else {
            tcpChip.set("TCP + TLS · salle opérateur déconnectée", Theme.MUTED);
        }
        int n = model.devices().size();
        int down = model.devicesDown();
        if (n == 0) {
            udpChip.set("UDP · aucun équipement", Theme.MUTED);
        } else if (down > 0) {
            udpChip.set("UDP · " + down + "/" + n + " hors ligne", Theme.DOWN);
        } else {
            udpChip.set("UDP · " + n + " équipements en ligne", Theme.OK);
        }
        Severity worst = null;
        int active = 0;
        for (Incident i : model.activeIncidents()) {
            active++;
            if (worst == null || i.getSeverity().ordinal() > worst.ordinal()) {
                worst = i.getSeverity();
            }
        }
        incidentChip.set(active == 0 ? "Aucun incident actif" : active + " incident(s) actif(s)", Theme.of(worst));
    }

    @Override
    public void show(String message, boolean error) {
        statusBar.setForeground(error ? Theme.DOWN : Theme.TEXT);
        statusBar.setText(Formats.time(java.time.Instant.now()) + "   " + message);
    }

    void shutdown() {
        poller.stop();
        alerts.shutdown();
        operator.shutdown();
        devices.shutdown();
        connection.close();
        dispose();
        System.exit(0);
    }
}
