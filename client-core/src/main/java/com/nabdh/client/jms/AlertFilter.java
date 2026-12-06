package com.nabdh.client.jms;

import com.nabdh.common.JmsConstants;
import com.nabdh.common.model.Severity;

/**
 * Builds JMS message selectors (SQL-92 syntax). The broker applies the selector, so the client
 * only receives the alerts it asked for.
 */
public final class AlertFilter {

    private AlertFilter() { }

    /**
     * @param building    only this building (e.g. "B"), or null for all buildings
     * @param minSeverity only incidents at least this severe, or null for all
     * @return a selector, or null when nothing is filtered
     */
    public static String selector(String building, Severity minSeverity) {
        StringBuilder sb = new StringBuilder();
        if (building != null && !building.trim().isEmpty()) {
            sb.append(JmsConstants.PROP_BUILDING).append(" = '").append(building.trim().replace("'", "''")).append("'");
        }
        if (minSeverity != null && minSeverity != Severity.LOW) {
            if (sb.length() > 0) {
                sb.append(" AND ");
            }
            sb.append(JmsConstants.PROP_SEVERITY_LEVEL).append(" >= ").append(minSeverity.ordinal());
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
