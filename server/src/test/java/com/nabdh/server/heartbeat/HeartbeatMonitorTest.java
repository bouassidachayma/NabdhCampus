package com.nabdh.server.heartbeat;

import com.nabdh.common.model.DeviceStatus;
import com.nabdh.common.model.Incident;
import com.nabdh.server.TestClock;
import com.nabdh.server.catalog.CampusCatalog;
import com.nabdh.server.incident.IncidentEventBus;
import com.nabdh.server.incident.IncidentManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeartbeatMonitorTest {
    private TestClock clock;
    private IncidentEventBus bus;
    private IncidentManager manager;
    private HeartbeatMonitor monitor;

    @BeforeEach
    void setUp() {
        clock = new TestClock();
        bus = new IncidentEventBus();
        CampusCatalog catalog = CampusCatalog.demo();
        manager = new IncidentManager(catalog, clock, bus);
        monitor = new HeartbeatMonitor(manager, catalog, clock, 0);   // never started: handle() is called directly
    }

    @AfterEach
    void tearDown() {
        bus.close();
    }

    @Test
    void aValidHeartbeatRegistersTheDevice() {
        monitor.handle("HB|NET-B2|B-LAB2|NETWORK|1000");
        List<DeviceStatus> devices = monitor.snapshot();
        assertEquals(1, devices.size());
        assertEquals("NET-B2", devices.get(0).getDeviceId());
        assertTrue(devices.get(0).isUp());
    }

    @Test
    void malformedOrUnknownDatagramsAreIgnored() {
        String[] bad = {
            "", "junk", "HB|only|three|fields", "HB|X|Z-999|NETWORK|1000", "HB|bad id|B-LAB2|NETWORK|1000",
            "HB|D|B-LAB2|NOPE|1000", "HB|D|B-LAB2|NETWORK|abc", "HB|D|B-LAB2|NETWORK|5", "HB|D|B-LAB2|NETWORK|99999999",
            "HB|D|B-LAB2|NETWORK|1000|extra", "XX|D|B-LAB2|NETWORK|1000"
        };
        for (String payload : bad) {
            monitor.handle(payload);
        }
        assertTrue(monitor.snapshot().isEmpty());
    }

    @Test
    void silenceShorterThanThreeBeatsRaisesNothing() throws Exception {
        monitor.handle("HB|NET-B2|B-LAB2|NETWORK|1000");
        clock.advance(Duration.ofMillis(2900));
        monitor.checkDevices();
        assertTrue(manager.list(true).isEmpty());
        assertTrue(monitor.snapshot().get(0).isUp());
    }

    @Test
    void threeMissedBeatsOpenExactlyOneIncidentPerOutage() throws Exception {
        monitor.handle("HB|NET-B2|B-LAB2|NETWORK|1000");
        clock.advance(Duration.ofMillis(3100));
        monitor.checkDevices();
        monitor.checkDevices();   // a second check must not raise a second report
        List<Incident> incidents = manager.list(true);
        assertEquals(1, incidents.size());
        assertEquals("B-LAB2", incidents.get(0).getRoomId());
        assertEquals("capteur-NET-B2", incidents.get(0).getReports().get(0).getReporter());
        assertFalse(monitor.snapshot().get(0).isUp());

        monitor.handle("HB|NET-B2|B-LAB2|NETWORK|1000");   // the device comes back
        assertTrue(monitor.snapshot().get(0).isUp());
        assertEquals(1, manager.list(true).size());
    }

    @Test
    void aSensorReportMergesWithStudentReports() throws Exception {
        manager.reportProblem("sara", "B-LAB2", com.nabdh.common.model.Category.NETWORK, "pas de réseau");
        monitor.handle("HB|NET-B2|B-LAB2|NETWORK|1000");
        clock.advance(Duration.ofMillis(3100));
        monitor.checkDevices();
        List<Incident> incidents = manager.list(true);
        assertEquals(1, incidents.size());
        assertEquals(2, incidents.get(0).getReportCount());
    }

    @Test
    void theNumberOfDevicesIsBounded() {
        for (int i = 0; i < 300; i++) {
            monitor.handle("HB|SPAM" + i + "|A-101|PROJECTOR|1000");
        }
        assertEquals(200, monitor.snapshot().size());
    }
}
