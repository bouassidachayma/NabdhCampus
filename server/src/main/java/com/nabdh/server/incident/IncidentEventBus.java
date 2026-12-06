package com.nabdh.server.incident;

import com.nabdh.common.model.IncidentEvent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Publishes events to listeners on one dedicated thread, so reporting a problem never waits for
 * a slow client or broker and events keep their order.
 */
public final class IncidentEventBus implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(IncidentEventBus.class.getName());

    private final List<IncidentListener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(Threads.daemon("nabdh-events"));

    public void subscribe(IncidentListener listener) {
        listeners.add(listener);
    }

    public void publish(final IncidentEvent event) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                for (IncidentListener l : listeners) {
                    try {
                        l.onEvent(event);
                    } catch (RuntimeException e) {
                        LOG.log(Level.WARNING, "Listener failed for " + event, e);
                    }
                }
            }
        });
    }

    @Override
    public void close() {
        executor.shutdown();
    }
}
