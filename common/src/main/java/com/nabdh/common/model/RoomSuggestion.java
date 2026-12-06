package com.nabdh.common.model;

import java.io.Serializable;

/** A replacement room proposed for an affected class. */
public final class RoomSuggestion implements Serializable {
    private static final long serialVersionUID = 1L;

    private final Room room;
    private final int distance;
    private final String reason;

    public RoomSuggestion(Room room, int distance, String reason) {
        this.room = room;
        this.distance = distance;
        this.reason = reason;
    }

    public Room getRoom() { return room; }
    /** Walking-distance score: 0 = same floor, grows with floors and building changes. */
    public int getDistance() { return distance; }
    public String getReason() { return reason; }

    @Override
    public String toString() {
        return room.getId() + " - " + reason;
    }
}
