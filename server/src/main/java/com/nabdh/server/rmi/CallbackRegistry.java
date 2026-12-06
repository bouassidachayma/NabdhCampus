package com.nabdh.server.rmi;

import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.rmi.IClientCallback;
import com.nabdh.server.incident.IncidentListener;
import com.nabdh.server.incident.Threads;

import java.rmi.RemoteException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Logger;

/**
 * Keeps the RMI callbacks of connected clients. Each client has its own single thread, so a dead
 * or slow client never delays the others and each client receives events in order.
 */
public final class CallbackRegistry implements IncidentListener {
    private static final Logger LOG = Logger.getLogger(CallbackRegistry.class.getName());

    private final ConcurrentMap<IClientCallback, ExecutorService> clients = new ConcurrentHashMap<>();

    public void register(IClientCallback callback) {
        clients.computeIfAbsent(callback, k -> Executors.newSingleThreadExecutor(Threads.daemon("nabdh-callback")));
        LOG.info("Client callback registered (" + clients.size() + " connected)");
    }

    public void unregister(IClientCallback callback) {
        ExecutorService executor = clients.remove(callback);
        if (executor != null) {
            executor.shutdownNow();
            LOG.info("Client callback removed (" + clients.size() + " connected)");
        }
    }

    public int size() {
        return clients.size();
    }

    @Override
    public void onEvent(final IncidentEvent event) {
        for (Map.Entry<IClientCallback, ExecutorService> entry : clients.entrySet()) {
            final IClientCallback callback = entry.getKey();
            try {
                entry.getValue().execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            callback.onIncidentEvent(event);
                        } catch (RemoteException e) {
                            LOG.warning("Client unreachable, removing its callback: " + e.getMessage());
                            unregister(callback);
                        }
                    }
                });
            } catch (RejectedExecutionException ignored) {
                // client was unregistered at the same time
            }
        }
    }
}
