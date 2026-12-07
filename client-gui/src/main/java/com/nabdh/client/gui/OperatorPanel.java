package com.nabdh.client.gui;

import com.nabdh.client.operator.OperatorClient;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.util.function.Supplier;

/** Operators' room: a console on top of the TCP (TLS) protocol, with live events and chat. */
final class OperatorPanel extends JPanel {
    private final ServerConnection connection;
    private final Supplier<String> userName;
    private final Runnable onStateChange;
    private final JTextPane output = new JTextPane();
    private final JTextField input = new JTextField();
    private final JButton connectButton = new JButton("Se connecter");
    private final JLabel security = new JLabel("Non connecté");
    private OperatorClient client;
    private boolean connected;

    OperatorPanel(ServerConnection connection, Supplier<String> userName, Runnable onStateChange) {
        this.connection = connection;
        this.userName = userName;
        this.onStateChange = onStateChange;
        setLayout(new BorderLayout());
        setBackground(Theme.BG);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        bar.setBackground(Theme.PANEL);
        connectButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (connected) {
                    disconnect();
                } else {
                    connect();
                }
            }
        });
        bar.add(connectButton);
        bar.add(quick("Incidents", "LIST"));
        bar.add(quick("Opérateurs", "WHO"));
        bar.add(quick("Équipements", "DEVICES"));
        bar.add(quick("Aide", "HELP"));
        security.setForeground(Theme.MUTED);
        bar.add(security);

        output.setEditable(false);
        output.setBackground(new Color(0x0d1117));
        output.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 13));
        output.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        JPanel south = new JPanel(new BorderLayout(8, 0));
        south.setBackground(Theme.PANEL);
        south.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JButton send = new JButton("Envoyer");
        JButton broadcast = new JButton("Diffuser aux opérateurs");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.add(send);
        buttons.add(broadcast);
        south.add(new JLabel("> "), BorderLayout.WEST);
        south.add(input, BorderLayout.CENTER);
        south.add(buttons, BorderLayout.EAST);
        ActionListener sendCommand = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                send(input.getText());
                input.setText("");
            }
        };
        input.addActionListener(sendCommand);
        send.addActionListener(sendCommand);
        broadcast.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                send("BROADCAST " + input.getText());
                input.setText("");
            }
        });

        add(bar, BorderLayout.NORTH);
        add(new JScrollPane(output), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        append("Salle opérateur : protocole texte sur TCP, chiffré en TLS. Cliquez sur « Se connecter ».", Theme.MUTED);
    }

    private JButton quick(String label, final String command) {
        JButton b = new JButton(label);
        b.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                send(command);
            }
        });
        return b;
    }

    boolean isConnected() { return connected; }
    String securityText() { return security.getText(); }

    private void connect() {
        final String name = userName.get();
        connectButton.setEnabled(false);
        final int port = Integer.getInteger("nabdh.operatorPort", 5000);
        Async.background(new Runnable() {
            @Override
            public void run() {
                try {
                    final OperatorClient c = new OperatorClient(connection.host(), port, new OperatorClient.Listener() {
                        @Override
                        public void onLine(final String line) {
                            SwingUtilities.invokeLater(new Runnable() {
                                @Override
                                public void run() {
                                    showServerLine(line);
                                }
                            });
                        }

                        @Override
                        public void onClosed() {
                            SwingUtilities.invokeLater(new Runnable() {
                                @Override
                                public void run() {
                                    setConnected(false, "Non connecté");
                                    append("-- connexion fermée --", Theme.MUTED);
                                }
                            });
                        }
                    });
                    c.connect();
                    c.send("HELLO " + name);
                    final String sec = c.describeSecurity();
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            client = c;
                            setConnected(true, ("non chiffré".equals(sec) ? "⚠ " : "🔒 ") + sec);
                        }
                    });
                } catch (final IOException | RuntimeException e) {
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            append("Connexion impossible : " + Async.describe(e), Theme.DOWN);
                            setConnected(false, "Non connecté");
                        }
                    });
                }
            }
        });
    }

    private void disconnect() {
        if (client != null) {
            try {
                client.send("QUIT");
            } catch (IOException ignored) {
                // closing anyway
            }
            client.close();
        }
        setConnected(false, "Non connecté");
    }

    private void setConnected(boolean value, String securityText) {
        connected = value;
        connectButton.setText(value ? "Se déconnecter" : "Se connecter");
        connectButton.setEnabled(true);
        security.setText(securityText);
        security.setForeground(value ? Theme.OK : Theme.MUTED);
        onStateChange.run();
    }

    private void send(String line) {
        if (!connected || client == null) {
            append("Pas connecté : cliquez d'abord sur « Se connecter ».", Theme.DOWN);
            return;
        }
        String trimmed = line.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        append("> " + trimmed, Theme.ACCENT);
        try {
            client.send(trimmed);
        } catch (IOException | IllegalArgumentException e) {
            append("Envoi impossible : " + Async.describe(e), Theme.DOWN);
        }
    }

    // ------------------------------------------------------------------ display

    private void showServerLine(String line) {
        Color color = Theme.TEXT;
        String text = line.replace("|", "  ·  ");
        if (line.startsWith("EVENT")) {
            color = new Color(0xe3b341);
        } else if (line.startsWith("MSG|")) {
            String[] p = line.split("\\|", 3);
            text = "[MSG] " + p[1] + " : " + (p.length > 2 ? p[2] : "");
            color = Theme.OK;
        } else if (line.startsWith("ERR")) {
            color = Theme.DOWN;
        } else if (line.startsWith("READY") || line.startsWith("BYE") || line.startsWith("OK")) {
            color = Theme.ACCENT;
        } else if (line.equals("END")) {
            return;
        }
        append(text, color);
    }

    private void append(String text, Color color) {
        StyledDocument doc = output.getStyledDocument();
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        try {
            doc.insertString(doc.getLength(), text + "\n", attrs);
        } catch (BadLocationException ignored) {
            // cannot happen: inserting at the end
        }
        output.setCaretPosition(doc.getLength());
    }

    void shutdown() {
        if (client != null) {
            client.close();
        }
    }
}
