package com.nabdh.client.operator;

import javax.net.SocketFactory;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * TCP client of the operators' room. A background thread reads everything the server sends
 * (replies AND live pushes) and hands each line to the listener, while the caller can keep
 * sending commands: reception and emission are independent.
 */
public final class OperatorClient implements AutoCloseable {

    /** Receives server lines on the reader thread. */
    public interface Listener {
        void onLine(String line);

        void onClosed();
    }

    private final String host;
    private final int port;
    private final SocketFactory socketFactory;
    private final Listener listener;
    private Socket socket;
    private BufferedWriter out;
    private Thread reader;

    public OperatorClient(String host, int port, Listener listener) {
        this(host, port, SocketFactory.getDefault(), listener);
    }

    public OperatorClient(String host, int port, SocketFactory socketFactory, Listener listener) {
        this.host = host;
        this.port = port;
        this.socketFactory = socketFactory;
        this.listener = listener;
    }

    public void connect() throws IOException {
        socket = socketFactory.createSocket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        final BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        reader = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        listener.onLine(line);
                    }
                } catch (IOException ignored) {
                    // connection closed
                } finally {
                    listener.onClosed();
                }
            }
        }, "nabdh-operator-reader");
        reader.setDaemon(true);
        reader.start();
    }

    public synchronized void send(String line) throws IOException {
        if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("A command must fit on one line");
        }
        out.write(line);
        out.write("\r\n");
        out.flush();
    }

    /** Waits until the server closes the connection (after QUIT). */
    public void awaitClosed(long millis) throws InterruptedException {
        if (reader != null) {
            reader.join(millis);
        }
    }

    @Override
    public void close() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
            // closing anyway
        }
    }
}
