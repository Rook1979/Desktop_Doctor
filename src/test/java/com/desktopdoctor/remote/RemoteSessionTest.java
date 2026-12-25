package com.desktopdoctor.remote;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class RemoteSessionTest {

    private RemoteHostService host;

    private RemoteHostService startHost(boolean consent, int port) throws Exception {
        host = new RemoteHostService(new RemoteHostService.Listener() {
            @Override public void onStateChanged(RemoteHostService.State state, String peer) { }
            @Override public void onLog(String line) { }
            @Override public void onSessionCodeChanged(String code) { }
            @Override public boolean askSessionConsent(String peer) { return consent; }
            @Override public boolean askCommandApproval(String description) { return true; }
        });
        if (port > 0) {
            host.startListening(port);
        }
        return host;
    }

    private static int freePort() throws Exception {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    @AfterEach
    void tearDown() {
        if (host != null) {
            host.stop();
        }
    }

    @Test
    void correctCodeAndConsentGivesEncryptedSession() throws Exception {
        int port = freePort();
        String code = startHost(true, port).getSessionCode();

        try (TechnicianClient client = TechnicianClient.connect("127.0.0.1", port, code.toLowerCase().replace("-", " "))) {
            assertTrue(client.getCipherDescription().startsWith("TLSv1.3"));
            assertEquals("PONG", client.request(RemoteMessage.of("PING")).type());
        }
        assertNotEquals(code, host.getSessionCode(), "session code must be single-use");
    }

    @Test
    void remotePowerShellKeepsQuotesAndUmlauts() throws Exception {
        int port = freePort();
        String code = startHost(true, port).getSessionCode();

        try (TechnicianClient client = TechnicianClient.connect("127.0.0.1", port, code)) {
            RemoteMessage reply = client.request(RemoteMessage.of("EXEC")
                    .put("script", "Write-Output \"Grüße 'von' hier\"")
                    .put("timeoutSeconds", 60));
            assertEquals("EXEC_RESULT", reply.type());
            assertEquals("0", reply.get("exitCode"), reply.get("stderr"));
            assertEquals("Grüße 'von' hier", reply.get("stdout").strip());
        }
    }

    @Test
    void wrongCodeIsRejected() throws Exception {
        int port = freePort();
        startHost(true, port);

        AuthenticationException e = assertThrows(AuthenticationException.class,
                () -> TechnicianClient.connect("127.0.0.1", port, SessionCrypto.generateSessionCode()));
        assertEquals(AuthenticationException.Reason.WRONG_CODE, e.getReason());
    }

    @Test
    void hostUserCanDeclineTheSession() throws Exception {
        int port = freePort();
        String code = startHost(false, port).getSessionCode();

        assertThrows(TechnicianClient.SessionRejectedException.class,
                () -> TechnicianClient.connect("127.0.0.1", port, code));
    }

    @Test
    void hostCanDialOutToAWaitingTechnician() throws Exception {
        startHost(true, 0);
        String code = host.getSessionCode();
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            AtomicBoolean dialed = new AtomicBoolean();
            new Thread(() -> {
                host.connectToTechnician("127.0.0.1", port);
                dialed.set(true);
            }).start();
            try (TechnicianClient client = TechnicianClient.waitForHost(server, code, Duration.ofSeconds(20))) {
                assertEquals("PONG", client.request(RemoteMessage.of("PING")).type());
            }
            assertTrue(dialed.get());
        }
    }

    @Test
    void sessionCodeFormat() {
        String code = SessionCrypto.generateSessionCode();
        assertTrue(code.matches("[0-9A-Z]{4}-[0-9A-Z]{4}-[0-9A-Z]{4}"), code);
        assertTrue(SessionCrypto.isWellFormedCode(code.toLowerCase()));
        assertFalse(SessionCrypto.isWellFormedCode("1234"));
    }
}
