package com.nabdh.common;

/** Names shared by the JMS publisher (server) and the subscribers (clients). */
public final class JmsConstants {

    private JmsConstants() { }

    /** JNDI names declared in jndi-jms.properties. */
    public static final String JNDI_CONNECTION_FACTORY = "ConnectionFactory";
    public static final String JNDI_TOPIC = "IncidentTopic";

    /** Message properties. All of them can be used in a JMS message selector. */
    public static final String PROP_EVENT_TYPE = "eventType";
    public static final String PROP_INCIDENT_ID = "incidentId";
    public static final String PROP_ROOM_ID = "roomId";
    public static final String PROP_BUILDING = "building";
    public static final String PROP_CATEGORY = "category";
    public static final String PROP_SEVERITY_LEVEL = "severityLevel";   // 0=LOW .. 3=CRITICAL
    public static final String PROP_REPORT_COUNT = "reportCount";
    public static final String PROP_TIMESTAMP = "timestamp";

    public static final int DEFAULT_BROKER_PORT = 61616;
}
