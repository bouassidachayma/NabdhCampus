package com.nabdh.server.operator;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.AffectedSession;
import com.nabdh.common.model.ClassSession;
import com.nabdh.common.model.DeviceStatus;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.RoomSuggestion;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * One connected operator, served by its own thread.
 *
 * <pre>
 * Protocol: UTF-8 text, one command per line. Replies are single lines ("OK ...", "ERR CODE message")
 * or blocks ("OK n", n data lines, "END"). The server may also push, at any time:
 *   EVENT TYPE message      live incident events
 *   MSG|sender|text         chat message from another operator
 *
 * HELLO name       identify yourself (mandatory first command)
 * LIST             active incidents          INC|id|room|CATEGORY|SEVERITY|STATUS|reports|assignedTo
 * SHOW id          impact and replacement    CLASS|course|room|DAY|start-end|students, SUGGEST|room|distance|reason
 * ASSIGN id        take the incident
 * RESOLVE id       close the incident
 * WHO              connected operators       OP|number|name
 * DEVICES          monitored devices         DEV|id|room|CATEGORY|UP or DOWN|lastSeen
 * BROADCAST text   message to the other operators
 * HELP, QUIT
 * </pre>
 *
 * Every reply or push is written as one atomic block under a lock, because the session thread
 * (replies) and the event thread (pushes) write to the same socket.
 */
final class OperatorSession implements Runnable {
    private static final Logger LOG = Logger.getLogger(OperatorSession.class.getName());
    private static final int MAX_LINE = 1024;
    private static final int MAX_CHAT = 300;
    private static final int IDLE_TIMEOUT_MS = 5 * 60 * 1000;
    private static final int HANDSHAKE_TIMEOUT_MS = 30 * 1000;   // time allowed to complete TLS and send HELLO
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N} ._-]{1,40}");

    /** Raised when a client sends a line longer than MAX_LINE. */
    private static final class LineTooLongException extends IOException {
        private static final long serialVersionUID = 1L;
    }

    private final OperatorServer server;
    private final Socket socket;
    private final int number;
    private final Object writeLock = new Object();
    private BufferedReader in;
    private volatile BufferedWriter out;
    private volatile String name;   // null until HELLO

    OperatorSession(OperatorServer server, Socket socket, int number) {
        this.server = server;
        this.socket = socket;
        this.number = number;
    }

    int getNumber() { return number; }
    String getName() { return name; }
    boolean isIdentified() { return name != null; }
    void setName(String name) { this.name = name; }

    /** Called by the acceptor thread when the room is full. */
    void rejectBusy() {
        try {
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            w.write("ERR BUSY Salle opérateur pleine\r\n");
            w.flush();
        } catch (IOException ignored) {
            // client already gone
        }
        closeQuietly();
    }

    @Override
    public void run() {
        try {
            socket.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            send("READY Salle opérateur Nabdh - connexion n°" + number + ". Identifiez-vous : HELLO <nom>");
            String line;
            while ((line = readLine()) != null) {
                if (!handle(line)) {
                    break;
                }
            }
        } catch (SocketTimeoutException e) {
            trySend("BYE Inactivité, déconnexion");
        } catch (LineTooLongException e) {
            trySend("ERR LINE_TOO_LONG Ligne trop longue (" + MAX_LINE + " caractères maximum)");
        } catch (IOException e) {
            LOG.log(Level.FINE, "Operator #" + number + " connection error", e);
        } finally {
            server.remove(this);
            closeQuietly();
            LOG.info("Operator #" + number + (name == null ? "" : " (" + name + ")") + " disconnected");
        }
    }

    /** Reads a line without ever buffering more than MAX_LINE characters. */
    private String readLine() throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                int len = sb.length();
                if (len > 0 && sb.charAt(len - 1) == '\r') {
                    sb.setLength(len - 1);
                }
                return sb.toString();
            }
            if (sb.length() >= MAX_LINE) {
                throw new LineTooLongException();
            }
            sb.append((char) c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** @return false when the session must end. */
    private boolean handle(String raw) throws IOException {
        String line = raw.trim();
        if (line.isEmpty()) {
            return true;
        }
        String[] parts = line.split("\\s+", 2);
        String command = parts[0].toUpperCase(Locale.ROOT);
        String arg = parts.length > 1 ? parts[1].trim() : "";

        if ("QUIT".equals(command)) {
            send("BYE À bientôt");
            return false;
        }
        if ("HELP".equals(command)) {
            sendHelp();
            return true;
        }
        if ("HELLO".equals(command)) {
            hello(arg);
            return true;
        }
        if (!isIdentified()) {
            send("ERR NOT_IDENTIFIED Commencez par HELLO <nom>");
            return true;
        }
        try {
            switch (command) {
                case "LIST": list(); break;
                case "SHOW": show(parseId(arg)); break;
                case "ASSIGN":
                    Incident assigned = server.manager().assign(parseId(arg), name);
                    send("OK Incident #" + assigned.getId() + " pris en charge par " + name);
                    break;
                case "RESOLVE":
                    Incident resolved = server.manager().resolve(parseId(arg));
                    send("OK Incident #" + resolved.getId() + " résolu");
                    break;
                case "WHO": who(); break;
                case "DEVICES": devices(); break;
                case "BROADCAST": broadcast(arg); break;
                default: send("ERR UNKNOWN_COMMAND Commande inconnue : " + command + " (tapez HELP)");
            }
        } catch (NabdhException e) {
            send("ERR " + e.getCode() + " " + e.getMessage());
        }
        return true;
    }

    private void hello(String arg) throws IOException {
        if (isIdentified()) {
            send("ERR ALREADY_IDENTIFIED Vous êtes déjà identifié : " + name);
        } else if (!NAME.matcher(arg).matches()) {
            send("ERR INVALID_REQUEST Nom invalide (1 à 40 lettres, chiffres, espace . _ -)");
        } else if (!server.identify(this, arg)) {
            send("ERR NAME_TAKEN Ce nom est déjà utilisé par un autre opérateur");
        } else {
            socket.setSoTimeout(IDLE_TIMEOUT_MS);
            send("OK Bienvenue " + name + ", vous êtes l'opérateur n°" + number
                    + " (" + server.identifiedOperators().size() + " connecté(s))");
        }
    }

    private void list() throws IOException {
        List<Incident> incidents = server.manager().list(true);
        List<String> lines = new ArrayList<>();
        lines.add("OK " + incidents.size());
        for (Incident i : incidents) {
            lines.add("INC|" + i.getId() + "|" + i.getRoomId() + "|" + i.getCategory().name() + "|"
                    + i.getSeverity().name() + "|" + i.getStatus().name() + "|" + i.getReportCount() + "|"
                    + (i.getAssignedTo() == null ? "-" : i.getAssignedTo()));
        }
        lines.add("END");
        send(lines);
    }

    private void show(long id) throws IOException, NabdhException {
        ImpactAssessment impact = server.manager().assess(id);
        List<String> lines = new ArrayList<>();
        lines.add("OK " + impact.getAffected().size() + " " + impact.getStudentsImpacted());
        for (AffectedSession a : impact.getAffected()) {
            ClassSession s = a.getSession();
            lines.add("CLASS|" + s.getCourse() + "|" + s.getRoomId() + "|" + s.getDay() + "|"
                    + s.getStart() + "-" + s.getEnd() + "|" + s.getStudents());
            for (RoomSuggestion r : a.getSuggestions()) {
                lines.add("SUGGEST|" + r.getRoom().getId() + "|" + r.getDistance() + "|" + r.getReason());
            }
        }
        lines.add("END");
        send(lines);
    }

    private void who() throws IOException {
        List<OperatorSession> ops = server.identifiedOperators();
        List<String> lines = new ArrayList<>();
        lines.add("OK " + ops.size());
        for (OperatorSession o : ops) {
            lines.add("OP|" + o.getNumber() + "|" + o.getName());
        }
        lines.add("END");
        send(lines);
    }

    private void devices() throws IOException {
        List<DeviceStatus> devices = server.devices();
        List<String> lines = new ArrayList<>();
        lines.add("OK " + devices.size());
        for (DeviceStatus d : devices) {
            lines.add("DEV|" + d.getDeviceId() + "|" + d.getRoomId() + "|" + d.getCategory().name() + "|"
                    + (d.isUp() ? "UP" : "DOWN") + "|" + d.getLastSeen());
        }
        lines.add("END");
        send(lines);
    }

    private void broadcast(String text) throws IOException {
        if (text.isEmpty() || text.length() > MAX_CHAT) {
            send("ERR INVALID_REQUEST Message vide ou trop long (" + MAX_CHAT + " caractères maximum)");
            return;
        }
        int recipients = server.broadcast(this, text);
        send("OK " + recipients + " destinataire(s)");
    }

    private void sendHelp() throws IOException {
        List<String> lines = new ArrayList<>();
        String[] help = {
            "HELLO <nom>|S'identifier (obligatoire)", "LIST|Incidents actifs",
            "SHOW <id>|Cours affectés et salles de remplacement", "ASSIGN <id>|Prendre en charge un incident",
            "RESOLVE <id>|Résoudre un incident", "WHO|Opérateurs connectés", "DEVICES|État des équipements (UDP)",
            "BROADCAST <texte>|Message aux autres opérateurs", "QUIT|Quitter"
        };
        lines.add("OK " + help.length);
        for (String h : help) {
            lines.add("CMD|" + h);
        }
        lines.add("END");
        send(lines);
    }

    private static long parseId(String arg) throws NabdhException {
        try {
            return Long.parseLong(arg);
        } catch (NumberFormatException e) {
            throw new NabdhException(NabdhException.Code.INVALID_REQUEST, "Identifiant d'incident invalide : '" + arg + "'");
        }
    }

    // ------------------------------------------------------------------ pushes from other threads

    void pushEvent(IncidentEvent event) {
        if (isIdentified()) {
            trySend("EVENT " + event.getType() + " " + event.getMessage());
        }
    }

    void pushMessage(String from, String text) {
        trySend("MSG|" + from + "|" + text);
    }

    // ------------------------------------------------------------------ output

    private void send(String line) throws IOException {
        List<String> one = new ArrayList<>(1);
        one.add(line);
        send(one);
    }

    /** Writes all lines as one atomic block. */
    private void send(List<String> lines) throws IOException {
        synchronized (writeLock) {
            for (String l : lines) {
                out.write(l);
                out.write("\r\n");
            }
            out.flush();
        }
    }

    private void trySend(String line) {
        try {
            send(line);
        } catch (IOException e) {
            closeQuietly();   // the reader thread will notice and clean up
        }
    }

    void closeQuietly() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // nothing more to do
        }
    }
}
