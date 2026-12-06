package com.nabdh.common.model;

import java.io.Serializable;
import java.time.Instant;

/** State of a monitored device (projector, switch, lab PC...) known through its UDP heartbeats. */
public final class DeviceStatus implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String deviceId;
    private final String roomId;
    private final Category category;
    private final long intervalMs;
    private final Instant lastSeen;
    private final boolean up;

    public DeviceStatus(String deviceId, String roomId, Category category, long intervalMs,
                        Instant lastSeen, boolean up) {
        this.deviceId = deviceId;
        this.roomId = roomId;
        this.category = category;
        this.intervalMs = intervalMs;
        this.lastSeen = lastSeen;
        this.up = up;
    }

    public String getDeviceId() { return deviceId; }
    public String getRoomId() { return roomId; }
    public Category getCategory() { return category; }
    /** Heartbeat period announced by the device. */
    public long getIntervalMs() { return intervalMs; }
    public Instant getLastSeen() { return lastSeen; }
    /** False once 3 heartbeats in a row have been missed. */
    public boolean isUp() { return up; }

    @Override
    public String toString() {
        return deviceId + " @" + roomId + " [" + category + ", " + (up ? "UP" : "DOWN") + "]";
    }
}
