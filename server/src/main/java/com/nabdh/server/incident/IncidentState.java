package com.nabdh.server.incident;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentStatus;
import com.nabdh.common.model.Report;
import com.nabdh.common.model.Severity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Mutable server-side state of an incident. Only touched while holding the manager's lock. */
final class IncidentState {
    final long id;
    final String roomId;
    final Category category;
    final Instant createdAt;
    final List<Report> reports = new ArrayList<>();
    IncidentStatus status = IncidentStatus.OPEN;
    Instant lastReportAt;
    Instant resolvedAt;
    String assignedTo;

    IncidentState(long id, String roomId, Category category, Instant createdAt) {
        this.id = id;
        this.roomId = roomId;
        this.category = category;
        this.createdAt = createdAt;
        this.lastReportAt = createdAt;
    }

    boolean isActive() {
        return status.isActive();
    }

    boolean hasReportFrom(String reporter) {
        for (Report r : reports) {
            if (r.getReporter().equalsIgnoreCase(reporter)) {
                return true;
            }
        }
        return false;
    }

    void addReport(Report report) {
        reports.add(report);
        lastReportAt = report.getReportedAt();
    }

    Severity severity() {
        return Severity.of(reports.size(), category);
    }

    Incident toDto() {
        return new Incident(id, roomId, category, status, severity(), createdAt,
                lastReportAt, resolvedAt, assignedTo, reports);
    }
}
