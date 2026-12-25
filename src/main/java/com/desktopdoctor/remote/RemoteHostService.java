package com.desktopdoctor.remote;

import com.desktopdoctor.app.AppVersion;
import com.desktopdoctor.diagnostics.DiagnosticEngine;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.IssueStatus;
import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairExecutor;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The host (customer) side of remote support. Lets one authenticated, explicitly allowed technician
 * run scans, repairs and arbitrary PowerShell commands on this computer -- with the host's
 * privileges, so with full administrator rights when Desktop Doctor runs elevated.
 *
 * Safety properties, all enforced here rather than in the UI:
 * <ul>
 *   <li>Nothing is reachable until the session code proof succeeded AND the host user clicked
 *       "Zulassen" in the consent dialog.</li>
 *   <li>Only one session at a time; further connection attempts are refused while one is active.</li>
 *   <li>The session code is single-use (rotated after every successful login) and is rotated
 *       after {@value #MAX_FAILED_ATTEMPTS} wrong guesses.</li>
 *   <li>Every connection attempt and every command (full text) is shown live on screen and appended
 *       to {@link RemoteAuditLog}. The host user can disconnect at any moment, and can require
 *       per-command approval.</li>
 * </ul>
 */
public final class RemoteHostService {

    public enum State { IDLE, WAITING, CONNECTING, AUTHENTICATING, AWAITING_CONSENT, ACTIVE }

    /** Callbacks arrive on background threads; implementations must hop to the UI thread themselves. */
    public interface Listener {
        void onStateChanged(State state, String peer);

        void onLog(String line);

        void onSessionCodeChanged(String code);

        /** Blocks until the host user decides; must return false on timeout. */
        boolean askSessionConsent(String peer);

        /** Blocks until the host user decides; must return false on timeout. */
        boolean askCommandApproval(String description);
    }

    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int IDLE_TIMEOUT_MILLIS = (int) Duration.ofMinutes(60).toMillis();
    private static final int MAX_COMMAND_TIMEOUT_SECONDS = 3600;
    private static final int MAX_OUTPUT_CHARS = 4 * 1024 * 1024;

    private final Listener listener;
    private final AtomicBoolean sessionBusy = new AtomicBoolean(false);

    private volatile String sessionCode = SessionCrypto.generateSessionCode();
    private volatile boolean confirmEachCommand;
    private volatile ServerSocket serverSocket;
    private volatile SecureConnection activeConnection;
    private volatile State state = State.IDLE;
    private int failedAttempts;
    private List<Issue> lastScan = List.of();

    public RemoteHostService(Listener listener) {
        this.listener = listener;
    }

    public String getSessionCode() {
        return sessionCode;
    }

    public State getState() {
        return state;
    }

    public void setConfirmEachCommand(boolean confirm) {
        this.confirmEachCommand = confirm;
        log(Messages.get(confirm ? "remote.log.confirmOn" : "remote.log.confirmOff"));
    }

    public synchronized void regenerateSessionCode() {
        sessionCode = SessionCrypto.generateSessionCode();
        failedAttempts = 0;
        listener.onSessionCodeChanged(sessionCode);
    }

    /** Waits for the technician to connect to this computer on the given TCP port. */
    public synchronized void startListening(int port) throws IOException {
        if (state != State.IDLE) {
            throw new IllegalStateException("Remote support already running");
        }
        ServerSocket server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(port));
        serverSocket = server;
        setState(State.WAITING, null);
        log(Messages.get("remote.log.listening", port));

        Thread acceptThread = new Thread(() -> acceptLoop(server), "remote-host-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    /** Dials out to a technician who is waiting -- for hosts behind a router the technician can't reach. */
    public synchronized void connectToTechnician(String host, int port) {
        if (state != State.IDLE || !sessionBusy.compareAndSet(false, true)) {
            throw new IllegalStateException("Remote support already running");
        }
        setState(State.CONNECTING, host + ":" + port);
        log(Messages.get("remote.log.dialing", host + ":" + port));
        Thread thread = new Thread(() -> {
            try {
                Socket socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 15_000);
                handleConnection(socket, false);
            } catch (IOException e) {
                log(Messages.get("remote.log.dialFailed", e.getMessage()));
            } finally {
                sessionBusy.set(false);
                setState(State.IDLE, null);
            }
        }, "remote-host-dial");
        thread.setDaemon(true);
        thread.start();
    }

    /** Ends everything: stops listening and drops any active session. */
    public synchronized void stop() {
        ServerSocket server = serverSocket;
        serverSocket = null;
        if (server != null) {
            try {
                server.close();
            } catch (IOException ignored) {
                // Closing is best effort.
            }
        }
        disconnectActiveSession();
        if (state != State.IDLE) {
            log(Messages.get("remote.log.stopped"));
        }
        setState(State.IDLE, null);
    }

    public void disconnectActiveSession() {
        SecureConnection connection = activeConnection;
        if (connection != null) {
            connection.close();
        }
    }

    private void acceptLoop(ServerSocket server) {
        while (!server.isClosed()) {
            Socket socket;
            try {
                socket = server.accept();
            } catch (IOException e) {
                return; // Server socket closed by stop().
            }
            if (!sessionBusy.compareAndSet(false, true)) {
                log(Messages.get("remote.log.refusedBusy", socket.getRemoteSocketAddress()));
                closeQuietly(socket);
                continue;
            }
            Thread session = new Thread(() -> {
                try {
                    handleConnection(socket, true);
                } finally {
                    sessionBusy.set(false);
                    if (serverSocket != null && !serverSocket.isClosed()) {
                        setState(State.WAITING, null);
                    }
                }
            }, "remote-host-session");
            session.setDaemon(true);
            session.start();
        }
    }

    private void handleConnection(Socket socket, boolean accepted) {
        String peer = socket.getRemoteSocketAddress().toString();
        setState(State.AUTHENTICATING, peer);
        log(Messages.get("remote.log.incoming", peer));

        SecureConnection connection;
        try {
            connection = SecureConnection.establish(socket, accepted, SecureConnection.Role.HOST, sessionCode);
        } catch (AuthenticationException e) {
            onFailedAuthentication(peer, e);
            return;
        } catch (IOException e) {
            log(Messages.get("remote.log.handshakeFailed", peer, e.getMessage()));
            return;
        }

        peer = connection.getPeerDescription();
        // Single-use code: whatever happens next, this code can never be used to log in again.
        regenerateSessionCode();
        log(Messages.get("remote.log.authenticated", peer, connection.getCipherDescription()));

        try (connection) {
            setState(State.AWAITING_CONSENT, peer);
            if (!listener.askSessionConsent(peer)) {
                log(Messages.get("remote.log.consentDenied", peer));
                connection.send(RemoteMessage.of("SESSION_REJECTED"));
                return;
            }
            boolean elevated = AdminCheck.isElevated();
            connection.send(RemoteMessage.of("SESSION_ACCEPTED")
                    .put("computer", computerName())
                    .put("elevated", elevated));
            activeConnection = connection;
            setState(State.ACTIVE, peer);
            log(Messages.get("remote.log.sessionStarted", peer));
            if (!elevated) {
                log(Messages.get("remote.log.notElevatedWarning"));
            }
            connection.setReadTimeoutMillis(IDLE_TIMEOUT_MILLIS);
            commandLoop(connection);
        } catch (SocketTimeoutException e) {
            log(Messages.get("remote.log.idleTimeout"));
        } catch (SocketException e) {
            // Closed by either side; the "ended" log line below covers it.
        } catch (IOException e) {
            log(Messages.get("remote.log.connectionError", e.getMessage()));
        } finally {
            activeConnection = null;
            lastScan = List.of();
            log(Messages.get("remote.log.sessionEnded", peer));
        }
    }

    private synchronized void onFailedAuthentication(String peer, AuthenticationException e) {
        if (e.getReason() == AuthenticationException.Reason.WRONG_CODE) {
            failedAttempts++;
            log(Messages.get("remote.log.wrongCode", peer, failedAttempts, MAX_FAILED_ATTEMPTS));
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                regenerateSessionCode();
                log(Messages.get("remote.log.codeRotated"));
            }
        } else {
            log(Messages.get("remote.log.protocolError", peer, e.getReason()));
        }
    }

    private void commandLoop(SecureConnection connection) throws IOException {
        while (true) {
            RemoteMessage request = connection.receive();
            RemoteMessage reply;
            switch (request.type()) {
                case "BYE" -> {
                    log(Messages.get("remote.log.technicianLeft"));
                    return;
                }
                case "PING" -> reply = RemoteMessage.of("PONG");
                case "SYSINFO" -> reply = systemInfo();
                case "SCAN" -> reply = scan();
                case "REPAIR" -> reply = repair(request.getInt("index", -1));
                case "EXEC" -> reply = exec(request.get("script"), request.getInt("timeoutSeconds", 300));
                default -> reply = RemoteMessage.of("ERROR").put("message", "Unknown request: " + request.type());
            }
            connection.send(reply);
        }
    }

    private RemoteMessage systemInfo() {
        log(Messages.get("remote.log.cmdSysinfo"));
        return RemoteMessage.of("SYSINFO_RESULT")
                .put("computer", computerName())
                .put("user", System.getProperty("user.name"))
                .put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"))
                .put("elevated", AdminCheck.isElevated())
                .put("version", AppVersion.CURRENT);
    }

    private RemoteMessage scan() {
        log(Messages.get("remote.log.cmdScan"));
        List<Issue> issues = DiagnosticEngine.createDefaultWindowsEngine().runAll(null);
        lastScan = issues;
        RemoteMessage reply = RemoteMessage.of("SCAN_RESULT").put("count", issues.size());
        for (int i = 0; i < issues.size(); i++) {
            Issue issue = issues.get(i);
            String p = "issue." + i + ".";
            reply.put(p + "severity", Messages.forSeverity(issue.getSeverity()))
                    .put(p + "category", issue.getCategory())
                    .put(p + "title", issue.getTitle())
                    .put(p + "description", issue.getDescription())
                    .put(p + "status", Messages.forStatus(issue.getStatus()));
            issue.getRepairAction().ifPresent(action -> reply
                    .put(p + "repairTitle", action.getTitle())
                    .put(p + "repairDescription", action.getDescription())
                    .put(p + "repairRisk", Messages.forRiskLevel(action.getRiskLevel())));
        }
        log(Messages.get("remote.log.scanDone", issues.size()));
        return reply;
    }

    private RemoteMessage repair(int index) {
        List<Issue> issues = lastScan;
        if (index < 0 || index >= issues.size() || issues.get(index).getRepairAction().isEmpty()) {
            return RemoteMessage.of("ERROR").put("message", "No repairable issue with index " + index + " in the last scan.");
        }
        Issue issue = issues.get(index);
        RepairAction action = issue.getRepairAction().get();
        String description = Messages.get("remote.approval.repair", action.getTitle(), action.getDescription());
        log(Messages.get("remote.log.cmdRepair", action.getTitle()));
        if (!approved(description)) {
            return denied();
        }
        RepairResult result = RepairExecutor.execute(action);
        issue.setStatus(result.success() ? IssueStatus.REPAIRED : IssueStatus.REPAIR_FAILED);
        log(Messages.get(result.success() ? "remote.log.repairOk" : "remote.log.repairFailed", result.message()));
        return RemoteMessage.of("REPAIR_RESULT").put("success", result.success()).put("message", result.message());
    }

    private RemoteMessage exec(String script, int timeoutSeconds) {
        if (script == null || script.isBlank()) {
            return RemoteMessage.of("ERROR").put("message", "Empty command.");
        }
        int timeout = Math.max(1, Math.min(timeoutSeconds, MAX_COMMAND_TIMEOUT_SECONDS));
        log(Messages.get("remote.log.cmdExec", script));
        if (!approved(Messages.get("remote.approval.exec", script))) {
            return denied();
        }
        // Windows PowerShell 5.1 writes the console code page by default; force UTF-8 so umlauts survive.
        String utf8Script = "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8; $OutputEncoding = [System.Text.Encoding]::UTF8; "
                + script;
        ProcessResult result = ProcessRunner.runPowerShellEncoded(utf8Script, Duration.ofSeconds(timeout));
        log(Messages.get("remote.log.execDone", result.exitCode()));
        return RemoteMessage.of("EXEC_RESULT")
                .put("exitCode", result.exitCode())
                .put("stdout", truncate(result.stdout()))
                .put("stderr", truncate(result.stderr()));
    }

    private boolean approved(String description) {
        if (!confirmEachCommand) {
            return true;
        }
        boolean ok = listener.askCommandApproval(description);
        if (!ok) {
            log(Messages.get("remote.log.commandDenied"));
        }
        return ok;
    }

    private static RemoteMessage denied() {
        return RemoteMessage.of("DENIED").put("message", "The person at the host computer declined this command.");
    }

    private static String truncate(String text) {
        if (text.length() <= MAX_OUTPUT_CHARS) {
            return text;
        }
        return text.substring(0, MAX_OUTPUT_CHARS) + "\n... [output truncated]";
    }

    private static String computerName() {
        String name = System.getenv("COMPUTERNAME");
        return name != null ? name : "?";
    }

    private void setState(State newState, String peer) {
        state = newState;
        listener.onStateChanged(newState, peer);
    }

    private void log(String message) {
        listener.onLog(RemoteAuditLog.append(message));
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Nothing to do.
        }
    }
}
