package com.nabdh.client.gui;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.Category;

import javax.swing.SwingUtilities;

/** "Simuler N étudiants" : a wave of reports spread over a few hot spots (through RMI). */
final class GuiSimulation {
    private static final String[] ROOMS = {"A-101", "B-LAB2", "C-LAB1", "A-201", "B-LAB3"};
    private static final Category[] CATEGORIES = {
        Category.PROJECTOR, Category.NETWORK, Category.COMPUTER, Category.AIR_CONDITIONING, Category.ELECTRICITY
    };

    private GuiSimulation() { }

    static void wave(final ServerConnection connection, final int count, final CampusModel model, final StatusSink status) {
        final String prefix = "etu" + (System.currentTimeMillis() % 10000);
        status.show("Simulation de " + count + " étudiants en cours...", false);
        Async.background(new Runnable() {
            @Override
            public void run() {
                int ok = 0;
                int rejected = 0;
                for (int i = 1; i <= count; i++) {
                    int spot = (i * 7) % ROOMS.length;
                    try {
                        connection.service().reportProblem(prefix + "-" + i, ROOMS[spot], CATEGORIES[spot], "Signalement simulé");
                        ok++;
                    } catch (NabdhException e) {
                        rejected++;
                    } catch (Exception e) {
                        final String msg = Async.describe(e);
                        SwingUtilities.invokeLater(new Runnable() {
                            @Override
                            public void run() {
                                status.show("Simulation interrompue : " + msg, true);
                            }
                        });
                        return;
                    }
                    try {
                        Thread.sleep(120);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                final int sent = ok;
                final int refused = rejected;
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        status.show(sent + " signalements envoyés" + (refused > 0 ? " (" + refused + " refusés)" : "")
                                + " : regardez les incidents se regrouper et la sévérité monter.", false);
                        model.refresh();
                    }
                });
            }
        });
    }
}
