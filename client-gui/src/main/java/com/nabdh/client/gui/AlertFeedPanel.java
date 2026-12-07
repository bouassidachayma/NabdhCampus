package com.nabdh.client.gui;

import com.nabdh.client.jms.Alert;
import com.nabdh.client.jms.AlertFilter;
import com.nabdh.client.jms.JmsAlertSubscriber;
import com.nabdh.common.model.Severity;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.function.Supplier;

/**
 * Live alert feed received through JMS: durable subscription + message selector chosen by the user.
 * Close the window, generate incidents, reopen it with the same name: the missed alerts are delivered.
 */
final class AlertFeedPanel extends JPanel {
    private static final int MAX_ALERTS = 300;

    private final Supplier<String> userName;
    private final Runnable onStateChange;
    private final DefaultListModel<Alert> alerts = new DefaultListModel<>();
    private final JComboBox<String> building = new JComboBox<>(new String[]{"Tous les bâtiments", "A", "B", "C"});
    private final JComboBox<String> severity = new JComboBox<>(new String[]{"Toutes sévérités", "Moyenne et plus", "Élevée et plus", "Critique"});
    private final JLabel state = new JLabel("Non abonné");
    private final JLabel selectorLabel = new JLabel(" ");
    /** Everything received so far, newest first. The list on screen shows the part matching the current filter. */
    private final java.util.List<Alert> history = new java.util.ArrayList<>();
    private String activeBuilding;   // null = all buildings
    private Severity activeMin;      // null = all severities
    private JmsAlertSubscriber subscriber;
    private boolean subscribed;
    private int received;

    AlertFeedPanel(Supplier<String> userName, Runnable onStateChange) {
        this.userName = userName;
        this.onStateChange = onStateChange;
        setLayout(new BorderLayout());
        setBackground(Theme.BG);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        bar.setBackground(Theme.PANEL);
        JLabel f = new JLabel("FILTRE JMS (sélecteur) :");
        f.setForeground(Theme.MUTED);
        f.setFont(Theme.font(java.awt.Font.BOLD, 12));
        JButton apply = new JButton("Appliquer le filtre");
        apply.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                restart();
            }
        });
        JButton clear = new JButton("Effacer la liste");
        clear.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                history.clear();
                alerts.clear();
            }
        });
        bar.add(f);
        bar.add(building);
        bar.add(severity);
        bar.add(apply);
        bar.add(clear);
        bar.add(state);

        selectorLabel.setForeground(Theme.MUTED);
        selectorLabel.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
        selectorLabel.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));

        JList<Alert> list = new JList<>(alerts);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean sel, boolean focus) {
                JLabel c = (JLabel) super.getListCellRendererComponent(l, value, index, sel, focus);
                Alert a = (Alert) value;
                c.setText(Formats.time(a.getAt()) + "   " + label(a) + "   " + a.getText() + "   (bât. " + a.getBuilding() + ")");
                c.setForeground(sel ? Color.WHITE : Theme.of(a.getSeverity()));
                c.setFont(Theme.font(java.awt.Font.PLAIN, 13));
                c.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
                return c;
            }
        });
        list.setBackground(Theme.PANEL);

        JPanel top = new JPanel(new BorderLayout());
        top.add(bar, BorderLayout.NORTH);
        top.add(selectorLabel, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(list), BorderLayout.CENTER);
    }

    private static String label(Alert a) {
        switch (a.getType()) {
            case CREATED: return "NOUVEAU   ";
            case UPDATED: return "MISE À JOUR";
            case ESCALATED: return "AGGRAVÉ    ";
            case ASSIGNED: return "PRIS EN CHARGE";
            default: return "RÉSOLU     ";
        }
    }

    private boolean matches(Alert a) {
        return (activeBuilding == null || activeBuilding.equals(a.getBuilding()))
                && (activeMin == null || a.getSeverity().ordinal() >= activeMin.ordinal());
    }

    /** Rebuilds the visible list from the history, keeping only alerts that match the current filter. */
    private void refilter() {
        alerts.clear();
        for (Alert a : history) {
            if (matches(a)) {
                alerts.addElement(a);
            }
        }
    }

    boolean isSubscribed() { return subscribed; }
    int receivedCount() { return received; }

    /** (Re)creates the durable subscription with the selector currently chosen. */
    void restart() {
        final String clientId = "gui-" + userName.get().replaceAll("[^A-Za-z0-9]", "");
        String b = building.getSelectedIndex() == 0 ? null : (String) building.getSelectedItem();
        Severity min = null;
        switch (severity.getSelectedIndex()) {
            case 1: min = Severity.MEDIUM; break;
            case 2: min = Severity.HIGH; break;
            case 3: min = Severity.CRITICAL; break;
            default: break;
        }
        final String selector = AlertFilter.selector(b, min);
        activeBuilding = b;
        activeMin = min;
        refilter();   // the alerts already on screen must obey the new filter too
        state.setText("Connexion...");
        state.setForeground(Theme.MUTED);
        final JmsAlertSubscriber old = subscriber;
        Async.background(new Runnable() {
            @Override
            public void run() {
                if (old != null) {
                    old.close();   // keeps the durable subscription, frees the client id
                }
                final JmsAlertSubscriber fresh = new JmsAlertSubscriber(clientId, selector, new JmsAlertSubscriber.AlertListener() {
                    @Override
                    public void onAlert(final Alert alert) {
                        SwingUtilities.invokeLater(new Runnable() {
                            @Override
                            public void run() {
                                history.add(0, alert);
                                if (history.size() > MAX_ALERTS) {
                                    history.remove(history.size() - 1);
                                }
                                if (matches(alert)) {
                                    alerts.add(0, alert);
                                    if (alerts.size() > MAX_ALERTS) {
                                        alerts.remove(alerts.size() - 1);
                                    }
                                }
                                received++;
                                onStateChange.run();
                            }
                        });
                    }
                });
                String error = null;
                try {
                    fresh.start();
                } catch (Exception e) {
                    error = Async.describe(e);
                }
                final String err = error;
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        if (err == null) {
                            subscriber = fresh;
                            subscribed = true;
                            state.setText("● abonné (durable) : " + clientId);
                            state.setForeground(Theme.OK);
                            selectorLabel.setText("selector = " + (selector == null ? "(aucun : toutes les alertes)" : selector));
                        } else {
                            subscribed = false;
                            state.setText("● " + err);
                            state.setForeground(Theme.DOWN);
                        }
                        onStateChange.run();
                    }
                });
            }
        });
    }

    void shutdown() {
        if (subscriber != null) {
            subscriber.close();   // the durable subscription stays on the broker
        }
    }
}
