package com.nabdh.common.model;

/** Severity of an incident, derived from the number of distinct reports. */
public enum Severity {
    LOW("Faible"),
    MEDIUM("Moyenne"),
    HIGH("Élevée"),
    CRITICAL("Critique");

    private final String label;

    Severity(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 1-2 reports: LOW, 3-4: MEDIUM, 5-9: HIGH, 10+: CRITICAL. Whole-room problems start at MEDIUM. */
    public static Severity of(int reportCount, Category category) {
        Severity s;
        if (reportCount >= 10) {
            s = CRITICAL;
        } else if (reportCount >= 5) {
            s = HIGH;
        } else if (reportCount >= 3) {
            s = MEDIUM;
        } else {
            s = LOW;
        }
        if (category.blocksWholeRoom() && s == LOW) {
            s = MEDIUM;
        }
        return s;
    }

    @Override
    public String toString() {
        return label;
    }
}
