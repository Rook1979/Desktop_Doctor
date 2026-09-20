package com.desktopdoctor.ui;

import com.desktopdoctor.diagnostics.DiagnosticEngine;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.report.FailureLogCollector;
import com.desktopdoctor.report.FailureLogEntry;
import com.desktopdoctor.report.ReportGenerator;
import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairExecutor;
import com.desktopdoctor.repair.RepairResult;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class DashboardController {

    @FXML private Button scanButton;
    @FXML private Button reportButton;
    @FXML private ProgressIndicator scanProgress;
    @FXML private Label statusLabel;
    @FXML private TableView<Issue> issuesTable;
    @FXML private TableColumn<Issue, String> severityColumn;
    @FXML private TableColumn<Issue, String> categoryColumn;
    @FXML private TableColumn<Issue, String> titleColumn;
    @FXML private TableColumn<Issue, String> statusColumn;
    @FXML private TableColumn<Issue, Void> actionColumn;
    @FXML private TextArea detailArea;

    private final ObservableList<Issue> issues = FXCollections.observableArrayList();

    @FXML
    private void initialize() {
        severityColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().getSeverity().name()));
        categoryColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().getCategory()));
        titleColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().getTitle()));
        statusColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().getStatus()));
        actionColumn.setCellFactory(col -> new RepairButtonCell());

        issuesTable.setItems(issues);
        issuesTable.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            detailArea.setText(newV == null ? "" : newV.getDescription());
        });
    }

    @FXML
    private void onScan() {
        scanButton.setDisable(true);
        reportButton.setDisable(true);
        scanProgress.setVisible(true);
        issues.clear();
        detailArea.clear();

        Task<List<Issue>> task = new Task<>() {
            @Override
            protected List<Issue> call() {
                DiagnosticEngine engine = DiagnosticEngine.createDefaultWindowsEngine();
                return engine.runAll(message -> Platform.runLater(() -> statusLabel.setText(message)));
            }
        };
        task.setOnSucceeded(e -> {
            issues.setAll(task.getValue());
            statusLabel.setText("Scan complete: " + issues.size() + " issue(s) found.");
            scanButton.setDisable(false);
            reportButton.setDisable(false);
            scanProgress.setVisible(false);
            autoApplyLowRiskRepairs();
        });
        task.setOnFailed(e -> {
            statusLabel.setText("Scan failed: " + task.getException().getMessage());
            scanButton.setDisable(false);
            scanProgress.setVisible(false);
        });

        Thread thread = new Thread(task, "diagnostic-scan");
        thread.setDaemon(true);
        thread.start();
    }

    private void autoApplyLowRiskRepairs() {
        for (Issue issue : issues) {
            issue.getRepairAction().ifPresent(action -> {
                if (RepairExecutor.canAutoApplyWithoutConfirmation(action)) {
                    Task<RepairResult> task = new Task<>() {
                        @Override
                        protected RepairResult call() {
                            return RepairExecutor.execute(action);
                        }
                    };
                    task.setOnSucceeded(e -> {
                        RepairResult result = task.getValue();
                        issue.setStatus(result.success() ? "Auto-repaired" : "Auto-repair failed");
                        issuesTable.refresh();
                    });
                    Thread thread = new Thread(task, "auto-repair");
                    thread.setDaemon(true);
                    thread.start();
                }
            });
        }
    }

    @FXML
    private void onGenerateReport() {
        reportButton.setDisable(true);
        statusLabel.setText("Generating report...");

        Task<Path> task = new Task<>() {
            @Override
            protected Path call() throws IOException {
                List<FailureLogEntry> failureLog = FailureLogCollector.collectRecentFailures(24, 500);
                return ReportGenerator.generate(List.copyOf(issues), failureLog);
            }
        };
        task.setOnSucceeded(e -> {
            reportButton.setDisable(false);
            Path path = task.getValue();
            statusLabel.setText("Report saved: " + path);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Report generated");
            alert.setHeaderText("Report saved");
            alert.setContentText(path.toString());
            ButtonType openButton = new ButtonType("Open");
            alert.getButtonTypes().setAll(openButton, ButtonType.OK);
            Optional<ButtonType> choice = alert.showAndWait();
            if (choice.isPresent() && choice.get() == openButton) {
                openInDesktop(path);
            }
        });
        task.setOnFailed(e -> {
            reportButton.setDisable(false);
            statusLabel.setText("Report generation failed: " + task.getException().getMessage());
        });

        Thread thread = new Thread(task, "report-generation");
        thread.setDaemon(true);
        thread.start();
    }

    private void openInDesktop(Path path) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(path.toFile());
            }
        } catch (IOException ignored) {
            // Best-effort convenience action; the report path is already shown to the user.
        }
    }

    /**
     * One "Repair" button per row. Disabled when the issue has no automatic
     * fix. Clicking always shows a confirmation dialog naming exactly what
     * will run and its risk level -- there is no code path that skips this
     * except the separate auto-apply-on-scan flow for LOW risk actions.
     */
    private final class RepairButtonCell extends TableCell<Issue, Void> {
        private final Button button = new Button("Repair");

        RepairButtonCell() {
            button.setOnAction(e -> {
                Issue issue = getTableView().getItems().get(getIndex());
                issue.getRepairAction().ifPresent(action -> confirmAndExecute(issue, action, button));
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                setGraphic(null);
                return;
            }
            Issue issue = getTableView().getItems().get(getIndex());
            if (issue.getRepairAction().isEmpty()) {
                setGraphic(null);
            } else {
                button.setDisable("Auto-repaired".equals(issue.getStatus()));
                setGraphic(button);
            }
        }
    }

    private void confirmAndExecute(Issue issue, RepairAction action, Button triggerButton) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Confirm repair");
        confirm.setHeaderText(action.getTitle() + "  (" + action.getRiskLevel() + " risk)");
        confirm.setContentText(action.getDescription());
        Optional<ButtonType> choice = confirm.showAndWait();
        if (choice.isEmpty() || choice.get() != ButtonType.OK) {
            return;
        }

        triggerButton.setDisable(true);
        Task<RepairResult> task = new Task<>() {
            @Override
            protected RepairResult call() {
                return RepairExecutor.execute(action);
            }
        };
        task.setOnSucceeded(e -> {
            RepairResult result = task.getValue();
            issue.setStatus(result.success() ? "Repaired" : "Repair failed");
            issuesTable.refresh();

            Alert resultAlert = new Alert(result.success() ? Alert.AlertType.INFORMATION : Alert.AlertType.ERROR);
            resultAlert.setTitle(result.success() ? "Repair applied" : "Repair failed");
            resultAlert.setHeaderText(action.getTitle());
            resultAlert.setContentText(result.message());
            resultAlert.showAndWait();
        });
        task.setOnFailed(e -> {
            issue.setStatus("Repair failed");
            issuesTable.refresh();
            triggerButton.setDisable(false);
        });

        Thread thread = new Thread(task, "repair-action");
        thread.setDaemon(true);
        thread.start();
    }
}
