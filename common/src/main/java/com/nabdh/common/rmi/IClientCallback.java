package com.nabdh.common.rmi;

import com.nabdh.common.model.IncidentEvent;

import java.rmi.Remote;
import java.rmi.RemoteException;

/** Implemented by each client: the server calls it back to push live events (RMI callback). */
public interface IClientCallback extends Remote {
    void onIncidentEvent(IncidentEvent event) throws RemoteException;
}
