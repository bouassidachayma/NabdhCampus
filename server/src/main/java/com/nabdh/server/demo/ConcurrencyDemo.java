package com.nabdh.server.demo;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.catalog.CampusClock;
import com.nabdh.server.incident.IncidentEventBus;
import com.nabdh.server.incident.IncidentListener;
import com.nabdh.server.incident.IncidentManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Proof of thread safety: N students report the same broken projector at the exact same moment.
 * Expected result: exactly ONE incident holding N reports, whatever the thread scheduling.
 * Usage: ConcurrencyDemo [numberOfStudents]   (default 50)
 */
public final class ConcurrencyDemo {

    private ConcurrencyDemo() { }

    public static void main(String[] args) throws Exception {
        final int students = args.length > 0 ? Integer.parseInt(args[0]) : 50;
        final IncidentEventBus bus = new IncidentEventBus();
        final AtomicInteger created = new AtomicInteger();
        final AtomicInteger escalated = new AtomicInteger();
        final AtomicInteger updated = new AtomicInteger();
        bus.subscribe(new IncidentListener() {
            @Override
            public void onEvent(IncidentEvent e) {
                switch (e.getType()) {
                    case CREATED: created.incrementAndGet(); break;
                    case ESCALATED: escalated.incrementAndGet(); break;
                    default: updated.incrementAndGet();
                }
            }
        });
        final IncidentManager manager = new IncidentManager(CampusCatalog.demo(), CampusClock.create(), bus);

        ExecutorService pool = Executors.newFixedThreadPool(students);
        final CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Incident>> futures = new ArrayList<>();
        for (int i = 1; i <= students; i++) {
            final String name = "etudiant" + i;
            futures.add(pool.submit(new Callable<Incident>() {
                @Override
                public Incident call() throws NabdhException, InterruptedException {
                    startSignal.await();   // all threads start together
                    return manager.reportProblem(name, "B-LAB1", Category.PROJECTOR, "Le projecteur ne s'allume pas");
                }
            }));
        }
        System.out.println(students + " students ready, firing all reports at once...");
        startSignal.countDown();
        for (Future<Incident> f : futures) {
            f.get();
        }
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);
        Thread.sleep(300);   // let the event thread drain

        List<Incident> all = manager.list(false);
        System.out.println("Incidents created : " + all.size() + "  (expected 1)");
        Incident only = all.get(0);
        System.out.println("Reports merged    : " + only.getReportCount() + "  (expected " + students + ")");
        System.out.println("Final severity    : " + only.getSeverity());
        System.out.println("Events            : " + created + " created, " + escalated + " escalated, " + updated + " updated");
        boolean ok = all.size() == 1 && only.getReportCount() == students && created.get() == 1;
        System.out.println(ok ? "RESULT: OK - no lost update, no duplicate incident" : "RESULT: FAILED");
        bus.close();
        System.exit(ok ? 0 : 1);
    }
}
