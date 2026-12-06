package com.nabdh.client.udp;

import com.nabdh.common.model.Category;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Simulates the agent of a room device: sends one UDP datagram per period
 * ("HB|deviceId|roomId|CATEGORY|intervalMs"). stop() simulates a failure (the device goes silent);
 * start() brings it back.
 */
public final class HeartbeatSender implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(HeartbeatSender.class.getName());

    private final String host;
    private final int port;
    private final String deviceId;
    private final String roomId;
    private final Category category;
    private final long intervalMs;
    private ScheduledExecutorService scheduler;
    private DatagramSocket socket;

    public HeartbeatSender(String host, int port, String deviceId, String roomId, Category category, long intervalMs) {
        this.host = host;
        this.port = port;
        this.deviceId = deviceId;
        this.roomId = roomId;
        this.category = category;
        this.intervalMs = intervalMs;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public synchronized boolean isRunning() {
        return scheduler != null;
    }

    public synchronized void start() throws SocketException {
        if (scheduler != null) {
            return;
        }
        socket = new DatagramSocket();
        final DatagramSocket s = socket;
        final InetSocketAddress target = new InetSocketAddress(host, port);
        final byte[] payload = ("HB|" + deviceId + "|" + roomId + "|" + category.name() + "|" + intervalMs)
                .getBytes(StandardCharsets.UTF_8);
        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                try {
                    s.send(new DatagramPacket(payload, payload.length, target));
                } catch (IOException e) {
                    LOG.warning("Heartbeat not sent: " + e.getMessage());
                }
            }
        }, 0, intervalMs, TimeUnit.MILLISECONDS);
    }

    /** Simulates a failure: the device stops sending. */
    public synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        if (socket != null) {
            socket.close();
            socket = null;
        }
    }

    @Override
    public void close() {
        stop();
    }
}
