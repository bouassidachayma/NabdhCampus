package com.nabdh.server.operator;

import com.nabdh.common.model.IncidentEvent;
import com.nabdh.server.incident.IncidentListener;
import com.nabdh.server.incident.IncidentManager;
import com.nabdh.server.incident.Threads;

import javax.net.ServerSocketFactory;
import javax.net.ssl.SSLServerSocket;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Multi-threaded TCP server for the operators' room (technicians): one thread per connected
 * operator, a numbered connection order, live push of incident events, and chat-like broadcast.
 * The text protocol is described in {@link OperatorSession}.
 *
 * The socket factory is injectable so that the same server can run over SSL.
 */
public final class OperatorServer implements IncidentListener, AutoCloseable {
    private static final Logger LOG = Logger.getLogger(OperatorServer.class.getName());
    static final int MAX_OPERATORS = 50;

    private final int port;
    private final IncidentManager manager;
    private final Supplier<List<com.nabdh.common.model.DeviceStatus>> devices;
    private final ServerSocketFactory socketFactory;
    private final ExecutorService pool = Executors.newCachedThreadPool(Threads.daemon("nabdh-operator"));
    private final Set<OperatorSession> sessions = ConcurrentHashMap.newKeySet();
    private final AtomicInteger connectionCounter = new AtomicInteger();
    private volatile boolean running;
    private ServerSocket serverSocket;

    public OperatorServer(int port, IncidentManager manager,
                          Supplier<List<com.nabdh.common.model.DeviceStatus>> devices,
                          ServerSocketFactory socketFactory) {
        this.port = port;
        this.manager = manager;
        this.devices = devices;
        this.socketFactory = socketFactory;
    }

    public void start() throws IOException {
        serverSocket = socketFactory.createServerSocket();
        serverSocket.setReuseAddress(true);
        if (serverSocket instanceof SSLServerSocket) {
            restrictToModernTls((SSLServerSocket) serverSocket);
        }
        serverSocket.bind(new InetSocketAddress(port));
        running = true;
        Thread acceptor = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        }, "nabdh-operator-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
        LOG.info("Operator room (TCP" + (serverSocket instanceof SSLServerSocket ? " + TLS" : ", NOT encrypted")
                + ") listening on port " + port);
    }

    /** Only TLS 1.2 and 1.3: older SSL/TLS versions are obsolete and insecure. */
    private static void restrictToModernTls(SSLServerSocket socket) {
        List<String> enabled = new ArrayList<>();
        for (String p : socket.getSupportedProtocols()) {
            if ("TLSv1.3".equals(p) || "TLSv1.2".equals(p)) {
                enabled.add(p);
            }
        }
        socket.setEnabledProtocols(enabled.toArray(new String[0]));
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                int number = connectionCounter.incrementAndGet();
                OperatorSession session = new OperatorSession(this, socket, number);
                if (sessions.size() >= MAX_OPERATORS) {
                    session.rejectBusy();
                    continue;
                }
                sessions.add(session);
                LOG.info("Operator connection #" + number + " from " + socket.getRemoteSocketAddress());
                pool.execute(session);
            } catch (IOException e) {
                if (running) {
                    LOG.log(Level.WARNING, "Accept failed", e);
                }
            }
        }
    }

    /** Incident events are pushed to every identified operator. */
    @Override
    public void onEvent(IncidentEvent event) {
        for (OperatorSession s : sessions) {
            s.pushEvent(event);
        }
    }

    /** Port actually used (useful when the server was started on port 0). */
    public int getPort() {
        return serverSocket.getLocalPort();
    }

    IncidentManager manager() { return manager; }
    List<com.nabdh.common.model.DeviceStatus> devices() { return devices.get(); }
    void remove(OperatorSession s) { sessions.remove(s); }

    /** Sends a chat message to every identified operator except the sender. Returns the recipient count. */
    int broadcast(OperatorSession from, String text) {
        int n = 0;
        for (OperatorSession s : sessions) {
            if (s != from && s.isIdentified()) {
                s.pushMessage(from.getName(), text);
                n++;
            }
        }
        return n;
    }

    List<OperatorSession> identifiedOperators() {
        List<OperatorSession> list = new ArrayList<>();
        for (OperatorSession s : sessions) {
            if (s.isIdentified()) {
                list.add(s);
            }
        }
        Collections.sort(list, new Comparator<OperatorSession>() {   // connection order, not hash order
            @Override
            public int compare(OperatorSession a, OperatorSession b) {
                return Integer.compare(a.getNumber(), b.getNumber());
            }
        });
        return list;
    }

    /** Atomically checks that the name is free and gives it to the session. */
    synchronized boolean identify(OperatorSession session, String name) {
        for (OperatorSession s : sessions) {
            if (s != session && s.isIdentified() && s.getName().equalsIgnoreCase(name)) {
                return false;
            }
        }
        session.setName(name);
        return true;
    }

    @Override
    public void close() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // closing anyway
        }
        for (OperatorSession s : sessions) {
            s.closeQuietly();
        }
        pool.shutdownNow();
    }
}
