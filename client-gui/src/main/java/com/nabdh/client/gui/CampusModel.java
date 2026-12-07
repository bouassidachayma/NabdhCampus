package com.nabdh.client.gui;

import com.nabdh.common.model.DeviceStatus;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.Room;
import com.nabdh.common.model.Severity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client-side copy of the campus state, refreshed through RMI. All fields are read and written on
 * the Swing thread; the remote calls themselves run in the background.
 */
final class CampusModel {

    private static final class Snapshot {
        List<Room> rooms;
        List<Incident> incidents;
        List<DeviceStatus> devices;
    }

    private final ServerConnection connection;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private final AtomicBoolean pending = new AtomicBoolean();
    private List<Room> rooms = Collections.emptyList();
    private List<Incident> incidents = Collections.emptyList();
    private List<DeviceStatus> devices = Collections.emptyList();
    private boolean online;

    CampusModel(ServerConnection connection) {
        this.connection = connection;
    }

    void addListener(Runnable r) {
        listeners.add(r);
    }

    /** Asks the server for fresh data. Calls arriving during a refresh are merged into one more refresh. */
    void refresh() {
        if (!refreshing.compareAndSet(false, true)) {
            pending.set(true);
            return;
        }
        final boolean needRooms = rooms.isEmpty();
        Async.run(new java.util.concurrent.Callable<Snapshot>() {
            @Override
            public Snapshot call() throws Exception {
                Snapshot s = new Snapshot();
                s.incidents = connection.service().listIncidents(false);
                s.devices = connection.service().listDevices();
                if (needRooms) {
                    s.rooms = connection.service().listRooms();
                }
                return s;
            }
        }, new java.util.function.Consumer<Snapshot>() {
            @Override
            public void accept(Snapshot s) {
                incidents = s.incidents;
                devices = s.devices;
                if (s.rooms != null) {
                    rooms = s.rooms;
                }
                online = true;
                done();
            }
        }, new java.util.function.Consumer<Exception>() {
            @Override
            public void accept(Exception e) {
                online = false;
                Async.background(new Runnable() {
                    @Override
                    public void run() {
                        connection.reconnect();   // lets the next refresh succeed after a server restart
                    }
                });
                done();
            }
        });
    }

    private void done() {
        for (Runnable l : listeners) {
            l.run();
        }
        refreshing.set(false);
        if (pending.getAndSet(false)) {
            refresh();
        }
    }

    boolean isOnline() { return online; }
    List<Room> rooms() { return rooms; }
    List<Incident> incidents() { return incidents; }
    List<DeviceStatus> devices() { return devices; }

    List<Incident> activeIncidents() {
        List<Incident> list = new ArrayList<>();
        for (Incident i : incidents) {
            if (i.getStatus().isActive()) {
                list.add(i);
            }
        }
        return list;
    }

    List<Incident> activeFor(String roomId) {
        List<Incident> list = new ArrayList<>();
        for (Incident i : activeIncidents()) {
            if (i.getRoomId().equals(roomId)) {
                list.add(i);
            }
        }
        return list;
    }

    /** Worst severity of the active incidents of a room, or null when the room is fine. */
    Severity worstSeverity(String roomId) {
        Severity worst = null;
        for (Incident i : activeFor(roomId)) {
            if (worst == null || i.getSeverity().ordinal() > worst.ordinal()) {
                worst = i.getSeverity();
            }
        }
        return worst;
    }

    int devicesIn(String roomId) {
        int n = 0;
        for (DeviceStatus d : devices) {
            if (d.getRoomId().equals(roomId)) {
                n++;
            }
        }
        return n;
    }

    boolean hasDeviceDown(String roomId) {
        for (DeviceStatus d : devices) {
            if (d.getRoomId().equals(roomId) && !d.isUp()) {
                return true;
            }
        }
        return false;
    }

    int devicesDown() {
        int n = 0;
        for (DeviceStatus d : devices) {
            if (!d.isUp()) {
                n++;
            }
        }
        return n;
    }
}
