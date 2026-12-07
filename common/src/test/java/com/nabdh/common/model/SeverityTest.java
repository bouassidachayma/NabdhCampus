package com.nabdh.common.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeverityTest {

    @Test
    void thresholdsFollowTheReportCount() {
        assertEquals(Severity.LOW, Severity.of(1, Category.PROJECTOR));
        assertEquals(Severity.LOW, Severity.of(2, Category.PROJECTOR));
        assertEquals(Severity.MEDIUM, Severity.of(3, Category.PROJECTOR));
        assertEquals(Severity.HIGH, Severity.of(5, Category.PROJECTOR));
        assertEquals(Severity.CRITICAL, Severity.of(10, Category.PROJECTOR));
        assertEquals(Severity.CRITICAL, Severity.of(500, Category.PROJECTOR));
    }

    @Test
    void wholeRoomProblemsNeverStartBelowMedium() {
        assertEquals(Severity.MEDIUM, Severity.of(1, Category.ELECTRICITY));
        assertEquals(Severity.MEDIUM, Severity.of(1, Category.WATER));
        assertEquals(Severity.HIGH, Severity.of(5, Category.WATER));
    }
}
