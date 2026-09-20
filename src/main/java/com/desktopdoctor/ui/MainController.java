package com.desktopdoctor.ui;

import com.desktopdoctor.util.AdminCheck;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import java.io.IOException;

public final class MainController {

    @FXML
    private StackPane contentArea;
    @FXML
    private Label adminStatusLabel;

    @FXML
    private void initialize() {
        showDashboard();
        checkElevationInBackground();
    }

    @FXML
    private void showDashboard() {
        loadView("/fxml/DashboardView.fxml");
    }

    @FXML
    private void showReports() {
        loadView("/fxml/ReportsView.fxml");
    }

    @FXML
    private void showSettings() {
        loadView("/fxml/SettingsView.fxml");
    }

    private void loadView(String fxmlPath) {
        try {
            Node node = new FXMLLoader(getClass().getResource(fxmlPath)).load();
            contentArea.getChildren().setAll(node);
        } catch (IOException e) {
            throw new IllegalStateException("Could not load view: " + fxmlPath, e);
        }
    }

    private void checkElevationInBackground() {
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return AdminCheck.isElevated();
            }
        };
        task.setOnSucceeded(e -> {
            boolean elevated = task.getValue();
            adminStatusLabel.setText(elevated ? "Running as Administrator" : "Not elevated - some repairs unavailable");
            adminStatusLabel.setStyle(elevated ? "-fx-text-fill: #2e7d32;" : "-fx-text-fill: #c15400;");
        });
        Thread thread = new Thread(task, "admin-check");
        thread.setDaemon(true);
        thread.start();
    }
}
