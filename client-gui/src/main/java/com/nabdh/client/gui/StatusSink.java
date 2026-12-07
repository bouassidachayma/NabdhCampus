package com.nabdh.client.gui;

/** Where panels report what happened (shown in the status bar). */
interface StatusSink {
    void show(String message, boolean error);
}
