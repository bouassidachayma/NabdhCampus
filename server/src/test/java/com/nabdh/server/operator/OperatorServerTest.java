package com.nabdh.server.operator;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.DeviceStatus;
import com.nabdh.server.TestClock;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.incident.IncidentEventBus;
import com.nabdh.server.incident.IncidentManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.net.ServerSocketFactory;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plain-TCP protocol tests (TLS is the same protocol over a different socket factory). */
class OperatorServerTest {
    private IncidentEventBus bus;
    private IncidentManager manager;
    private OperatorServer server;
    private final List<Client> clients = new ArrayList<>();

    /** Tiny test client. */
    private final class Client {
        final Socket socket;
        final BufferedReader in;
        final BufferedWriter out;

        Client() throws IOException {
            socket = new Socket("localhost", server.getPort());
            socket.setSoTimeout(3000);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            clients.add(this);
        }

        void send(String line) throws IOException {
            out.write(line + "\r\n");
            out.flush();
        }

        /** Next reply line. Pushed "EVENT ..." lines may arrive at any time, so they are skipped here. */
        String read() throws IOException {
            String l;
            while ((l = in.readLine()) != null && l.startsWith("EVENT ")) {
                // asynchronous push, not a reply
            }
            return l;
        }

        /** Reads raw lines (pushes included) until one starts with the prefix. */
        String readUntil(String prefix) throws IOException {
            String l;
            while ((l = in.readLine()) != null) {
                if (l.startsWith(prefix)) {
                    return l;
                }
            }
            return null;
        }

        String ask(String command) throws IOException {
            send(command);
            return read();
        }

        Client hello(String name) throws IOException {
            assertTrue(read().startsWith("READY"));
            assertTrue(ask("HELLO " + name).startsWith("OK Bienvenue"));
            return this;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        bus = new IncidentEventBus();
        manager = new IncidentManager(CampusCatalog.demo(), new TestClock(), bus);
        Supplier<List<DeviceStatus>> noDevices = Collections::emptyList;
        server = new OperatorServer(0, manager, noDevices, ServerSocketFactory.getDefault());
        server.start();
        bus.subscribe(server);
    }

    @AfterEach
    void tearDown() throws Exception {
        for (Client c : clients) {
            c.socket.close();
        }
        server.close();
        bus.close();
    }

    @Test
    void commandsAreRefusedBeforeHello() throws Exception {
        Client c = new Client();
        assertTrue(c.read().startsWith("READY"));
        assertTrue(c.ask("LIST").startsWith("ERR NOT_IDENTIFIED"));
    }

    @Test
    void fullWorkflowListAssignResolve() throws Exception {
        long id = manager.reportProblem("sara", "A-101", Category.PROJECTOR, "").getId();
        Client c = new Client().hello("alice");
        assertEquals("OK 1", c.ask("LIST"));
        String line = c.read();
        assertTrue(line.startsWith("INC|" + id + "|A-101|PROJECTOR|"), line);
        assertEquals("END", c.read());
        assertTrue(c.ask("ASSIGN " + id).contains("pris en charge par alice"));
        assertTrue(c.ask("RESOLVE " + id).contains("résolu"));
        assertEquals("OK 0", c.ask("LIST"));
    }

    @Test
    void showReturnsAffectedClassesAndReplacementRooms() throws Exception {
        long id = manager.reportProblem("sara", "B-LAB1", Category.PROJECTOR, "").getId();
        Client c = new Client().hello("alice");
        String header = c.ask("SHOW " + id);
        assertTrue(header.startsWith("OK "), header);
        assertNotNull(c.readUntil("CLASS|"));
    }

    @Test
    void nameMustBeValidAndUnique() throws Exception {
        new Client().hello("alice");
        Client other = new Client();
        assertTrue(other.read().startsWith("READY"));
        assertTrue(other.ask("HELLO ALICE").startsWith("ERR NAME_TAKEN"));
        assertTrue(other.ask("HELLO bad|name").startsWith("ERR INVALID_REQUEST"));
        assertTrue(other.ask("HELLO bob").startsWith("OK Bienvenue"));
        assertTrue(other.ask("HELLO again").startsWith("ERR ALREADY_IDENTIFIED"));
    }

    @Test
    void errorsAreReportedWithACode() throws Exception {
        Client c = new Client().hello("alice");
        assertTrue(c.ask("FOO").startsWith("ERR UNKNOWN_COMMAND"));
        assertTrue(c.ask("ASSIGN abc").startsWith("ERR INVALID_REQUEST"));
        assertTrue(c.ask("ASSIGN 999").startsWith("ERR INCIDENT_NOT_FOUND"));
        assertTrue(c.ask("BROADCAST").startsWith("ERR INVALID_REQUEST"));
    }

    @Test
    void broadcastReachesTheOtherOperatorsOnly() throws Exception {
        Client alice = new Client().hello("alice");
        Client bob = new Client().hello("bob");
        assertEquals("OK 1 destinataire(s)", alice.ask("BROADCAST je prends B-LAB2"));
        assertEquals("MSG|alice|je prends B-LAB2", bob.readUntil("MSG|"));
    }

    @Test
    void incidentEventsArePushedToIdentifiedOperators() throws Exception {
        Client bob = new Client().hello("bob");
        manager.reportProblem("sara", "A-101", Category.PROJECTOR, "");
        String event = bob.readUntil("EVENT");
        assertNotNull(event);
        assertTrue(event.startsWith("EVENT CREATED"), event);
    }

    @Test
    void whoListsTheConnectedOperatorsInOrder() throws Exception {
        Client alice = new Client().hello("alice");
        new Client().hello("bob");
        assertEquals("OK 2", alice.ask("WHO"));
        assertTrue(alice.read().endsWith("|alice"));
        assertTrue(alice.read().endsWith("|bob"));
    }

    @Test
    void aTooLongLineClosesTheConnection() throws Exception {
        Client c = new Client().hello("alice");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            sb.append('x');
        }
        c.send(sb.toString());
        assertTrue(c.read().startsWith("ERR LINE_TOO_LONG"));
        assertNull(c.read(), "the server closes the connection");
    }

    @Test
    void quitSaysByeAndCloses() throws Exception {
        Client c = new Client().hello("alice");
        assertTrue(c.ask("QUIT").startsWith("BYE"));
        assertNull(c.read());
    }
}
