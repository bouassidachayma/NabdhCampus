package com.nabdh.server.demo;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.Incident;
import com.nabdh.common.rmi.IIncidentService;

import javax.naming.InitialContext;

/**
 * Simulates a wave of students reporting problems all over the campus (through RMI).
 * Usage: SimulateStudents [count] [namePrefix]   (default: 20 students, random prefix)
 */
public final class SimulateStudents {

    private static final String[] HOT_ROOMS = {"A-101", "B-LAB2", "C-LAB1", "A-201", "B-LAB3"};
    private static final Category[] HOT_CATEGORIES = {
        Category.PROJECTOR, Category.NETWORK, Category.COMPUTER, Category.AIR_CONDITIONING, Category.ELECTRICITY
    };

    private SimulateStudents() { }

    public static void main(String[] args) throws Exception {
        int count = args.length > 0 ? Integer.parseInt(args[0]) : 20;
        String prefix = args.length > 1 ? args[1] : "etu" + (System.currentTimeMillis() % 10000);
        IIncidentService service = (IIncidentService) new InitialContext().lookup(IIncidentService.JNDI_NAME);

        int rejected = 0;
        for (int i = 1; i <= count; i++) {
            int spot = (i * 7) % HOT_ROOMS.length;   // uneven distribution: some rooms get more reports
            try {
                service.reportProblem(prefix + "-" + i, HOT_ROOMS[spot], HOT_CATEGORIES[spot], "Signalement simulé");
            } catch (NabdhException e) {
                rejected++;
                System.out.println("Rejected: " + e.getMessage());
            }
            Thread.sleep(150);   // small pause so alerts can be watched live
        }
        System.out.println(count + " students simulated (" + rejected + " rejected). Active incidents:");
        for (Incident incident : service.listIncidents(true)) {
            System.out.println(" * " + incident);
        }
    }
}
