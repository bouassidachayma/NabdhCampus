package com.nabdh.common;

/** Business error returned to remote clients (checked, serializable over RMI). */
public class NabdhException extends Exception {
    private static final long serialVersionUID = 1L;

    public enum Code {
        INVALID_REQUEST, ROOM_NOT_FOUND, INCIDENT_NOT_FOUND, INVALID_STATE, DUPLICATE_REPORT
    }

    private final Code code;

    public NabdhException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code getCode() {
        return code;
    }
}
