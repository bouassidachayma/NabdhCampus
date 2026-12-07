package com.nabdh.client.jms;

import com.nabdh.common.model.Severity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AlertFilterTest {

    @Test
    void noFilterMeansNoSelector() {
        assertNull(AlertFilter.selector(null, null));
        assertNull(AlertFilter.selector("  ", Severity.LOW));
    }

    @Test
    void buildingAndSeverityAreCombined() {
        assertEquals("building = 'B'", AlertFilter.selector("B", null));
        assertEquals("severityLevel >= 2", AlertFilter.selector(null, Severity.HIGH));
        assertEquals("building = 'B' AND severityLevel >= 1", AlertFilter.selector("B", Severity.MEDIUM));
    }

    @Test
    void quotesInTheBuildingNameCannotInjectSelectorSyntax() {
        assertEquals("building = 'x'' OR ''1''=''1'", AlertFilter.selector("x' OR '1'='1", null));
    }
}
