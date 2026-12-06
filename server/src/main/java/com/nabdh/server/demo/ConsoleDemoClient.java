package com.nabdh.server.demo;

import com.nabdh.common.model.AffectedSession;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.RoomSuggestion;
import com.nabdh.common.rmi.IClientCallback;
import com.nabdh.common.rmi.IIncidentService;

import javax.naming.InitialContext;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;

/**
 * Console client used to test the server end to end: JNDI lookup, remote calls, and RMI callbacks.
 * Start NabdhServer first (ideally with -Dnabdh.demoTime="MONDAY 09:30").
 */
public final class ConsoleDemoClient {

    /** Remote object living in the client: the server calls it back when something happens. */
    private static final class PrintingCallback extends UnicastRemoteObject implements IClientCallback {
        private static final long serialVersionUID = 1L;

        PrintingCallback() throws RemoteException {
            super(0);
        }

        @Override
        public void onIncidentEvent(IncidentEvent event) {
            System.out.println("   >> CALLBACK " + event);
        }
    }

    private ConsoleDemoClient() { }

    public static void main(String[] args) throws Exception {
        IIncidentService service = (IIncidentService) new InitialContext().lookup(IIncidentService.JNDI_NAME);
        System.out.println("JNDI lookup OK, " + service.listRooms().size() + " rooms on the campus");

        PrintingCallback callback = new PrintingCallback();
        service.registerCallback(callback);

        System.out.println("\n--- 5 students report the same projector in B-LAB1 ---");
        Incident incident = null;
        for (int i = 1; i <= 5; i++) {
            incident = service.reportProblem("etudiant" + i, "B-LAB1", Category.PROJECTOR, "Pas d'image");
            System.out.println(incident);
        }

        System.out.println("\n--- duplicate report by the same student is rejected ---");
        try {
            service.reportProblem("etudiant1", "B-LAB1", Category.PROJECTOR, "encore");
        } catch (Exception e) {
            System.out.println("Rejected: " + e.getMessage());
        }

        System.out.println("\n--- impact assessment ---");
        ImpactAssessment impact = service.assess(incident.getId());
        System.out.println(impact.getAffected().size() + " class(es) affected, "
                + impact.getStudentsImpacted() + " students");
        for (AffectedSession a : impact.getAffected()) {
            System.out.println(" * " + a.getSession());
            for (RoomSuggestion s : a.getSuggestions()) {
                System.out.println("     -> " + s);
            }
        }

        System.out.println("\n--- technician takes it, then resolves it ---");
        System.out.println(service.assign(incident.getId(), "Technicien Karim"));
        System.out.println(service.resolve(incident.getId()));

        Thread.sleep(500);   // let the last callbacks arrive
        service.unregisterCallback(callback);
        UnicastRemoteObject.unexportObject(callback, true);
        System.out.println("\nActive incidents left: " + service.listIncidents(true).size());
    }
}
