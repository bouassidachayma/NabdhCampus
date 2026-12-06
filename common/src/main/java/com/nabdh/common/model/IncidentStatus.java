package com.nabdh.common.model;

public enum IncidentStatus {
    OPEN("Ouvert"),
    ASSIGNED("Pris en charge"),
    RESOLVED("Résolu");

    private final String label;

    IncidentStatus(String label) {
        this.label = label;
    }

    public boolean isActive() {
        return this != RESOLVED;
    }

    @Override
    public String toString() {
        return label;
    }
}
