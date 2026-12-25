package com.desktopdoctor.remote;

import java.io.Closeable;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;

/**
 * The technician ("outside computer") side of remote support. Either dials the host, or waits for a
 * host that dials out. In both cases the session only becomes usable after the session-code proofs
 * succeeded AND the person at the host clicked "Zulassen".
 */
public final class TechnicianClient implements Closeable {

    /** Long enough for the host user to read the consent dialog. */
    private static final int CONSENT_WAIT_MILLIS = (int) Duration.ofMinutes(3).toMillis();
    /** Generous: a remote command may legitimately run for up to an hour (the host's cap). */
    private static final int REPLY_WAIT_MILLIS = (int) Duration.ofMinutes(65).toMillis();

    private final SecureConnection connection;
    private final String hostComputer;
    private final boolean hostElevated;

    private TechnicianClient(SecureConnection connection, String hostComputer, boolean hostElevated) {
        this.connection = connection;
        this.hostComputer = hostComputer;
        this.hostElevated = hostElevated;
    }

    public static TechnicianClient connect(String host, int port, String sessionCode)
            throws IOException, AuthenticationException, SessionRejectedException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 15_000);
        return finishSetup(SecureConnection.establish(socket, false, SecureConnection.Role.TECHNICIAN, sessionCode));
    }

    /**
     * Waits (up to {@code timeout}) for the host to dial in. The server socket is passed in so the
     * caller can close it to cancel the wait.
     */
    public static TechnicianClient waitForHost(ServerSocket server, String sessionCode, Duration timeout)
            throws IOException, AuthenticationException, SessionRejectedException {
        server.setSoTimeout((int) timeout.toMillis());
        Socket socket = server.accept();
        return finishSetup(SecureConnection.establish(socket, true, SecureConnection.Role.TECHNICIAN, sessionCode));
    }

    private static TechnicianClient finishSetup(SecureConnection connection)
            throws IOException, SessionRejectedException {
        try {
            connection.setReadTimeoutMillis(CONSENT_WAIT_MILLIS);
            RemoteMessage decision = connection.receive();
            if (!"SESSION_ACCEPTED".equals(decision.type())) {
                throw new SessionRejectedException();
            }
            connection.setReadTimeoutMillis(REPLY_WAIT_MILLIS);
            return new TechnicianClient(connection, decision.get("computer"), decision.getBoolean("elevated"));
        } catch (IOException | SessionRejectedException | RuntimeException e) {
            connection.close();
            throw e;
        }
    }

    /** Sends one request and waits for its reply. Requests are strictly sequential. */
    public synchronized RemoteMessage request(RemoteMessage message) throws IOException {
        connection.send(message);
        return connection.receive();
    }

    public String getHostComputer() {
        return hostComputer;
    }

    public boolean isHostElevated() {
        return hostElevated;
    }

    public String getCipherDescription() {
        return connection.getCipherDescription();
    }

    public String getPeerDescription() {
        return connection.getPeerDescription();
    }

    @Override
    public void close() {
        try {
            connection.send(RemoteMessage.of("BYE"));
        } catch (IOException ignored) {
            // Already gone.
        }
        connection.close();
    }

    /** The host user clicked "Ablehnen" (or did not answer in time). */
    public static final class SessionRejectedException extends Exception {
        public SessionRejectedException() {
            super("Session rejected by the host user");
        }
    }
}
