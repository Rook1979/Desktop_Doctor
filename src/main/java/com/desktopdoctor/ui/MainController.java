package com.desktopdoctor.ui;

import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.Messages;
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
    private Label remoteBadge;

    /**
     * The remote-support view is loaded once and kept: a running session (and its log) must survive
     * the user clicking over to the Dashboard and back.
     */
    private Node remoteView;

    @FXML
    private void initialize() {
        remoteBadge.visibleProperty().bind(RemoteHostController.sessionActiveProperty());
        remoteBadge.managedProperty().bind(RemoteHostController.sessionActiveProperty());
        remoteBadge.setOnMouseClicked(e -> showRemote());
        showDashboard();
        checkElevationInBackground();
    }

    @FXML
    private void showDashboard() {
        contentArea.getChildren().setAll(load("/fxml/DashboardView.fxml"));
    }

    @FXML
    private void showReports() {
        contentArea.getChildren().setAll(load("/fxml/ReportsView.fxml"));
    }

    @FXML
    private void showSettings() {
        contentArea.getChildren().setAll(load("/fxml/SettingsView.fxml"));
    }

    @FXML
    private void showRemote() {
        if (remoteView == null) {
            remoteView = load("/fxml/RemoteHostView.fxml");
        }
        contentArea.getChildren().setAll(remoteView);
    }

    private Node load(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath), Messages.getBundle());
            return loader.load();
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
            adminStatusLabel.setText(elevated ? Messages.get("admin.elevated") : Messages.get("admin.notElevated"));
            adminStatusLabel.setStyle(elevated ? "-fx-text-fill: #2e7d32;" : "-fx-text-fill: #c15400;");
        });
        Thread thread = new Thread(task, "admin-check");
        thread.setDaemon(true);
        thread.start();
    }
}
