package com.nabdh.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable snapshot of an incident, safe to send over RMI. */
public final class Incident implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long id;
    private final String roomId;
    private final Category category;
    private final IncidentStatus status;
    private final Severity severity;
    private final Instant createdAt;
    private final Instant lastReportAt;
    private final Instant resolvedAt;
    private final String assignedTo;
    private final List<Report> reports;

    public Incident(long id, String roomId, Category category, IncidentStatus status, Severity severity,
                    Instant createdAt, Instant lastReportAt, Instant resolvedAt,
                    String assignedTo, List<Report> reports) {
        this.id = id;
        this.roomId = roomId;
        this.category = category;
        this.status = status;
        this.severity = severity;
        this.createdAt = createdAt;
        this.lastReportAt = lastReportAt;
        this.resolvedAt = resolvedAt;
        this.assignedTo = assignedTo;
        this.reports = Collections.unmodifiableList(new ArrayList<>(reports));
    }

    public long getId() { return id; }
    public String getRoomId() { return roomId; }
    public Category getCategory() { return category; }
    public IncidentStatus getStatus() { return status; }
    public Severity getSeverity() { return severity; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastReportAt() { return lastReportAt; }
    /** Null while the incident is not resolved. */
    public Instant getResolvedAt() { return resolvedAt; }
    /** Null while nobody took the incident. */
    public String getAssignedTo() { return assignedTo; }
    public List<Report> getReports() { return reports; }
    public int getReportCount() { return reports.size(); }

    @Override
    public String toString() {
        return "Incident #" + id + " " + category + " @" + roomId + " [" + status + ", " + severity
                + ", " + reports.size() + " signalement(s)]";
    }
}
