package com.desktopdoctor.ui;

import com.desktopdoctor.app.Main;
import com.desktopdoctor.remote.AuthenticationException;
import com.desktopdoctor.remote.RemoteMessage;
import com.desktopdoctor.remote.SessionCrypto;
import com.desktopdoctor.remote.TechnicianClient;
import com.desktopdoctor.util.Messages;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Technician console for the outside computer (started with {@code --technician}). Connects to a
 * host running Desktop Doctor's "Fernwartung" screen and drives it: system info, full diagnostic
 * scan, repairs, and arbitrary PowerShell commands that run on the host with the host's (ideally
 * administrator) rights.
 */
public final class TechnicianApp extends Application {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "technician-worker");
        t.setDaemon(true);
        return t;
    });

    private volatile TechnicianClient client;
    private volatile ServerSocket waitingServer;

    private final RadioButton connectMode = new RadioButton(Messages.get("tech.mode.connect"));
    private final RadioButton waitMode = new RadioButton(Messages.get("tech.mode.wait"));
    private final TextField hostField = new TextField();
    private final TextField portField = new TextField(String.valueOf(SessionCrypto.DEFAULT_PORT));
    private final TextField codeField = new TextField();
    private final Button connectButton = new Button(Messages.get("tech.connect"));
    private final Button disconnectButton = new Button(Messages.get("tech.disconnect"));
    private final Label statusLabel = new Label(Messages.get("tech.status.disconnected"));

    private final Button sysInfoButton = new Button(Messages.get("tech.sysinfo"));
    private final Button scanButton = new Button(Messages.get("tech.scan"));
    private final ListView<String> issueList = new ListView<>();
    private final Label issueDetail = new Label();
    private final Button repairButton = new Button(Messages.get("tech.repair"));
    private final List<RemoteMessage> issueData = new ArrayList<>();

    private final TextArea scriptArea = new TextArea();
    private final TextField timeoutField = new TextField("300");
    private final Button runButton = new Button(Messages.get("tech.run"));
    private final TextArea outputArea = new TextArea();

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("root-pane");
        root.setTop(buildConnectionBar());
        root.setCenter(buildWorkArea());

        Scene scene = new Scene(root, 1150, 760);
        scene.getStylesheets().add(Main.stylesheet());
        stage.setTitle(Messages.get("tech.windowTitle"));
        stage.getIcons().addAll(Main.loadIcons());
        stage.setScene(scene);
        stage.show();
        setConnected(false);
    }

    @Override
    public void stop() {
        disconnect();
        worker.shutdownNow();
    }

    // ---- Layout -----------------------------------------------------------------------------

    private VBox buildConnectionBar() {
        ToggleGroup modes = new ToggleGroup();
        connectMode.setToggleGroup(modes);
        waitMode.setToggleGroup(modes);
        connectMode.setSelected(true);
        connectMode.setStyle("-fx-text-fill: white;");
        waitMode.setStyle("-fx-text-fill: white;");
        hostField.disableProperty().bind(waitMode.selectedProperty());

        hostField.setPromptText(Messages.get("tech.hostPrompt"));
        hostField.setPrefColumnCount(20);
        portField.setPrefColumnCount(6);
        codeField.setPromptText("XXXX-XXXX-XXXX");
        codeField.setPrefColumnCount(16);
        codeField.setStyle("-fx-font-family: Consolas; -fx-font-size: 14px;");
        connectButton.getStyleClass().add("primary-button");
        disconnectButton.getStyleClass().add("danger-button");
        connectButton.setOnAction(e -> onConnect());
        disconnectButton.setOnAction(e -> disconnect());

        Label title = new Label(Messages.get("tech.windowTitle"));
        title.getStyleClass().add("app-title");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, whiteLabel(Messages.get("tech.mode")), new HBox(16, connectMode, waitMode));
        grid.addRow(1, whiteLabel(Messages.get("tech.host")), new HBox(10, hostField, whiteLabel(Messages.get("tech.port")), portField));
        grid.addRow(2, whiteLabel(Messages.get("tech.code")), new HBox(10, codeField, connectButton, disconnectButton));

        statusLabel.setStyle("-fx-text-fill: #fbbf24; -fx-font-weight: bold;");
        statusLabel.setWrapText(true);

        VBox bar = new VBox(10, title, grid, statusLabel);
        bar.getStyleClass().add("header-bar");
        bar.setPadding(new Insets(14, 20, 14, 20));
        return bar;
    }

    private SplitPane buildWorkArea() {
        // Left: diagnostics.
        sysInfoButton.setOnAction(e -> onSysInfo());
        scanButton.setOnAction(e -> onScan());
        repairButton.setOnAction(e -> onRepair());
        issueList.getSelectionModel().selectedIndexProperty().addListener((obs, old, idx) -> showIssue(idx.intValue()));
        issueDetail.setWrapText(true);
        issueDetail.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(issueList, Priority.ALWAYS);

        Label diagTitle = sectionLabel(Messages.get("tech.diagnostics"));
        VBox left = new VBox(10, diagTitle, new HBox(10, sysInfoButton, scanButton), issueList, issueDetail, repairButton);
        left.setPadding(new Insets(14));
        left.getStyleClass().add("view-pane");

        // Right: remote PowerShell.
        scriptArea.setPromptText(Messages.get("tech.scriptPrompt"));
        scriptArea.setPrefRowCount(6);
        scriptArea.getStyleClass().add("mono-area");
        scriptArea.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && e.isControlDown()) {
                onRun();
            }
        });
        timeoutField.setPrefColumnCount(5);
        runButton.getStyleClass().add("primary-button");
        runButton.setOnAction(e -> onRun());
        outputArea.setEditable(false);
        outputArea.getStyleClass().add("mono-area");
        VBox.setVgrow(outputArea, Priority.ALWAYS);

        Label hint = new Label(Messages.get("tech.scriptHint"));
        hint.getStyleClass().add("hint-label");
        hint.setWrapText(true);
        HBox runRow = new HBox(10, runButton, new Label(Messages.get("tech.timeout")), timeoutField);
        runRow.setAlignment(Pos.CENTER_LEFT);
        Button clear = new Button(Messages.get("tech.clear"));
        clear.setOnAction(e -> outputArea.clear());
        runRow.getChildren().add(clear);

        VBox right = new VBox(10, sectionLabel(Messages.get("tech.shell")), hint, scriptArea, runRow,
                sectionLabel(Messages.get("tech.output")), outputArea);
        right.setPadding(new Insets(14));
        right.getStyleClass().add("view-pane");

        SplitPane split = new SplitPane(left, right);
        split.setOrientation(Orientation.HORIZONTAL);
        split.setDividerPositions(0.42);
        return split;
    }

    private static Label whiteLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: #e5e7eb;");
        return label;
    }

    private static Label sectionLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("section-label");
        return label;
    }

    // ---- Connection -------------------------------------------------------------------------

    private void onConnect() {
        String code = codeField.getText();
        if (!SessionCrypto.isWellFormedCode(code)) {
            setStatus(Messages.get("tech.error.code"));
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            setStatus(Messages.get("tech.error.port"));
            return;
        }
        String host = hostField.getText().trim();
        boolean waiting = waitMode.isSelected();
        if (!waiting && host.isEmpty()) {
            setStatus(Messages.get("tech.error.host"));
            return;
        }

        connectButton.setDisable(true);
        disconnectButton.setDisable(false);
        setStatus(waiting ? Messages.get("tech.status.waiting", port) : Messages.get("tech.status.connecting", host + ":" + port));

        worker.submit(() -> {
            try {
                TechnicianClient connected;
                if (waiting) {
                    try (ServerSocket server = new ServerSocket()) {
                        server.setReuseAddress(true);
                        server.bind(new InetSocketAddress(port));
                        waitingServer = server;
                        connected = TechnicianClient.waitForHost(server, code, Duration.ofMinutes(30));
                    } finally {
                        waitingServer = null;
                    }
                } else {
                    connected = TechnicianClient.connect(host, port, code);
                }
                client = connected;
                Platform.runLater(() -> {
                    setConnected(true);
                    setStatus(Messages.get("tech.status.connected", connected.getHostComputer(),
                            connected.getPeerDescription(), connected.getCipherDescription()));
                    append(Messages.get(connected.isHostElevated() ? "tech.log.elevated" : "tech.log.notElevated"));
                });
            } catch (AuthenticationException e) {
                fail(Messages.get(e.getReason() == AuthenticationException.Reason.HOST_NOT_AUTHENTIC
                        ? "tech.error.hostNotAuthentic" : "tech.error.auth." + e.getReason().name()));
            } catch (TechnicianClient.SessionRejectedException e) {
                fail(Messages.get("tech.error.rejected"));
            } catch (IOException e) {
                fail(Messages.get("tech.error.connection", e.getMessage()));
            }
        });
    }

    private void fail(String message) {
        Platform.runLater(() -> {
            setConnected(false);
            setStatus(message);
            append(message);
        });
    }

    private void disconnect() {
        ServerSocket server = waitingServer;
        if (server != null) {
            try {
                server.close();
            } catch (IOException ignored) {
                // Cancelling the wait is best effort.
            }
        }
        TechnicianClient c = client;
        client = null;
        if (c != null) {
            c.close();
            append(Messages.get("tech.log.disconnected"));
        }
        if (statusLabel.getScene() != null) {
            setConnected(false);
            setStatus(Messages.get("tech.status.disconnected"));
        }
    }

    private void setConnected(boolean connected) {
        connectButton.setDisable(connected);
        disconnectButton.setDisable(!connected);
        connectMode.setDisable(connected);
        waitMode.setDisable(connected);
        portField.setDisable(connected);
        codeField.setDisable(connected);
        for (Button b : List.of(sysInfoButton, scanButton, runButton)) {
            b.setDisable(!connected);
        }
        repairButton.setDisable(true);
        if (connected) {
            codeField.clear(); // single-use; it is worthless now anyway
        }
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
    }

    // ---- Commands ---------------------------------------------------------------------------

    private interface ReplyHandler {
        void handle(RemoteMessage reply);
    }

    /** Sends a request on the worker thread and handles the reply (or the error) on the UI thread. */
    private void send(RemoteMessage request, String busyText, ReplyHandler handler) {
        TechnicianClient c = client;
        if (c == null) {
            return;
        }
        setBusy(true);
        append(busyText);
        worker.submit(() -> {
            try {
                RemoteMessage reply = c.request(request);
                Platform.runLater(() -> {
                    setBusy(false);
                    if ("DENIED".equals(reply.type())) {
                        append(Messages.get("tech.log.denied"));
                    } else if ("ERROR".equals(reply.type())) {
                        append(Messages.get("tech.log.error", reply.get("message")));
                    } else {
                        handler.handle(reply);
                    }
                });
            } catch (IOException e) {
                Platform.runLater(() -> {
                    client = null;
                    c.close();
                    setConnected(false);
                    setStatus(Messages.get("tech.error.lost", e.getMessage()));
                    append(Messages.get("tech.error.lost", e.getMessage()));
                });
            }
        });
    }

    private void setBusy(boolean busy) {
        boolean connected = client != null;
        for (Button b : List.of(sysInfoButton, scanButton, runButton)) {
            b.setDisable(busy || !connected);
        }
        repairButton.setDisable(busy || !connected || !selectedIssueRepairable());
    }

    private void onSysInfo() {
        send(RemoteMessage.of("SYSINFO"), Messages.get("tech.log.sysinfo"), reply -> append(
                Messages.get("tech.sysinfoResult",
                        reply.get("computer"), reply.get("user"), reply.get("os"),
                        Messages.get(reply.getBoolean("elevated") ? "tech.yes" : "tech.no"),
                        reply.get("version"))));
    }

    private void onScan() {
        send(RemoteMessage.of("SCAN"), Messages.get("tech.log.scan"), reply -> {
            issueData.clear();
            issueList.getItems().clear();
            int count = reply.getInt("count", 0);
            for (int i = 0; i < count; i++) {
                String p = "issue." + i + ".";
                RemoteMessage issue = RemoteMessage.of("ISSUE");
                for (String key : List.of("severity", "category", "title", "description", "status",
                        "repairTitle", "repairDescription", "repairRisk")) {
                    issue.put(key, reply.get(p + key));
                }
                issueData.add(issue);
                String marker = issue.get("repairTitle").isEmpty() ? "" : "  [" + Messages.get("tech.repairable") + "]";
                issueList.getItems().add("[" + issue.get("severity") + "] " + issue.get("category") + ": "
                        + issue.get("title") + marker);
            }
            append(Messages.get("tech.log.scanDone", count));
        });
    }

    private void showIssue(int index) {
        if (index < 0 || index >= issueData.size()) {
            issueDetail.setText("");
            repairButton.setDisable(true);
            return;
        }
        RemoteMessage issue = issueData.get(index);
        StringBuilder text = new StringBuilder(issue.get("description"));
        if (!issue.get("repairTitle").isEmpty()) {
            text.append("\n\n").append(Messages.get("tech.repairInfo",
                    issue.get("repairTitle"), issue.get("repairRisk"), issue.get("repairDescription")));
        }
        issueDetail.setText(text.toString());
        repairButton.setDisable(client == null || !selectedIssueRepairable());
    }

    private boolean selectedIssueRepairable() {
        int index = issueList.getSelectionModel().getSelectedIndex();
        return index >= 0 && index < issueData.size() && !issueData.get(index).get("repairTitle").isEmpty();
    }

    private void onRepair() {
        int index = issueList.getSelectionModel().getSelectedIndex();
        if (!selectedIssueRepairable()) {
            return;
        }
        String title = issueData.get(index).get("repairTitle");
        send(RemoteMessage.of("REPAIR").put("index", index), Messages.get("tech.log.repair", title), reply ->
                append(Messages.get(reply.getBoolean("success") ? "tech.log.repairOk" : "tech.log.repairFailed",
                        reply.get("message"))));
    }

    private void onRun() {
        String script = scriptArea.getText();
        if (script.isBlank() || client == null || runButton.isDisabled()) {
            return;
        }
        int timeout;
        try {
            timeout = Integer.parseInt(timeoutField.getText().trim());
        } catch (NumberFormatException e) {
            timeout = 300;
        }
        send(RemoteMessage.of("EXEC").put("script", script).put("timeoutSeconds", timeout),
                "PS> " + script.strip(), reply -> {
                    String stdout = reply.get("stdout");
                    String stderr = reply.get("stderr");
                    if (!stdout.isBlank()) {
                        outputArea.appendText(stdout.stripTrailing() + "\n");
                    }
                    if (!stderr.isBlank()) {
                        outputArea.appendText("[stderr]\n" + stderr.stripTrailing() + "\n");
                    }
                    append(Messages.get("tech.log.exitCode", reply.get("exitCode")));
                });
    }

    private void append(String line) {
        outputArea.appendText("[" + TIME.format(LocalTime.now()) + "] " + line + "\n");
    }
}
