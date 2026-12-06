package com.nabdh.server.jms;

import com.nabdh.common.JmsConstants;
import com.nabdh.common.JmsJndiConfig;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.Room;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.incident.IncidentListener;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.util.logging.Logger;

/**
 * Publishes every incident event on the JMS topic (publisher side of publish/subscribe).
 *
 * The ConnectionFactory and the Topic are obtained through JNDI. Messages are persistent with a
 * one-hour time to live, so durable subscribers that were offline still receive them, but stale
 * alerts expire. Besides the text body, each message carries filterable properties (building,
 * room, category, severityLevel...) so subscribers can use message selectors.
 *
 * Called only from the event bus thread; synchronized because a JMS Session is not thread-safe.
 */
public final class JmsEventPublisher implements IncidentListener, AutoCloseable {
    private static final Logger LOG = Logger.getLogger(JmsEventPublisher.class.getName());
    private static final long TIME_TO_LIVE_MS = 60L * 60 * 1000;

    private final CampusCatalog catalog;
    private Connection connection;
    private Session session;
    private MessageProducer producer;

    public JmsEventPublisher(CampusCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public synchronized void onEvent(IncidentEvent event) {
        try {
            ensureConnected();
            String roomId = event.getIncident().getRoomId();
            Room room = catalog.room(roomId).orElse(null);

            TextMessage message = session.createTextMessage(event.getMessage());
            message.setStringProperty(JmsConstants.PROP_EVENT_TYPE, event.getType().name());
            message.setLongProperty(JmsConstants.PROP_INCIDENT_ID, event.getIncident().getId());
            message.setStringProperty(JmsConstants.PROP_ROOM_ID, roomId);
            message.setStringProperty(JmsConstants.PROP_BUILDING, room == null ? "?" : room.getBuilding());
            message.setStringProperty(JmsConstants.PROP_CATEGORY, event.getIncident().getCategory().name());
            message.setIntProperty(JmsConstants.PROP_SEVERITY_LEVEL, event.getIncident().getSeverity().ordinal());
            message.setIntProperty(JmsConstants.PROP_REPORT_COUNT, event.getIncident().getReportCount());
            message.setLongProperty(JmsConstants.PROP_TIMESTAMP, event.getAt().toEpochMilli());
            producer.send(message);
        } catch (JMSException | NamingException e) {
            LOG.warning("JMS publish failed, will reconnect on next event: " + e.getMessage());
            disconnect();
        }
    }

    private void ensureConnected() throws NamingException, JMSException {
        if (connection != null) {
            return;
        }
        Context jndi = new InitialContext(JmsJndiConfig.load());
        try {
            ConnectionFactory factory = (ConnectionFactory) jndi.lookup(JmsConstants.JNDI_CONNECTION_FACTORY);
            Topic topic = (Topic) jndi.lookup(JmsConstants.JNDI_TOPIC);
            connection = factory.createConnection();
            connection.start();
            session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            producer = session.createProducer(topic);
            producer.setDeliveryMode(DeliveryMode.PERSISTENT);
            producer.setTimeToLive(TIME_TO_LIVE_MS);
            LOG.info("JMS publisher connected, topic '" + topic.getTopicName() + "'");
        } finally {
            jndi.close();
        }
    }

    private void disconnect() {
        try {
            if (connection != null) {
                connection.close();
            }
        } catch (JMSException ignored) {
            // already broken
        }
        connection = null;
        session = null;
        producer = null;
    }

    @Override
    public synchronized void close() {
        disconnect();
    }
}
