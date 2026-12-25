package com.desktopdoctor.remote;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * A TLS 1.3 connection that has additionally been mutually authenticated with the one-time session
 * code (see {@link SessionCrypto} for the full security rationale). Once {@link #establish} returns,
 * every message is encrypted and both sides know they are talking to the party that holds the code.
 *
 * Which side opens the TCP connection is independent of the HOST/TECHNICIAN role: the host may wait
 * for the technician, or -- when the host sits behind a router the technician cannot reach -- the
 * host may dial out to a technician who is waiting.
 */
public final class SecureConnection implements Closeable {

    public enum Role { HOST, TECHNICIAN }

    private static final int AUTH_TIMEOUT_MILLIS = 30_000;

    private final SSLSocket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final String peerDescription;

    private SecureConnection(SSLSocket socket) throws IOException {
        this.socket = socket;
        this.in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        this.peerDescription = describe(socket);
    }

    /**
     * @param rawSocket   an already-connected TCP socket
     * @param acceptedTcp true if this side accepted the TCP connection (it then acts as TLS server)
     */
    public static SecureConnection establish(Socket rawSocket, boolean acceptedTcp, Role role, String sessionCode)
            throws IOException, AuthenticationException {
        SSLSocket tls;
        try {
            SSLContext context = SessionCrypto.createEphemeralTlsContext();
            InetSocketAddress remote = (InetSocketAddress) rawSocket.getRemoteSocketAddress();
            tls = (SSLSocket) context.getSocketFactory().createSocket(
                    rawSocket, remote.getHostString(), remote.getPort(), true);
        } catch (GeneralSecurityException e) {
            rawSocket.close();
            throw new IOException("Could not set up TLS: " + e.getMessage(), e);
        }

        try {
            tls.setEnabledProtocols(new String[]{"TLSv1.3"});
            tls.setUseClientMode(!acceptedTcp);
            if (acceptedTcp) {
                tls.setNeedClientAuth(true);
            }
            tls.setSoTimeout(AUTH_TIMEOUT_MILLIS);
            tls.startHandshake();

            SecureConnection connection = new SecureConnection(tls);
            connection.authenticate(role, sessionCode, tls.getSession());
            tls.setSoTimeout(0);
            return connection;
        } catch (IOException | AuthenticationException | RuntimeException e) {
            tls.close();
            throw e;
        }
    }

    private void authenticate(Role role, String sessionCode, SSLSession session)
            throws IOException, AuthenticationException {
        byte[] localFingerprint;
        byte[] peerFingerprint;
        try {
            localFingerprint = SessionCrypto.fingerprint(session.getLocalCertificates()[0]);
            peerFingerprint = SessionCrypto.fingerprint(session.getPeerCertificates()[0]);
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not read TLS certificates", e);
        }

        byte[] localNonce = SessionCrypto.randomNonce();
        send(RemoteMessage.of("HELLO")
                .put("protocol", SessionCrypto.PROTOCOL_ID)
                .put("role", role.name())
                .put("nonce", Base64.getEncoder().encodeToString(localNonce)));

        RemoteMessage hello = receive();
        Role expectedPeer = role == Role.HOST ? Role.TECHNICIAN : Role.HOST;
        if (!"HELLO".equals(hello.type()) || !SessionCrypto.PROTOCOL_ID.equals(hello.get("protocol"))) {
            throw new AuthenticationException(AuthenticationException.Reason.PROTOCOL_MISMATCH);
        }
        if (!expectedPeer.name().equals(hello.get("role"))) {
            throw new AuthenticationException(AuthenticationException.Reason.WRONG_ROLE);
        }
        byte[] peerNonce;
        try {
            peerNonce = Base64.getDecoder().decode(hello.get("nonce"));
        } catch (IllegalArgumentException e) {
            throw new AuthenticationException(AuthenticationException.Reason.PROTOCOL_MISMATCH);
        }
        if (peerNonce.length != 32) {
            throw new AuthenticationException(AuthenticationException.Reason.PROTOCOL_MISMATCH);
        }

        boolean isHost = role == Role.HOST;
        byte[] transcript = SessionCrypto.transcript(
                isHost ? localFingerprint : peerFingerprint,
                isHost ? peerFingerprint : localFingerprint,
                isHost ? localNonce : peerNonce,
                isHost ? peerNonce : localNonce);

        byte[] hostProof;
        byte[] technicianProof;
        try {
            hostProof = SessionCrypto.proof(sessionCode, Role.HOST.name(), transcript);
            technicianProof = SessionCrypto.proof(sessionCode, Role.TECHNICIAN.name(), transcript);
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not compute session proof", e);
        }

        if (isHost) {
            RemoteMessage auth = receive();
            byte[] received = decodeProof(auth, "AUTH");
            if (received == null || !MessageDigest.isEqual(received, technicianProof)) {
                send(RemoteMessage.of("AUTH_FAILED"));
                throw new AuthenticationException(AuthenticationException.Reason.WRONG_CODE);
            }
            send(RemoteMessage.of("AUTH_OK").put("proof", Base64.getEncoder().encodeToString(hostProof)));
        } else {
            send(RemoteMessage.of("AUTH").put("proof", Base64.getEncoder().encodeToString(technicianProof)));
            RemoteMessage reply = receive();
            if ("AUTH_FAILED".equals(reply.type())) {
                throw new AuthenticationException(AuthenticationException.Reason.WRONG_CODE);
            }
            byte[] received = decodeProof(reply, "AUTH_OK");
            if (received == null || !MessageDigest.isEqual(received, hostProof)) {
                // The other side does not know the code: an impostor or a man-in-the-middle.
                throw new AuthenticationException(AuthenticationException.Reason.HOST_NOT_AUTHENTIC);
            }
        }
    }

    private static byte[] decodeProof(RemoteMessage message, String expectedType) {
        if (!expectedType.equals(message.type())) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(message.get("proof"));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void send(RemoteMessage message) throws IOException {
        message.writeTo(out);
    }

    public RemoteMessage receive() throws IOException {
        return RemoteMessage.readFrom(in);
    }

    public void setReadTimeoutMillis(int millis) throws IOException {
        socket.setSoTimeout(millis);
    }

    public String getPeerDescription() {
        return peerDescription;
    }

    public String getCipherDescription() {
        SSLSession session = socket.getSession();
        return session.getProtocol() + " / " + session.getCipherSuite();
    }

    public boolean isClosed() {
        return socket.isClosed();
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Nothing useful to do; the connection is gone either way.
        }
    }

    private static String describe(Socket socket) {
        if (socket.getRemoteSocketAddress() instanceof InetSocketAddress address) {
            return address.getAddress().getHostAddress() + ":" + address.getPort();
        }
        return String.valueOf(socket.getRemoteSocketAddress());
    }
}
