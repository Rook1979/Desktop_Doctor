package com.desktopdoctor.ui;

import com.desktopdoctor.remote.RemoteAuditLog;
import com.desktopdoctor.remote.RemoteHostService;
import com.desktopdoctor.remote.SessionCrypto;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.Messages;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Host-side remote support screen ("Fernwartung"). Created once by MainController and kept alive
 * while the user navigates elsewhere, so a running session never depends on which tab is visible.
 */
public final class RemoteHostController implements RemoteHostService.Listener {

    private static final long CONSENT_TIMEOUT_SECONDS = 120;
    private static final BooleanProperty SESSION_ACTIVE = new SimpleBooleanProperty(false);
    private static volatile RemoteHostService runningService;

    @FXML private Label stateLabel;
    @FXML private Label elevationLabel;
    @FXML private Button restartAdminButton;
    @FXML private Label codeLabel;
    @FXML private Button newCodeButton;
    @FXML private Label addressesLabel;
    @FXML private TextField portField;
    @FXML private Button startListeningButton;
    @FXML private TextField technicianAddressField;
    @FXML private Button dialButton;
    @FXML private Button disconnectButton;
    @FXML private Button stopButton;
    @FXML private CheckBox confirmEachCheckBox;
    @FXML private TextArea logArea;
    @FXML private Label logFileLabel;

    private RemoteHostService service;

    /** True while a technician is connected and allowed -- drives the header badge. */
    public static ReadOnlyBooleanProperty sessionActiveProperty() {
        return SESSION_ACTIVE;
    }

    /** Called on application exit so no session outlives the window. */
    public static void shutdown() {
        RemoteHostService s = runningService;
        if (s != null) {
            s.stop();
        }
    }

    @FXML
    private void initialize() {
        service = new RemoteHostService(this);
        runningService = service;
        codeLabel.setText(service.getSessionCode());
        portField.setText(String.valueOf(SessionCrypto.DEFAULT_PORT));
        addressesLabel.setText(Messages.get("remote.addresses", String.join(", ", localAddresses())));
        logFileLabel.setText(Messages.get("remote.logFile", RemoteAuditLog.getLogFile()));
        applyState(RemoteHostService.State.IDLE, null);
        checkElevation();
    }

    // ---- Buttons --------------------------------------------------------------------------

    @FXML
    private void onStartListening() {
        Integer port = parsePort(portField.getText());
        if (port == null) {
            showError(Messages.get("remote.error.port"));
            return;
        }
        try {
            service.startListening(port);
        } catch (IOException e) {
            showError(Messages.get("remote.error.listen", port, e.getMessage()));
        }
    }

    @FXML
    private void onDial() {
        String text = technicianAddressField.getText().trim();
        String host = text;
        int port = SessionCrypto.DEFAULT_PORT;
        int colon = text.lastIndexOf(':');
        if (colon > 0 && text.indexOf(':') == colon) { // "host:port" (and not a bare IPv6 address)
            host = text.substring(0, colon);
            Integer parsed = parsePort(text.substring(colon + 1));
            if (parsed == null) {
                showError(Messages.get("remote.error.port"));
                return;
            }
            port = parsed;
        }
        if (host.isEmpty()) {
            showError(Messages.get("remote.error.address"));
            return;
        }
        service.connectToTechnician(host, port);
    }

    @FXML
    private void onDisconnect() {
        service.disconnectActiveSession();
    }

    @FXML
    private void onStop() {
        service.stop();
    }

    @FXML
    private void onNewCode() {
        service.regenerateSessionCode();
    }

    @FXML
    private void onConfirmEachToggled() {
        service.setConfirmEachCommand(confirmEachCheckBox.isSelected());
    }

    @FXML
    private void onRestartAsAdmin() {
        if (service.getState() != RemoteHostService.State.IDLE) {
            service.stop();
        }
        ElevationPrompt.confirmAndRestartElevated(restartAdminButton);
    }

    // ---- RemoteHostService.Listener (background threads) -----------------------------------

    @Override
    public void onStateChanged(RemoteHostService.State state, String peer) {
        Platform.runLater(() -> applyState(state, peer));
    }

    @Override
    public void onLog(String line) {
        Platform.runLater(() -> logArea.appendText(line + System.lineSeparator()));
    }

    @Override
    public void onSessionCodeChanged(String code) {
        Platform.runLater(() -> codeLabel.setText(code));
    }

    @Override
    public boolean askSessionConsent(String peer) {
        return askOnUiThread(
                Messages.get("remote.consent.title"),
                Messages.get("remote.consent.header", peer),
                Messages.get("remote.consent.body"),
                Alert.AlertType.WARNING);
    }

    @Override
    public boolean askCommandApproval(String description) {
        return askOnUiThread(
                Messages.get("remote.approval.title"),
                Messages.get("remote.approval.header"),
                description,
                Alert.AlertType.CONFIRMATION);
    }

    // ---- Helpers --------------------------------------------------------------------------

    /** Shows an Allow/Deny dialog and blocks the calling (network) thread; denies on timeout. */
    private boolean askOnUiThread(String title, String header, String body, Alert.AlertType type) {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Alert[] shown = new Alert[1];
        Platform.runLater(() -> {
            ButtonType allow = new ButtonType(Messages.get("remote.allow"), ButtonBar.ButtonData.OK_DONE);
            ButtonType deny = new ButtonType(Messages.get("remote.deny"), ButtonBar.ButtonData.CANCEL_CLOSE);
            Alert alert = new Alert(type, body, allow, deny);
            alert.setTitle(title);
            alert.setHeaderText(header);
            alert.getDialogPane().setMinWidth(520);
            alert.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            shown[0] = alert;
            bringWindowToFront();
            if (alert.getDialogPane().getScene().getWindow() instanceof Stage stage) {
                stage.setAlwaysOnTop(true);
            }
            Optional<ButtonType> result = alert.showAndWait();
            answer.complete(result.isPresent() && result.get() == allow);
        });
        try {
            return answer.get(CONSENT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            Platform.runLater(() -> {
                if (shown[0] != null) {
                    shown[0].close();
                }
            });
            return false;
        }
    }

    private void bringWindowToFront() {
        Window window = logArea.getScene() != null ? logArea.getScene().getWindow() : null;
        if (window instanceof Stage stage) {
            stage.setIconified(false);
            stage.toFront();
        }
    }

    private void applyState(RemoteHostService.State state, String peer) {
        boolean idle = state == RemoteHostService.State.IDLE;
        boolean active = state == RemoteHostService.State.ACTIVE;
        SESSION_ACTIVE.set(active);

        stateLabel.setText(switch (state) {
            case IDLE -> Messages.get("remote.state.idle");
            case WAITING -> Messages.get("remote.state.waiting", service.getSessionCode());
            case CONNECTING -> Messages.get("remote.state.connecting", peer);
            case AUTHENTICATING -> Messages.get("remote.state.authenticating", peer);
            case AWAITING_CONSENT -> Messages.get("remote.state.awaitingConsent", peer);
            case ACTIVE -> Messages.get("remote.state.active", peer);
        });
        stateLabel.getStyleClass().removeAll("remote-state-active", "remote-state-waiting");
        if (active) {
            stateLabel.getStyleClass().add("remote-state-active");
        } else if (!idle) {
            stateLabel.getStyleClass().add("remote-state-waiting");
        }

        startListeningButton.setDisable(!idle);
        dialButton.setDisable(!idle);
        portField.setDisable(!idle);
        technicianAddressField.setDisable(!idle);
        stopButton.setDisable(idle);
        disconnectButton.setDisable(!active);
    }

    private void checkElevation() {
        elevationLabel.setText(Messages.get("settings.elevationChecking"));
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return AdminCheck.isElevated();
            }
        };
        task.setOnSucceeded(e -> {
            boolean elevated = task.getValue();
            elevationLabel.setText(Messages.get(elevated ? "remote.elevated" : "remote.notElevated"));
            elevationLabel.setStyle(elevated ? "-fx-text-fill: #2e7d32;" : "-fx-text-fill: #c15400; -fx-font-weight: bold;");
            restartAdminButton.setVisible(!elevated);
            restartAdminButton.setManaged(!elevated);
        });
        Thread thread = new Thread(task, "remote-admin-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static Integer parsePort(String text) {
        try {
            int port = Integer.parseInt(text.trim());
            return port >= 1 && port <= 65535 ? port : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<String> localAddresses() {
        List<String> addresses = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address) {
                        addresses.add(address.getHostAddress());
                    }
                }
            }
        } catch (SocketException e) {
            // Leave the list empty; the label then just shows no addresses.
        }
        return addresses.isEmpty() ? List.of("?") : addresses;
    }

    private static void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setTitle(Messages.get("remote.title"));
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
