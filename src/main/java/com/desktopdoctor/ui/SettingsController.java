package com.desktopdoctor.ui;

import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.AppSettings;
import com.desktopdoctor.util.Messages;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;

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
        ElevationPrompt.confirmAndRestartElevated(restartAdminButton);
    }
}
