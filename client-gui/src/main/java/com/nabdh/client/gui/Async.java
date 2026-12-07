package com.nabdh.client.gui;

import com.nabdh.common.NabdhException;

import javax.swing.SwingUtilities;
import java.rmi.RemoteException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Runs remote calls off the Swing thread and delivers the result back on it. */
final class Async {
    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final ExecutorService IO = Executors.newCachedThreadPool(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "nabdh-gui-io-" + COUNTER.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    });

    private Async() { }

    static <T> void run(final Callable<T> task, final Consumer<T> ok, final Consumer<Exception> fail) {
        IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final T result = task.call();
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            ok.accept(result);
                        }
                    });
                } catch (final Exception e) {
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            fail.accept(e);
                        }
                    });
                }
            }
        });
    }

    static void background(Runnable task) {
        IO.execute(task);
    }

    /** User-friendly text for an exception. */
    static String describe(Throwable e) {
        if (e instanceof NabdhException) {
            return e.getMessage();
        }
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        if (e instanceof RemoteException) {
            return "Serveur injoignable (" + root.getClass().getSimpleName() + ")";
        }
        return root.getMessage() != null ? root.getMessage() : root.toString();
    }
}
