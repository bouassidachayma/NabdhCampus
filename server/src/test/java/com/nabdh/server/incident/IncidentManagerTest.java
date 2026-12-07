package com.nabdh.server.incident;

import com.nabdh.common.NabdhException;
import com.nabdh.common.NabdhException.Code;
import com.nabdh.common.model.AffectedSession;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.IncidentStatus;
import com.nabdh.common.model.RoomSuggestion;
import com.nabdh.common.model.Severity;
import com.nabdh.server.TestClock;
import com.nabdh.server.catalog.CampusCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncidentManagerTest {
    private TestClock clock;
    private IncidentEventBus bus;
    private List<IncidentEvent> events;
    private IncidentManager manager;

    @BeforeEach
    void setUp() {
        clock = new TestClock();
        bus = new IncidentEventBus();
        events = Collections.synchronizedList(new ArrayList<IncidentEvent>());
        bus.subscribe(events::add);
        manager = new IncidentManager(CampusCatalog.demo(), clock, bus);
    }

    @AfterEach
    void tearDown() {
        bus.close();
    }

    private Incident report(String who, String room, Category category) throws NabdhException {
        return manager.reportProblem(who, room, category, "test");
    }

    private void awaitEvents(int expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (events.size() < expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        assertEquals(expected, events.size(), "number of published events");
    }

    @Test
    void reportsOnSameRoomAndCategoryAreMerged() throws Exception {
        Incident first = report("sara", "A-101", Category.PROJECTOR);
        clock.advance(Duration.ofMinutes(14));
        Incident second = report("ali", "A-101", Category.PROJECTOR);
        assertEquals(first.getId(), second.getId());
        assertEquals(2, second.getReportCount());
    }

    @Test
    void mergeWindowSlidesWithTheLastReport() throws Exception {
        Incident first = report("a", "A-101", Category.PROJECTOR);
        clock.advance(Duration.ofMinutes(14));
        report("b", "A-101", Category.PROJECTOR);
        clock.advance(Duration.ofMinutes(14));   // 28 min after the first, 14 after the last
        assertEquals(first.getId(), report("c", "A-101", Category.PROJECTOR).getId());
    }

    @Test
    void reportAfterTheWindowOpensANewIncident() throws Exception {
        Incident first = report("a", "A-101", Category.PROJECTOR);
        clock.advance(Duration.ofMinutes(16));
        assertNotEquals(first.getId(), report("b", "A-101", Category.PROJECTOR).getId());
    }

    @Test
    void differentCategoryOrRoomMakesADifferentIncident() throws Exception {
        long a = report("a", "A-101", Category.PROJECTOR).getId();
        long b = report("a", "A-101", Category.NETWORK).getId();
        long c = report("a", "A-102", Category.PROJECTOR).getId();
        assertEquals(3, new java.util.HashSet<>(java.util.Arrays.asList(a, b, c)).size());
    }

    @Test
    void sameStudentCannotReportTwiceOnTheSameIncident() throws Exception {
        report("Sara", "A-101", Category.PROJECTOR);
        NabdhException e = assertThrows(NabdhException.class, () -> report("sara", "A-101", Category.PROJECTOR));
        assertEquals(Code.DUPLICATE_REPORT, e.getCode());
        assertEquals(1, manager.list(true).get(0).getReportCount());
    }

    @Test
    void invalidRequestsAreRefusedWithAPreciseCode() {
        assertEquals(Code.ROOM_NOT_FOUND, assertThrows(NabdhException.class, () -> report("a", "Z-999", Category.OTHER)).getCode());
        assertEquals(Code.ROOM_NOT_FOUND, assertThrows(NabdhException.class, () -> report("a", null, Category.OTHER)).getCode());
        assertEquals(Code.INVALID_REQUEST, assertThrows(NabdhException.class, () -> report("  ", "A-101", Category.OTHER)).getCode());
        assertEquals(Code.INVALID_REQUEST, assertThrows(NabdhException.class, () -> report("a", "A-101", null)).getCode());
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 201; i++) {
            tooLong.append('x');
        }
        assertEquals(Code.INVALID_REQUEST, assertThrows(NabdhException.class,
                () -> manager.reportProblem("a", "A-101", Category.OTHER, tooLong.toString())).getCode());
        assertEquals(Code.INCIDENT_NOT_FOUND, assertThrows(NabdhException.class, () -> manager.get(999)).getCode());
    }

    @Test
    void severityGrowsWithTheNumberOfReports() throws Exception {
        Severity[] expected = new Severity[11];
        for (int n = 1; n <= 10; n++) {
            Incident i = report("student" + n, "A-101", Category.PROJECTOR);
            expected[n] = i.getSeverity();
        }
        assertEquals(Severity.LOW, expected[1]);
        assertEquals(Severity.LOW, expected[2]);
        assertEquals(Severity.MEDIUM, expected[3]);
        assertEquals(Severity.MEDIUM, expected[4]);
        assertEquals(Severity.HIGH, expected[5]);
        assertEquals(Severity.HIGH, expected[9]);
        assertEquals(Severity.CRITICAL, expected[10]);
    }

    @Test
    void wholeRoomProblemsStartAtMediumSeverity() throws Exception {
        assertEquals(Severity.MEDIUM, report("a", "B-LAB2", Category.ELECTRICITY).getSeverity());
    }

    @Test
    void lifecycleAssignThenResolve() throws Exception {
        Incident i = report("a", "A-101", Category.PROJECTOR);
        Incident assigned = manager.assign(i.getId(), "Karim");
        assertEquals(IncidentStatus.ASSIGNED, assigned.getStatus());
        assertEquals("Karim", assigned.getAssignedTo());
        Incident resolved = manager.resolve(i.getId());
        assertEquals(IncidentStatus.RESOLVED, resolved.getStatus());
        assertNotNull(resolved.getResolvedAt());
        assertEquals(Code.INVALID_STATE, assertThrows(NabdhException.class, () -> manager.resolve(i.getId())).getCode());
        assertEquals(Code.INVALID_STATE, assertThrows(NabdhException.class, () -> manager.assign(i.getId(), "x")).getCode());
    }

    @Test
    void aResolvedIncidentIsNeverReused() throws Exception {
        Incident i = report("a", "A-101", Category.PROJECTOR);
        manager.resolve(i.getId());
        Incident next = report("b", "A-101", Category.PROJECTOR);
        assertNotEquals(i.getId(), next.getId());
        assertEquals(1, next.getReportCount());
    }

    @Test
    void eventsFollowTheLifeOfTheIncident() throws Exception {
        Incident i = report("s1", "A-101", Category.PROJECTOR);   // CREATED
        report("s2", "A-101", Category.PROJECTOR);                // UPDATED (still LOW)
        report("s3", "A-101", Category.PROJECTOR);                // ESCALATED (MEDIUM)
        manager.assign(i.getId(), "Karim");                       // ASSIGNED
        manager.resolve(i.getId());                               // RESOLVED
        awaitEvents(5);
        assertEquals(IncidentEvent.Type.CREATED, events.get(0).getType());
        assertEquals(IncidentEvent.Type.UPDATED, events.get(1).getType());
        assertEquals(IncidentEvent.Type.ESCALATED, events.get(2).getType());
        assertEquals(IncidentEvent.Type.ASSIGNED, events.get(3).getType());
        assertEquals(IncidentEvent.Type.RESOLVED, events.get(4).getType());
    }

    @Test
    void listIsSortedBySeverityThenRecency() throws Exception {
        report("a", "A-102", Category.PROJECTOR);                       // LOW
        for (int n = 1; n <= 5; n++) {
            report("s" + n, "A-101", Category.NETWORK);                 // HIGH
        }
        List<Incident> list = manager.list(true);
        assertEquals(Severity.HIGH, list.get(0).getSeverity());
        assertEquals(Severity.LOW, list.get(1).getSeverity());
    }

    @Test
    void impactListsTodaysRemainingClassesAndNeverSuggestsTheFaultyRoom() throws Exception {
        Incident i = report("a", "B-LAB1", Category.PROJECTOR);
        ImpactAssessment impact = manager.assess(i.getId());
        assertTrue(impact.getAffected().size() > 0, "Monday morning classes expected in B-LAB1");
        for (AffectedSession a : impact.getAffected()) {
            assertTrue(a.getSession().getEnd().isAfter(java.time.LocalTime.of(9, 30)), "only classes not finished yet");
            for (RoomSuggestion s : a.getSuggestions()) {
                assertNotEquals("B-LAB1", s.getRoom().getId());
                assertTrue(s.getRoom().hasEquipment(Category.PROJECTOR));
            }
        }
    }

    @Test
    void resolvedIncidentHasNoImpact() throws Exception {
        Incident i = report("a", "B-LAB1", Category.PROJECTOR);
        manager.resolve(i.getId());
        assertTrue(manager.assess(i.getId()).getAffected().isEmpty());
    }

    @Test
    void hundredConcurrentReportsMakeExactlyOneIncident() throws Exception {
        final int students = 100;
        ExecutorService pool = Executors.newFixedThreadPool(students);
        final CountDownLatch go = new CountDownLatch(1);
        List<Future<Incident>> futures = new ArrayList<>();
        for (int n = 0; n < students; n++) {
            final String name = "student" + n;
            futures.add(pool.submit(new Callable<Incident>() {
                @Override
                public Incident call() throws Exception {
                    go.await();
                    return report(name, "B-LAB1", Category.PROJECTOR);
                }
            }));
        }
        go.countDown();
        for (Future<Incident> f : futures) {
            f.get();
        }
        pool.shutdown();
        List<Incident> all = manager.list(false);
        assertEquals(1, all.size());
        assertEquals(students, all.get(0).getReportCount());
        assertEquals(Severity.CRITICAL, all.get(0).getSeverity());
        awaitEvents(students);
        long created = 0;
        synchronized (events) {
            for (IncidentEvent e : events) {
                if (e.getType() == IncidentEvent.Type.CREATED) {
                    created++;
                }
            }
        }
        assertEquals(1, created, "exactly one CREATED event");
    }
}
