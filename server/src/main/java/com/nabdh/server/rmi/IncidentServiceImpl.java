package com.nabdh.server.rmi;

import com.nabdh.common.NabdhException;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.DeviceStatus;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.Room;
import com.nabdh.common.rmi.IClientCallback;
import com.nabdh.common.rmi.IIncidentService;
import com.nabdh.server.incident.IncidentManager;

import java.rmi.RemoteException;
import java.rmi.server.RemoteServer;
import java.rmi.server.ServerNotActiveException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** RMI skeleton of the incident service: thin layer over {@link IncidentManager}. */
public final class IncidentServiceImpl extends UnicastRemoteObject implements IIncidentService {
    private static final long serialVersionUID = 1L;
    private static final Logger LOG = Logger.getLogger(IncidentServiceImpl.class.getName());

    private final transient IncidentManager manager;
    private final transient CallbackRegistry callbacks;
    private final transient Supplier<List<DeviceStatus>> devices;

    public IncidentServiceImpl(IncidentManager manager, CallbackRegistry callbacks,
                               Supplier<List<DeviceStatus>> devices, int objectPort) throws RemoteException {
        super(objectPort);
        this.manager = manager;
        this.callbacks = callbacks;
        this.devices = devices;
    }

    @Override
    public Incident reportProblem(String reporter, String roomId, Category category, String description)
            throws RemoteException, NabdhException {
        LOG.info("reportProblem from " + client() + ": " + reporter + " / " + roomId + " / " + category);
        return manager.reportProblem(reporter, roomId, category, description);
    }

    @Override
    public List<Incident> listIncidents(boolean activeOnly) throws RemoteException {
        return manager.list(activeOnly);
    }

    @Override
    public Incident getIncident(long incidentId) throws RemoteException, NabdhException {
        return manager.get(incidentId);
    }

    @Override
    public Incident assign(long incidentId, String technician) throws RemoteException, NabdhException {
        LOG.info("assign #" + incidentId + " to " + technician + " (from " + client() + ")");
        return manager.assign(incidentId, technician);
    }

    @Override
    public Incident resolve(long incidentId) throws RemoteException, NabdhException {
        LOG.info("resolve #" + incidentId + " (from " + client() + ")");
        return manager.resolve(incidentId);
    }

    @Override
    public ImpactAssessment assess(long incidentId) throws RemoteException, NabdhException {
        return manager.assess(incidentId);
    }

    @Override
    public List<Room> listRooms() throws RemoteException {
        return manager.rooms();
    }

    @Override
    public List<DeviceStatus> listDevices() throws RemoteException {
        return devices.get();
    }

    @Override
    public void registerCallback(IClientCallback callback) throws RemoteException {
        if (callback == null) {
            throw new RemoteException("callback must not be null");
        }
        callbacks.register(callback);
    }

    @Override
    public void unregisterCallback(IClientCallback callback) throws RemoteException {
        if (callback != null) {
            callbacks.unregister(callback);
        }
    }

    private static String client() {
        try {
            return RemoteServer.getClientHost();
        } catch (ServerNotActiveException e) {
            return "local";
        }
    }
}
