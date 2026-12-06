package com.nabdh.server.jms;

import org.apache.activemq.broker.BrokerService;

/**
 * ActiveMQ broker running inside the server JVM. In-memory store: durable subscribers keep
 * their missed messages as long as the server is running.
 */
public final class EmbeddedBroker implements AutoCloseable {

    private final BrokerService broker = new BrokerService();
    private final int port;

    public EmbeddedBroker(int port) throws Exception {
        this.port = port;
        broker.setBrokerName("nabdh-broker");
        broker.setPersistent(false);
        broker.setUseJmx(false);
        broker.setSchedulerSupport(false);
        broker.setUseShutdownHook(false);
        broker.addConnector("tcp://0.0.0.0:" + port);   // listen on all interfaces
    }

    public void start() throws Exception {
        broker.start();
        broker.waitUntilStarted();
    }

    public int getPort() {
        return port;
    }

    @Override
    public void close() throws Exception {
        broker.stop();
        broker.waitUntilStopped();
    }
}
