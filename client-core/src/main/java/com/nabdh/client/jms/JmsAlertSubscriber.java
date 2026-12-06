package com.nabdh.client.jms;

import com.nabdh.common.JmsConstants;
import com.nabdh.common.JmsJndiConfig;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.Severity;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.JMSException;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.time.Instant;
import java.util.logging.Logger;

/**
 * Subscriber side of publish/subscribe, with a DURABLE subscription: if the client is closed or
 * crashes, the broker keeps the alerts and delivers them when the same clientId reconnects.
 * Messages arrive asynchronously through a MessageListener.
 */
public final class JmsAlertSubscriber implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(JmsAlertSubscriber.class.getName());

    /** Callback for received alerts (called on a JMS thread). */
    public interface AlertListener {
        void onAlert(Alert alert);
    }

    private final String clientId;
    private final String selector;
    private final AlertListener listener;
    private Connection connection;
    private Session session;
    private MessageConsumer consumer;

    /**
     * @param clientId unique name of this client: it identifies the durable subscription
     * @param selector JMS selector (see {@link AlertFilter}), or null to receive everything
     */
    public JmsAlertSubscriber(String clientId, String selector, AlertListener listener) {
        this.clientId = clientId;
        this.selector = selector;
        this.listener = listener;
    }

    public void start() throws NamingException, JMSException {
        Context jndi = new InitialContext(JmsJndiConfig.load());
        try {
            ConnectionFactory factory = (ConnectionFactory) jndi.lookup(JmsConstants.JNDI_CONNECTION_FACTORY);
            Topic topic = (Topic) jndi.lookup(JmsConstants.JNDI_TOPIC);
            connection = factory.createConnection();
            connection.setClientID(clientId);   // must be set before anything else
            connection.setExceptionListener(e -> LOG.warning("JMS connection problem: " + e.getMessage()));
            session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            consumer = session.createDurableSubscriber(topic, clientId, selector, false);
            consumer.setMessageListener(this::onMessage);   // asynchronous reception
            connection.start();   // messages start flowing now
            LOG.info("Subscribed as '" + clientId + "', selector: " + (selector == null ? "(none)" : selector));
        } finally {
            jndi.close();
        }
    }

    private void onMessage(Message message) {
        try {
            TextMessage m = (TextMessage) message;
            Alert alert = new Alert(
                    IncidentEvent.Type.valueOf(m.getStringProperty(JmsConstants.PROP_EVENT_TYPE)),
                    m.getLongProperty(JmsConstants.PROP_INCIDENT_ID),
                    m.getStringProperty(JmsConstants.PROP_ROOM_ID),
                    m.getStringProperty(JmsConstants.PROP_BUILDING),
                    Category.valueOf(m.getStringProperty(JmsConstants.PROP_CATEGORY)),
                    Severity.values()[m.getIntProperty(JmsConstants.PROP_SEVERITY_LEVEL)],
                    m.getIntProperty(JmsConstants.PROP_REPORT_COUNT),
                    m.getText(),
                    Instant.ofEpochMilli(m.getLongProperty(JmsConstants.PROP_TIMESTAMP)));
            listener.onAlert(alert);
        } catch (JMSException | RuntimeException e) {
            LOG.warning("Unreadable alert ignored: " + e);
        }
    }

    /** Disconnects but KEEPS the durable subscription: missed alerts wait for the next start(). */
    @Override
    public void close() {
        try {
            if (connection != null) {
                connection.close();
            }
        } catch (JMSException e) {
            LOG.warning("Error while closing: " + e.getMessage());
        }
        connection = null;
    }

    /** Disconnects AND deletes the durable subscription (the broker forgets the backlog). */
    public void unsubscribeAndClose() {
        try {
            if (consumer != null) {
                consumer.close();
                session.unsubscribe(clientId);
            }
        } catch (JMSException e) {
            LOG.warning("Cannot delete the subscription: " + e.getMessage());
        }
        close();
    }
}
