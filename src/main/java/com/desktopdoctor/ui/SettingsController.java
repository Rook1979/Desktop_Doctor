package com.desktopdoctor.ui;

import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.AppSettings;
import com.desktopdoctor.util.ElevationLauncher;
import com.desktopdoctor.util.ElevationResult;
import com.desktopdoctor.util.Messages;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;

import java.util.Optional;

public final class SettingsController {

    @FXML private Label elevationLabel;
    @FXML private CheckBox autoApplyCheckBox;
    @FXML private javafx.scene.control.Button restartAdminButton;

    @FXML
    private void initialize() {
        autoApplyCheckBox.setSelected(AppSettings.getInstance().isAutoApplyLowRisk());
        elevationLabel.setText(Messages.get("settings.elevationChecking"));
        restartAdminButton.setDisable(true);

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return AdminCheck.isElevated();
            }
        };
        task.setOnSucceeded(e -> {
            boolean elevated = task.getValue();
            elevationLabel.setText(elevated ? Messages.get("settings.elevated") : Messages.get("settings.notElevated"));
            restartAdminButton.setDisable(elevated);
            restartAdminButton.setText(elevated
                    ? Messages.get("settings.alreadyElevated")
                    : Messages.get("settings.restartAsAdmin"));
        });
        Thread thread = new Thread(task, "settings-admin-check");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void onAutoApplyToggled() {
        AppSettings.getInstance().setAutoApplyLowRisk(autoApplyCheckBox.isSelected());
    }

    @FXML
    private void onRestartAsAdmin() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle(Messages.get("settings.restartAsAdmin.confirm.title"));
        confirm.setHeaderText(Messages.get("settings.restartAsAdmin.confirm.header"));
        confirm.setContentText(Messages.get("settings.restartAsAdmin.confirm.body"));
        Optional<ButtonType> choice = confirm.showAndWait();
        if (choice.isEmpty() || choice.get() != ButtonType.OK) {
            return;
        }

        restartAdminButton.setDisable(true);
        Task<ElevationResult> task = new Task<>() {
            @Override
            protected ElevationResult call() {
                return ElevationLauncher.relaunchElevated();
            }
        };
        task.setOnSucceeded(e -> {
            ElevationResult result = task.getValue();
            if (result.success()) {
                Platform.exit();
                System.exit(0);
            } else {
                restartAdminButton.setDisable(false);
                Alert error = new Alert(Alert.AlertType.ERROR);
                error.setTitle(Messages.get("settings.restartAsAdmin.failed.title"));
                error.setContentText(result.message());
                error.showAndWait();
            }
        });
        task.setOnFailed(e -> restartAdminButton.setDisable(false));

        Thread thread = new Thread(task, "restart-elevated");
        thread.setDaemon(true);
        thread.start();
    }
}
