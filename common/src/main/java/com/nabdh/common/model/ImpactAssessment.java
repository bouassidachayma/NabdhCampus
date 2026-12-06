package com.nabdh.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Which classes are affected by an incident and where they could move. */
public final class ImpactAssessment implements Serializable {
    private static final long serialVersionUID = 1L;

    private final Incident incident;
    private final List<AffectedSession> affected;
    private final Instant generatedAt;

    public ImpactAssessment(Incident incident, List<AffectedSession> affected, Instant generatedAt) {
        this.incident = incident;
        this.affected = Collections.unmodifiableList(new ArrayList<>(affected));
        this.generatedAt = generatedAt;
    }

    public Incident getIncident() { return incident; }
    public List<AffectedSession> getAffected() { return affected; }
    public Instant getGeneratedAt() { return generatedAt; }

    public int getStudentsImpacted() {
        int total = 0;
        for (AffectedSession a : affected) {
            total += a.getSession().getStudents();
        }
        return total;
    }
}
