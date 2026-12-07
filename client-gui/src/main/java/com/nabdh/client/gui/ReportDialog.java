package com.nabdh.client.gui;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.Room;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.function.Consumer;

/** Dialog used by a student to report a problem (remote call: RMI reportProblem). */
final class ReportDialog {

    private ReportDialog() { }

    static void show(Component parent, final ServerConnection connection, CampusModel model,
                     String defaultRoom, final String userName, final StatusSink status) {
        if (model.rooms().isEmpty()) {
            status.show("Aucune salle connue : le serveur est-il joignable ?", true);
            return;
        }
        final JComboBox<Room> rooms = new JComboBox<>(model.rooms().toArray(new Room[0]));
        rooms.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                Room r = (Room) value;
                l.setText(r == null ? "" : r.getId() + "  (bât. " + r.getBuilding() + ", étage " + r.getFloor() + ")");
                return l;
            }
        });
        for (int i = 0; i < rooms.getItemCount(); i++) {
            if (rooms.getItemAt(i).getId().equals(defaultRoom)) {
                rooms.setSelectedIndex(i);
            }
        }
        final JComboBox<Category> categories = new JComboBox<>(Category.values());
        final JTextField description = new JTextField();

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Signalé par"));
        form.add(new JLabel(userName));
        form.add(new JLabel("Salle"));
        form.add(rooms);
        form.add(new JLabel("Problème"));
        form.add(categories);
        form.add(new JLabel("Détail (facultatif)"));
        form.add(description);

        int choice = JOptionPane.showConfirmDialog(parent, form, "Signaler un problème",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        final Room room = (Room) rooms.getSelectedItem();
        final Category category = (Category) categories.getSelectedItem();
        final String text = description.getText();
        Async.run(new java.util.concurrent.Callable<Incident>() {
            @Override
            public Incident call() throws Exception {
                return connection.service().reportProblem(userName, room.getId(), category, text);
            }
        }, new Consumer<Incident>() {
            @Override
            public void accept(Incident i) {
                status.show("Incident #" + i.getId() + " : " + i.getCategory().getLabel() + " en " + i.getRoomId()
                        + " - " + i.getReportCount() + " signalement(s), sévérité " + i.getSeverity().getLabel(), false);
            }
        }, new Consumer<Exception>() {
            @Override
            public void accept(Exception e) {
                status.show(Async.describe(e), true);
            }
        });
    }
}
