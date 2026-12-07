package com.nabdh.client.gui;

import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.rmi.IClientCallback;
import com.nabdh.common.rmi.IIncidentService;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.Hashtable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Link between the GUI and the server: finds the remote service through JNDI (RMI registry
 * provider) and registers an RMI callback so the server can push incident events.
 */
final class ServerConnection implements AutoCloseable {

    interface EventListener {
        /** Called on an RMI thread. */
        void onEvent(IncidentEvent event);
    }

    /** Remote object living in this JVM, called by the server. */
    private static final class Callback extends UnicastRemoteObject implements IClientCallback {
        private static final long serialVersionUID = 1L;
        private final transient List<EventListener> listeners;

        Callback(List<EventListener> listeners) throws RemoteException {
            super(0);
            this.listeners = listeners;
        }

        @Override
        public void onIncidentEvent(IncidentEvent event) {
            for (EventListener l : listeners) {
                l.onEvent(event);
            }
        }
    }

    private final String host;
    private final int registryPort;
    private final List<EventListener> listeners = new CopyOnWriteArrayList<>();
    private volatile IIncidentService service;
    private Callback callback;

    private ServerConnection(String host, int registryPort) {
        this.host = host;
        this.registryPort = registryPort;
    }

    static ServerConnection connect(String host, int registryPort) throws NamingException, RemoteException {
        ServerConnection c = new ServerConnection(host, registryPort);
        c.open();
        return c;
    }

    private synchronized void open() throws NamingException, RemoteException {
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.rmi.registry.RegistryContextFactory");
        env.put(Context.PROVIDER_URL, "rmi://" + host + ":" + registryPort);
        Context jndi = new InitialContext(env);
        try {
            service = (IIncidentService) jndi.lookup(IIncidentService.JNDI_NAME);
        } finally {
            jndi.close();
        }
        if (callback == null) {
            callback = new Callback(listeners);
        }
        service.registerCallback(callback);
    }

    /** Tries to find the server again (e.g. after a restart). Returns true on success. */
    synchronized boolean reconnect() {
        try {
            open();
            return true;
        } catch (NamingException | RemoteException e) {
            return false;
        }
    }

    IIncidentService service() {
        return service;
    }

    String host() {
        return host;
    }

    void addListener(EventListener l) {
        listeners.add(l);
    }

    @Override
    public synchronized void close() {
        try {
            if (service != null && callback != null) {
                service.unregisterCallback(callback);
            }
        } catch (RemoteException ignored) {
            // server already gone
        }
        try {
            if (callback != null) {
                UnicastRemoteObject.unexportObject(callback, true);
            }
        } catch (java.rmi.NoSuchObjectException ignored) {
            // already unexported
        }
    }
}
