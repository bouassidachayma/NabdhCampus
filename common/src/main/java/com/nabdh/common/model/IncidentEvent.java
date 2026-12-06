package com.nabdh.common.model;

import java.io.Serializable;
import java.time.Instant;

/** Notification pushed to clients (RMI callbacks) and published on the JMS topic. */
public final class IncidentEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum Type { CREATED, UPDATED, ESCALATED, ASSIGNED, RESOLVED }

    private final Type type;
    private final Incident incident;
    private final String message;
    private final Instant at;

    public IncidentEvent(Type type, Incident incident, String message, Instant at) {
        this.type = type;
        this.incident = incident;
        this.message = message;
        this.at = at;
    }

    public Type getType() { return type; }
    public Incident getIncident() { return incident; }
    public String getMessage() { return message; }
    public Instant getAt() { return at; }

    @Override
    public String toString() {
        return "[" + type + "] " + message;
    }
}
