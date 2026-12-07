package com.nabdh.server.heartbeat;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.DeviceStatus;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.incident.IncidentManager;
import com.nabdh.server.incident.Threads;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Receives UDP heartbeats from room devices and opens an incident by itself when a device goes
 * silent for 3 heartbeat periods.
 *
 * Datagram format (UTF-8 text, one datagram per beat):  HB|deviceId|roomId|CATEGORY|intervalMs
 *
 * UDP is connectionless and unauthenticated, so everything received is validated: size limit,
 * strict id format, known room, known category, bounded interval, bounded number of devices.
 * A silent device raises ONE incident per outage; it is marked UP again as soon as it beats again.
 */
public final class HeartbeatMonitor implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(HeartbeatMonitor.class.getName());

    public static final int MISSED_BEATS_BEFORE_ALARM = 3;
    private static final int MAX_DATAGRAM = 256;
    private static final int MAX_DEVICES = 200;
    private static final long MIN_INTERVAL_MS = 200;
    private static final long MAX_INTERVAL_MS = 60_000;
    private static final long CHECK_PERIOD_MS = 250;
    private static final Pattern DEVICE_ID = Pattern.compile("[A-Za-z0-9_.-]{1,30}");

    /** Mutable state of one device. All access goes through the synchronized methods. */
    private static final class Device {
        final String id;
        final String roomId;
        final Category category;
        long intervalMs;
        long lastSeenMs;
        boolean alarmed;

        Device(String id, String roomId, Category category, long intervalMs, long now) {
            this.id = id;
            this.roomId = roomId;
            this.category = category;
            this.intervalMs = intervalMs;
            this.lastSeenMs = now;
        }

        /** Returns true if the device was considered DOWN before this beat. */
        synchronized boolean beat(long intervalMs, long now) {
            boolean wasDown = alarmed;
            this.intervalMs = intervalMs;
            this.lastSeenMs = now;
            this.alarmed = false;
            return wasDown;
        }

        /** Returns true exactly once per outage, when the silence exceeds the threshold. */
        synchronized boolean shouldAlarm(long now) {
            if (!alarmed && now - lastSeenMs > MISSED_BEATS_BEFORE_ALARM * intervalMs) {
                alarmed = true;
                return true;
            }
            return false;
        }

        synchronized DeviceStatus status() {
            return new DeviceStatus(id, roomId, category, intervalMs, Instant.ofEpochMilli(lastSeenMs), !alarmed);
        }
    }

    private final IncidentManager manager;
    private final CampusCatalog catalog;
    private final Clock clock;
    private final int port;
    private final Map<String, Device> devices = new ConcurrentHashMap<>();
    private final ScheduledExecutorService checker =
            Executors.newSingleThreadScheduledExecutor(Threads.daemon("nabdh-hb-check"));
    private volatile boolean running;
    private volatile long lastFloodWarningMs;
    private DatagramSocket socket;

    public HeartbeatMonitor(IncidentManager manager, CampusCatalog catalog, Clock clock, int port) {
        this.manager = manager;
        this.catalog = catalog;
        this.clock = clock;
        this.port = port;
    }

    public void start() throws SocketException {
        socket = new DatagramSocket(null);
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(port));   // all interfaces, UDP port
        running = true;
        Thread receiver = new Thread(new Runnable() {
            @Override
            public void run() {
                receiveLoop();
            }
        }, "nabdh-hb-receiver");
        receiver.setDaemon(true);
        receiver.start();
        checker.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                checkDevices();
            }
        }, CHECK_PERIOD_MS, CHECK_PERIOD_MS, TimeUnit.MILLISECONDS);
        LOG.info("UDP heartbeat monitor listening on port " + port);
    }

    private void receiveLoop() {
        byte[] buffer = new byte[MAX_DATAGRAM];
        while (running) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(packet);
                handle(new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                if (running) {
                    LOG.log(Level.WARNING, "UDP receive error", e);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Datagram ignored", e);   // never let one bad packet kill the loop
            }
        }
    }

    /** Package-visible for tests. */
    void handle(String payload) {
        String[] f = payload.trim().split("\\|", -1);
        if (f.length != 5 || !"HB".equals(f[0]) || !DEVICE_ID.matcher(f[1]).matches()) {
            LOG.fine("Malformed heartbeat ignored");
            return;
        }
        Category category;
        long interval;
        try {
            category = Category.valueOf(f[3]);
            interval = Long.parseLong(f[4]);
        } catch (IllegalArgumentException e) {
            return;
        }
        if (interval < MIN_INTERVAL_MS || interval > MAX_INTERVAL_MS || !catalog.room(f[2]).isPresent()) {
            return;
        }
        long now = clock.millis();
        Device device = devices.get(f[1]);
        if (device == null) {
            if (devices.size() >= MAX_DEVICES) {
                if (now - lastFloodWarningMs > 10_000) {   // one warning per 10 s, not one per datagram
                    lastFloodWarningMs = now;
                    LOG.warning("Device limit (" + MAX_DEVICES + ") reached, new devices are ignored");
                }
                return;
            }
            Device created = new Device(f[1], f[2], category, interval, now);
            device = devices.putIfAbsent(f[1], created);
            if (device == null) {
                LOG.info("New device registered: " + created.status());
                return;
            }
        }
        if (device.beat(interval, now)) {
            LOG.info("Device back online: " + device.id + " @" + device.roomId);
        }
    }

    /** Package-visible for tests. */
    void checkDevices() {
        long now = clock.millis();
        for (Device d : devices.values()) {
            if (d.shouldAlarm(now)) {   // decision under the device lock...
                raiseIncident(d);       // ...action outside it
            }
        }
    }

    private void raiseIncident(Device d) {
        LOG.warning("Device silent: " + d.id + " @" + d.roomId + " -> opening an incident");
        try {
            manager.reportProblem("capteur-" + d.id, d.roomId, d.category,
                    MISSED_BEATS_BEFORE_ALARM + " battements manqués (équipement " + d.id + " muet)");
        } catch (NabdhException e) {
            LOG.info("Sensor report not added: " + e.getMessage());   // e.g. same sensor already in that incident
        }
    }

    public List<DeviceStatus> snapshot() {
        List<DeviceStatus> list = new ArrayList<>();
        for (Device d : devices.values()) {
            list.add(d.status());
        }
        Collections.sort(list, new Comparator<DeviceStatus>() {
            @Override
            public int compare(DeviceStatus a, DeviceStatus b) {
                return a.getDeviceId().compareTo(b.getDeviceId());
            }
        });
        return list;
    }

    @Override
    public void close() {
        running = false;
        checker.shutdownNow();
        if (socket != null) {
            socket.close();
        }
    }
}
