package com.nabdh.client.jms;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.Severity;

import java.time.Instant;

/** An alert received from the JMS topic (immutable). */
public final class Alert {
    private final IncidentEvent.Type type;
    private final long incidentId;
    private final String roomId;
    private final String building;
    private final Category category;
    private final Severity severity;
    private final int reportCount;
    private final String text;
    private final Instant at;

    public Alert(IncidentEvent.Type type, long incidentId, String roomId, String building, Category category,
                 Severity severity, int reportCount, String text, Instant at) {
        this.type = type;
        this.incidentId = incidentId;
        this.roomId = roomId;
        this.building = building;
        this.category = category;
        this.severity = severity;
        this.reportCount = reportCount;
        this.text = text;
        this.at = at;
    }

    public IncidentEvent.Type getType() { return type; }
    public long getIncidentId() { return incidentId; }
    public String getRoomId() { return roomId; }
    public String getBuilding() { return building; }
    public Category getCategory() { return category; }
    public Severity getSeverity() { return severity; }
    public int getReportCount() { return reportCount; }
    public String getText() { return text; }
    public Instant getAt() { return at; }

    @Override
    public String toString() {
        return "[" + type + "] " + text + "  (bât. " + building + ", " + category + ", " + severity + ")";
    }
}
