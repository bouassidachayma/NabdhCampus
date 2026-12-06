package com.nabdh.common.model;

import java.io.Serializable;
import java.time.Instant;

/** A single student report attached to an incident (immutable). */
public final class Report implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String reporter;
    private final String description;
    private final Instant reportedAt;

    public Report(String reporter, String description, Instant reportedAt) {
        this.reporter = reporter;
        this.description = description;
        this.reportedAt = reportedAt;
    }

    public String getReporter() { return reporter; }
    public String getDescription() { return description; }
    public Instant getReportedAt() { return reportedAt; }
}
