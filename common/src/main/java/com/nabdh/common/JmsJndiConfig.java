package com.nabdh.common;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Loads jndi-jms.properties: the JNDI environment describing the JMS resources
 * (ActiveMQ context factory, broker URL, connection factory name, topic name).
 * The broker URL can be overridden with -Dnabdh.jms.url=tcp://host:61616.
 */
public final class JmsJndiConfig {

    private static final String RESOURCE = "/jndi-jms.properties";

    private JmsJndiConfig() { }

    public static Properties load() {
        Properties props = new Properties();
        try (InputStream in = JmsJndiConfig.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " not found on the classpath");
            }
            props.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + RESOURCE, e);
        }
        String override = System.getProperty("nabdh.jms.url");
        if (override != null && !override.trim().isEmpty()) {
            props.setProperty("java.naming.provider.url", override.trim());
        }
        return props;
    }
}
