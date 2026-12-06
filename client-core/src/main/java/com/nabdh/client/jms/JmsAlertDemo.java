package com.nabdh.client.jms;

import com.nabdh.common.model.Severity;

import java.util.Locale;

/**
 * Console subscriber to watch the live alerts and try message selectors.
 *
 * Usage: JmsAlertDemo &lt;clientId&gt; [building|ALL] [minSeverity|ALL] [--forget]
 *   JmsAlertDemo studentB B          only building B
 *   JmsAlertDemo chief ALL HIGH      everything, but only HIGH and CRITICAL incidents
 * Stop it (Ctrl+C) and restart it with the same clientId: the alerts missed in between are delivered.
 * --forget deletes the durable subscription when the program ends.
 */
public final class JmsAlertDemo {

    private JmsAlertDemo() { }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.out.println("Usage: JmsAlertDemo <clientId> [building|ALL] [minSeverity|ALL] [--forget]");
            return;
        }
        String clientId = args[0];
        String building = args.length > 1 && !"ALL".equalsIgnoreCase(args[1]) ? args[1] : null;
        Severity min = args.length > 2 && !"ALL".equalsIgnoreCase(args[2])
                ? Severity.valueOf(args[2].toUpperCase(Locale.ROOT)) : null;
        final boolean forget = args.length > 3 && "--forget".equals(args[3]);

        final JmsAlertSubscriber subscriber = new JmsAlertSubscriber(clientId,
                AlertFilter.selector(building, min), new JmsAlertSubscriber.AlertListener() {
                    @Override
                    public void onAlert(Alert alert) {
                        System.out.println("ALERT " + alert);
                    }
                });
        subscriber.start();
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                if (forget) {
                    subscriber.unsubscribeAndClose();
                } else {
                    subscriber.close();
                }
            }
        }));
        System.out.println("Waiting for alerts (Ctrl+C to stop)...");
        Thread.currentThread().join();
    }
}
