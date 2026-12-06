package com.nabdh.server.incident;

import com.nabdh.common.model.IncidentEvent;

/** Observer of incident events (RMI callbacks now, the JMS publisher later). */
public interface IncidentListener {
    void onEvent(IncidentEvent event);
}
