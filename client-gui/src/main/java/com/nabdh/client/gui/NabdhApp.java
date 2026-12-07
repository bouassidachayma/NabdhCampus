package com.nabdh.client.gui;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Entry point of the graphical client.
 * Usage: NabdhApp [serverHost] [yourName]      (a dialog asks for the host when it is omitted)
 * When the server runs on another machine, start the client with -Djava.rmi.server.hostname=&lt;this machine's IP&gt;
 * so that the server can call it back (RMI callbacks).
 */
public final class NabdhApp {

    private NabdhApp() { }

    public static void main(String[] args) throws Exception {
        Theme.install();
        String host = args.length > 0 ? args[0] : System.getProperty("nabdh.host");
        if (host == null) {
            Object answer = JOptionPane.showInputDialog(null, "Adresse du serveur Nabdh Campus :", "Nabdh Campus",
                    JOptionPane.QUESTION_MESSAGE, null, null, "localhost");
            if (answer == null) {
                return;
            }
            host = answer.toString().trim();
        }
        final String name = args.length > 1 ? args[1] : defaultName();
        final boolean local = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host);
        if (!local && System.getProperty("nabdh.jms.url") == null) {
            System.setProperty("nabdh.jms.url", "tcp://" + host + ":61616");   // JMS broker runs on the server
        }
        final ServerConnection connection;
        try {
            connection = ServerConnection.connect(host, Integer.getInteger("nabdh.registryPort", 1099));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null,
                    "Impossible de joindre le serveur « " + host + " » :\n" + Async.describe(e)
                            + "\n\nLe serveur est-il démarré ? (mvn exec:java dans le dossier server)",
                    "Nabdh Campus", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                NabdhFrame frame = new NabdhFrame(connection, name);
                frame.setVisible(true);
                frame.start();
            }
        });
    }

    private static String defaultName() {
        String n = System.getProperty("user.name", "etudiant").replaceAll("[^\\p{L}\\p{N}._-]", "");
        return n.isEmpty() ? "etudiant" : (n.length() > 20 ? n.substring(0, 20) : n);
    }
}
