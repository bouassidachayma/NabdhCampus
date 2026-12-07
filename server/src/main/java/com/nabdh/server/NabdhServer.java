package com.nabdh.server;

import com.nabdh.common.JmsConstants;
import com.nabdh.common.model.DeviceStatus;
import com.nabdh.common.rmi.IIncidentService;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.catalog.CampusClock;
import com.nabdh.server.heartbeat.HeartbeatMonitor;
import com.nabdh.server.incident.IncidentEventBus;
import com.nabdh.server.incident.IncidentManager;
import com.nabdh.server.jms.EmbeddedBroker;
import com.nabdh.server.jms.JmsEventPublisher;
import com.nabdh.server.operator.OperatorServer;
import com.nabdh.server.operator.TlsSupport;
import com.nabdh.server.rmi.CallbackRegistry;
import com.nabdh.server.rmi.IncidentServiceImpl;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.net.ServerSocketFactory;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.time.Clock;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Entry point of the Nabdh Campus server. Starts, in this order:
 *
 * 1. the embedded JMS broker (ActiveMQ) and the JMS publisher,
 * 2. the business objects, the UDP heartbeat monitor and the TCP operator room,
 * 3. the RMI registry, with the remote service bound through JNDI (jndi.properties).
 *
 * Options: -Dnabdh.registryPort=1099  -Dnabdh.objectPort=0  -Dnabdh.jmsPort=61616  -Dnabdh.jms=false
 *          -Dnabdh.operatorPort=5000  -Dnabdh.tls=true  -Dnabdh.udpPort=9876  -Dnabdh.demoTime="MONDAY 09:30"
 *          -Djava.rmi.server.hostname=<server IP>  (needed when clients are on other machines)
 */
public final class NabdhServer {

    private NabdhServer() { }

    public static void main(String[] args) throws Exception {
        System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tT %4$-7s %3$s - %5$s%n");
        final Logger log = Logger.getLogger(NabdhServer.class.getName());

        int registryPort = Integer.getInteger("nabdh.registryPort", 1099);
        int objectPort = Integer.getInteger("nabdh.objectPort", 0);
        int jmsPort = Integer.getInteger("nabdh.jmsPort", JmsConstants.DEFAULT_BROKER_PORT);
        int operatorPort = Integer.getInteger("nabdh.operatorPort", 5000);
        int udpPort = Integer.getInteger("nabdh.udpPort", 9876);
        boolean jmsEnabled = Boolean.parseBoolean(System.getProperty("nabdh.jms", "true"));
        boolean tlsEnabled = Boolean.parseBoolean(System.getProperty("nabdh.tls", "true"));

        Clock clock = CampusClock.create();
        CampusCatalog catalog = CampusCatalog.demo();
        IncidentEventBus bus = new IncidentEventBus();

        // --- JMS: embedded broker + publisher listening to the event bus
        EmbeddedBroker broker = null;
        JmsEventPublisher publisher = null;
        if (jmsEnabled) {
            try {
                broker = new EmbeddedBroker(jmsPort);
                broker.start();
                publisher = new JmsEventPublisher(catalog);
                bus.subscribe(publisher);
                log.info("JMS broker started on tcp://0.0.0.0:" + jmsPort);
            } catch (Exception | LinkageError e) {
                log.severe("JMS broker could not start (port " + jmsPort + " already in use?): " + e.getMessage()
                        + " - continuing without JMS");
                broker = null;
                publisher = null;
            }
        }

        // --- business logic, RMI callbacks
        CallbackRegistry callbacks = new CallbackRegistry();
        bus.subscribe(callbacks);
        IncidentManager manager = new IncidentManager(catalog, clock, bus);

        // --- UDP heartbeats
        HeartbeatMonitor monitor = new HeartbeatMonitor(manager, catalog, clock, udpPort);
        Supplier<List<DeviceStatus>> devices = Collections::emptyList;
        try {
            monitor.start();
            devices = monitor::snapshot;
        } catch (Exception e) {
            log.severe("UDP monitor could not start on port " + udpPort + ": " + e.getMessage());
            monitor = null;
        }

        // --- TCP operator room
        OperatorServer operators = null;
        try {
            // TLS by default. If TLS is requested but cannot be set up, the room stays closed
            // instead of silently falling back to clear text.
            ServerSocketFactory factory = tlsEnabled ? TlsSupport.serverSocketFactory() : ServerSocketFactory.getDefault();
            operators = new OperatorServer(operatorPort, manager, devices, factory);
            operators.start();
            bus.subscribe(operators);
        } catch (Exception e) {
            log.severe("Operator room could not start on port " + operatorPort + ": " + e.getMessage());
            operators = null;
        }

        // --- RMI + JNDI
        final IncidentServiceImpl service = new IncidentServiceImpl(manager, callbacks, devices, objectPort);

        // Keep a strong reference: a garbage-collected registry would silently disappear.
        final Registry registry = LocateRegistry.createRegistry(registryPort);

        final Context jndi = new InitialContext();   // reads jndi.properties from the classpath
        jndi.rebind(IIncidentService.JNDI_NAME, service);

        final EmbeddedBroker brokerRef = broker;
        final JmsEventPublisher publisherRef = publisher;
        final HeartbeatMonitor monitorRef = monitor;
        final OperatorServer operatorsRef = operators;
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    jndi.unbind(IIncidentService.JNDI_NAME);
                    jndi.close();
                    UnicastRemoteObject.unexportObject(service, true);
                    UnicastRemoteObject.unexportObject(registry, true);
                    if (operatorsRef != null) {
                        operatorsRef.close();
                    }
                    if (monitorRef != null) {
                        monitorRef.close();
                    }
                    if (publisherRef != null) {
                        publisherRef.close();
                    }
                    if (brokerRef != null) {
                        brokerRef.close();
                    }
                } catch (Exception e) {
                    log.warning("Error while shutting down: " + e.getMessage());
                }
            }
        }, "nabdh-shutdown"));

        log.info("Nabdh Campus server ready.");
        log.info("RMI registry on port " + registryPort + ", service bound in JNDI as '"
                + IIncidentService.JNDI_NAME + "' (" + jndi.getEnvironment().get(Context.PROVIDER_URL) + ")");
        log.info("Campus time: " + java.time.LocalDateTime.now(clock).withNano(0));
        Thread.currentThread().join();   // keep the JVM alive
    }
}
