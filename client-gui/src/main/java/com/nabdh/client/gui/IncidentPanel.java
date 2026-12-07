package com.nabdh.client.gui;

import com.nabdh.common.model.AffectedSession;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.Report;
import com.nabdh.common.model.RoomSuggestion;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Incident table (left) and impact analysis with replacement rooms (right). */
final class IncidentPanel extends JPanel {
    private static final String[] COLUMNS = {"#", "Salle", "Problème", "Sévérité", "Statut", "Rapports", "Pris en charge", "Dernier rapport"};

    private final ServerConnection connection;
    private final CampusModel model;
    private final Supplier<String> userName;
    private final StatusSink status;
    private final List<Incident> rows = new ArrayList<>();
    private final AbstractTableModel tableModel;
    private final JTable table;
    private final JCheckBox activeOnly = new JCheckBox("Incidents actifs uniquement", true);
    private final JButton assignButton = new JButton("Prendre en charge");
    private final JButton resolveButton = new JButton("Résoudre");
    private final JEditorPane details = new JEditorPane("text/html", "");
    private long selectedId = -1;
    private String shownKey = "";

    IncidentPanel(ServerConnection connection, CampusModel model, Supplier<String> userName, StatusSink status) {
        this.connection = connection;
        this.model = model;
        this.userName = userName;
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
                Incident i = rows.get(r);
                switch (c) {
                    case 0: return "#" + i.getId();
                    case 1: return i.getRoomId();
                    case 2: return i.getCategory().getLabel();
                    case 3: return i.getSeverity().getLabel();
                    case 4: return i.getStatus().toString();
                    case 5: return i.getReportCount();
                    case 6: return i.getAssignedTo() == null ? "-" : i.getAssignedTo();
                    default: return Formats.time(i.getLastReportAt());
                }
            }
        };
        table = new JTable(tableModel);
        table.setRowHeight(26);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, focus, r, c);
                Incident i = rows.get(r);
                setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                if (!sel) {
                    setForeground(i.getStatus().isActive() ? Theme.TEXT : Theme.MUTED);
                    if (c == 3 && i.getStatus().isActive()) {
                        setForeground(Theme.of(i.getSeverity()));
                    }
                }
                setFont(Theme.font(c == 3 ? java.awt.Font.BOLD : java.awt.Font.PLAIN, 13));
                return this;
            }
        });
        int[] widths = {44, 92, 125, 92, 100, 76, 120, 110};
        for (int c = 0; c < widths.length; c++) {
            table.getColumnModel().getColumn(c).setPreferredWidth(widths[c]);
        }
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent e) {
                if (!e.getValueIsAdjusting()) {
                    onSelection();
                }
            }
        });

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        bar.setBackground(Theme.PANEL);
        activeOnly.setOpaque(false);
        activeOnly.setForeground(Theme.TEXT);
        activeOnly.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                reload();
            }
        });
        assignButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                act(true);
            }
        });
        resolveButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                act(false);
            }
        });
        JLabel title = new JLabel("INCIDENTS");
        title.setFont(Theme.font(java.awt.Font.BOLD, 12));
        title.setForeground(Theme.MUTED);
        bar.add(title);
        bar.add(activeOnly);
        bar.add(assignButton);
        bar.add(resolveButton);
        assignButton.setEnabled(false);
        resolveButton.setEnabled(false);

        JPanel left = new JPanel(new BorderLayout());
        left.add(bar, BorderLayout.NORTH);
        left.add(new JScrollPane(table), BorderLayout.CENTER);

        details.setEditable(false);
        details.setBackground(Theme.PANEL);
        details.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        JScrollPane detailScroll = new JScrollPane(details);
        detailScroll.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, Theme.BORDER));
        showHint("Sélectionnez un incident (ou cliquez une salle du radar) pour voir les cours impactés et les salles de remplacement.");

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, detailScroll);
        split.setResizeWeight(0.6);
        split.setDividerLocation(790);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);

        model.addListener(new Runnable() {
            @Override
            public void run() {
                reload();
            }
        });
    }

    /** Called when a room card is clicked: select its worst active incident. */
    void selectRoom(String roomId) {
        for (int r = 0; r < rows.size(); r++) {
            if (rows.get(r).getRoomId().equals(roomId) && rows.get(r).getStatus().isActive()) {
                table.setRowSelectionInterval(r, r);
                return;
            }
        }
        table.clearSelection();
        showHint("Salle " + roomId + " : aucun incident actif.");
    }

    private void reload() {
        List<Incident> all = new ArrayList<>();
        for (Incident i : model.incidents()) {
            if (!activeOnly.isSelected() || i.getStatus().isActive()) {
                all.add(i);
            }
        }
        Collections.sort(all, new Comparator<Incident>() {
            @Override
            public int compare(Incident a, Incident b) {
                if (a.getStatus().isActive() != b.getStatus().isActive()) {
                    return a.getStatus().isActive() ? -1 : 1;
                }
                if (a.getSeverity() != b.getSeverity()) {
                    return b.getSeverity().ordinal() - a.getSeverity().ordinal();
                }
                return b.getLastReportAt().compareTo(a.getLastReportAt());
            }
        });
        rows.clear();
        rows.addAll(all);
        tableModel.fireTableDataChanged();
        int keep = -1;
        for (int r = 0; r < rows.size(); r++) {
            if (rows.get(r).getId() == selectedId) {
                keep = r;
            }
        }
        if (keep >= 0) {
            table.setRowSelectionInterval(keep, keep);   // triggers onSelection, which skips unchanged data
        }
    }

    private Incident selected() {
        int r = table.getSelectedRow();
        return r >= 0 && r < rows.size() ? rows.get(r) : null;
    }

    private void onSelection() {
        Incident i = selected();
        boolean active = i != null && i.getStatus().isActive();
        assignButton.setEnabled(active);
        resolveButton.setEnabled(active);
        if (i == null) {
            return;
        }
        selectedId = i.getId();
        String key = i.getId() + ":" + i.getReportCount() + ":" + i.getStatus() + ":" + i.getSeverity();
        if (key.equals(shownKey)) {
            return;   // same data: avoid flicker on periodic refresh
        }
        shownKey = key;
        showIncident(i);
    }

    private void act(final boolean assign) {
        final Incident i = selected();
        if (i == null) {
            return;
        }
        final String who = userName.get();
        Async.run(new java.util.concurrent.Callable<Incident>() {
            @Override
            public Incident call() throws Exception {
                return assign ? connection.service().assign(i.getId(), who) : connection.service().resolve(i.getId());
            }
        }, new Consumer<Incident>() {
            @Override
            public void accept(Incident updated) {
                status.show("Incident #" + updated.getId() + (assign ? " pris en charge par " + who : " résolu"), false);
                model.refresh();
            }
        }, new Consumer<Exception>() {
            @Override
            public void accept(Exception e) {
                status.show(Async.describe(e), true);
                model.refresh();
            }
        });
    }

    // ------------------------------------------------------------------ details (HTML)

    private static String page(String body) {
        return "<html><body style='font-family:SansSerif; font-size:12pt; color:" + Theme.hex(Theme.TEXT) + ";'>"
                + body + "</body></html>";
    }

    private void showHint(String text) {
        details.setText(page("<p style='color:" + Theme.hex(Theme.MUTED) + ";'>" + Formats.html(text) + "</p>"));
    }

    private void showIncident(final Incident i) {
        details.setText(page(headerHtml(i) + "<p style='color:" + Theme.hex(Theme.MUTED) + ";'>Analyse d'impact en cours...</p>"));
        if (!i.getStatus().isActive()) {
            details.setText(page(headerHtml(i)));
            return;
        }
        Async.run(new java.util.concurrent.Callable<ImpactAssessment>() {
            @Override
            public ImpactAssessment call() throws Exception {
                return connection.service().assess(i.getId());
            }
        }, new Consumer<ImpactAssessment>() {
            @Override
            public void accept(ImpactAssessment impact) {
                if (selectedId == i.getId()) {
                    details.setText(page(headerHtml(i) + impactHtml(impact)));
                    details.setCaretPosition(0);
                }
            }
        }, new Consumer<Exception>() {
            @Override
            public void accept(Exception e) {
                if (selectedId == i.getId()) {
                    details.setText(page(headerHtml(i) + "<p style='color:" + Theme.hex(Theme.DOWN) + ";'>"
                            + Formats.html(Async.describe(e)) + "</p>"));
                }
            }
        });
    }

    private static String headerHtml(Incident i) {
        StringBuilder sb = new StringBuilder();
        String color = Theme.hex(Theme.of(i.getSeverity()));
        sb.append("<h2 style='margin:0;'>Incident #").append(i.getId()).append(" · ")
          .append(Formats.html(i.getCategory().getLabel())).append(" en ").append(Formats.html(i.getRoomId())).append("</h2>");
        sb.append("<p>Sévérité : <b style='color:").append(color).append(";'>").append(i.getSeverity().getLabel())
          .append("</b> · ").append(i.getReportCount()).append(" signalement(s) · ").append(i.getStatus());
        if (i.getAssignedTo() != null) {
            sb.append(" par <b>").append(Formats.html(i.getAssignedTo())).append("</b>");
        }
        sb.append("</p><p style='color:").append(Theme.hex(Theme.MUTED)).append(";'>Signalé par : ");
        int n = 0;
        for (Report r : i.getReports()) {
            if (n++ > 0) {
                sb.append(", ");
            }
            if (n > 8) {
                sb.append("... (+").append(i.getReportCount() - 8).append(")");
                break;
            }
            sb.append(Formats.html(r.getReporter())).append(" (").append(Formats.time(r.getReportedAt())).append(")");
        }
        sb.append("</p>");
        return sb.toString();
    }

    private static String impactHtml(ImpactAssessment impact) {
        StringBuilder sb = new StringBuilder();
        String muted = Theme.hex(Theme.MUTED);
        if (impact.getAffected().isEmpty()) {
            return "<h3>Cours impactés</h3><p style='color:" + muted + ";'>Aucun cours à venir aujourd'hui dans cette salle.</p>";
        }
        sb.append("<h3>Cours impactés : ").append(impact.getAffected().size()).append(" cours, ")
          .append(impact.getStudentsImpacted()).append(" étudiants</h3>");
        sb.append("<table width='100%' cellpadding='5' cellspacing='0'>");
        for (AffectedSession a : impact.getAffected()) {
            sb.append("<tr><td valign='top' width='95'><b>").append(a.getSession().getStart()).append("-")
              .append(a.getSession().getEnd()).append("</b></td><td valign='top'><b>")
              .append(Formats.html(a.getSession().getCourse())).append("</b><br><span style='color:").append(muted).append(";'>")
              .append(a.getSession().getStudents()).append(" étudiants</span><br>");
            if (a.getSuggestions().isEmpty()) {
                sb.append("<span style='color:").append(Theme.hex(Theme.DOWN)).append(";'>Aucune salle de remplacement disponible</span>");
            }
            for (RoomSuggestion s : a.getSuggestions()) {
                sb.append("→ <b style='color:").append(Theme.hex(Theme.OK)).append(";'>").append(Formats.html(s.getRoom().getId()))
                  .append("</b> <span style='color:").append(muted).append(";'>").append(Formats.html(s.getReason())).append("</span><br>");
            }
            sb.append("</td></tr>");
        }
        sb.append("</table>");
        return sb.toString();
    }
}
