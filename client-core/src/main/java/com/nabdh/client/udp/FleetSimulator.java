package com.nabdh.client.udp;

import com.nabdh.common.model.Category;

import java.util.ArrayList;
import java.util.List;

/**
 * Simulates a fleet of room devices sending heartbeats.
 * Usage: FleetSimulator [host] [port] [intervalMs] [failingDevice failAfterSec [recoverAfterSec]]
 * Example: FleetSimulator localhost 9876 1000 NET-B2 5 15
 *   NET-B2 goes silent after 5 s (the server opens an incident after 3 missed beats)
 *   and comes back 15 s later.
 */
public final class FleetSimulator {

    private FleetSimulator() { }

    /** The 5 devices of the demo campus (not started yet). */
    public static List<HeartbeatSender> defaultFleet(String host, int port, long interval) {
        List<HeartbeatSender> fleet = new ArrayList<>();
        fleet.add(new HeartbeatSender(host, port, "PRJ-A101", "A-101", Category.PROJECTOR, interval));
        fleet.add(new HeartbeatSender(host, port, "AC-A201", "A-201", Category.AIR_CONDITIONING, interval));
        fleet.add(new HeartbeatSender(host, port, "NET-B1", "B-LAB1", Category.NETWORK, interval));
        fleet.add(new HeartbeatSender(host, port, "NET-B2", "B-LAB2", Category.NETWORK, interval));
        fleet.add(new HeartbeatSender(host, port, "PC-C1", "C-LAB1", Category.COMPUTER, interval));
        return fleet;
    }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 9876;
        long interval = args.length > 2 ? Long.parseLong(args[2]) : 2000;
        String failing = args.length > 3 ? args[3] : null;
        long failAfter = args.length > 4 ? Long.parseLong(args[4]) : 0;
        long recoverAfter = args.length > 5 ? Long.parseLong(args[5]) : 0;

        List<HeartbeatSender> fleet = defaultFleet(host, port, interval);
        for (HeartbeatSender d : fleet) {
            d.start();
        }
        System.out.println(fleet.size() + " devices sending heartbeats every " + interval + " ms to " + host + ":" + port);

        if (failing != null) {
            HeartbeatSender victim = null;
            for (HeartbeatSender d : fleet) {
                if (d.getDeviceId().equals(failing)) {
                    victim = d;
                }
            }
            if (victim == null) {
                System.out.println("Unknown device " + failing);
            } else {
                Thread.sleep(failAfter * 1000);
                victim.stop();
                System.out.println("!! " + failing + " is now SILENT (simulated failure)");
                if (recoverAfter > 0) {
                    Thread.sleep(recoverAfter * 1000);
                    victim.start();
                    System.out.println("OK " + failing + " is back online");
                }
            }
        }
        Thread.currentThread().join();
    }
}
