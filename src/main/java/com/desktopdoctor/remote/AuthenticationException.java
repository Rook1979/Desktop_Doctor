package com.desktopdoctor.remote;

/** The peer could not prove it knows the session code (or is not a Desktop Doctor peer at all). */
public final class AuthenticationException extends Exception {

    public enum Reason { WRONG_CODE, HOST_NOT_AUTHENTIC, WRONG_ROLE, PROTOCOL_MISMATCH }

    private final Reason reason;

    public AuthenticationException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
