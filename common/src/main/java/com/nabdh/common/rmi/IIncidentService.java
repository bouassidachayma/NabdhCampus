package com.nabdh.common.rmi;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.DeviceStatus;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.Room;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/** Remote API of the Nabdh Campus incident service (bound in JNDI as "IncidentService"). */
public interface IIncidentService extends Remote {

    String JNDI_NAME = "IncidentService";

    /**
     * Reports a problem. Reports on the same room and category within 15 minutes are merged
     * into one live incident. Returns the (new or existing) incident.
     */
    Incident reportProblem(String reporter, String roomId, Category category, String description)
            throws RemoteException, NabdhException;

    List<Incident> listIncidents(boolean activeOnly) throws RemoteException;

    Incident getIncident(long incidentId) throws RemoteException, NabdhException;

    Incident assign(long incidentId, String technician) throws RemoteException, NabdhException;

    Incident resolve(long incidentId) throws RemoteException, NabdhException;

    /** Affected classes of an incident and recommended replacement rooms. */
    ImpactAssessment assess(long incidentId) throws RemoteException, NabdhException;

    List<Room> listRooms() throws RemoteException;

    /** Devices known through UDP heartbeats, with their current state. */
    List<DeviceStatus> listDevices() throws RemoteException;

    /** Subscribes to live incident events. */
    void registerCallback(IClientCallback callback) throws RemoteException;

    void unregisterCallback(IClientCallback callback) throws RemoteException;
}
