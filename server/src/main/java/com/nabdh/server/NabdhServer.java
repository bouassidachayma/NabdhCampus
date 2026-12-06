package com.nabdh.server;

import com.nabdh.common.rmi.IIncidentService;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.catalog.CampusClock;
import com.nabdh.server.incident.IncidentEventBus;
import com.nabdh.server.incident.IncidentManager;
import com.nabdh.server.rmi.CallbackRegistry;
import com.nabdh.server.rmi.IncidentServiceImpl;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.rmi.NoSuchObjectException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.time.Clock;
import java.util.logging.Logger;

/**
 * Entry point of the Nabdh Campus server.
 *
 * 1. starts the RMI registry, 2. creates the business objects, 3. binds the remote service
 * through JNDI (provider configured in jndi.properties) instead of using Naming directly.
 *
 * Options: -Dnabdh.registryPort=1099  -Dnabdh.objectPort=0  -Dnabdh.demoTime="MONDAY 09:30"
 *          -Djava.rmi.server.hostname=<server IP>  (needed when clients are on other machines)
 */
public final class NabdhServer {

    private NabdhServer() { }

    public static void main(String[] args) throws Exception {
        System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tT %4$-7s %3$s - %5$s%n");
        Logger log = Logger.getLogger(NabdhServer.class.getName());

        int registryPort = Integer.getInteger("nabdh.registryPort", 1099);
        int objectPort = Integer.getInteger("nabdh.objectPort", 0);

        Clock clock = CampusClock.create();
        IncidentEventBus bus = new IncidentEventBus();
        CallbackRegistry callbacks = new CallbackRegistry();
        bus.subscribe(callbacks);
        IncidentManager manager = new IncidentManager(CampusCatalog.demo(), clock, bus);
        final IncidentServiceImpl service = new IncidentServiceImpl(manager, callbacks, objectPort);

        // Keep a strong reference: a garbage-collected registry would silently disappear.
        final Registry registry = LocateRegistry.createRegistry(registryPort);

        final Context jndi = new InitialContext();   // reads jndi.properties from the classpath
        jndi.rebind(IIncidentService.JNDI_NAME, service);

        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    jndi.unbind(IIncidentService.JNDI_NAME);
                    jndi.close();
                    UnicastRemoteObject.unexportObject(service, true);
                    UnicastRemoteObject.unexportObject(registry, true);
                } catch (NamingException | NoSuchObjectException ignored) {
                    // shutting down anyway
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
