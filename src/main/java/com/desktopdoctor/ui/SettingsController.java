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

    @FXML
    private void initialize() {
        autoApplyCheckBox.setSelected(AppSettings.getInstance().isAutoApplyLowRisk());
        elevationLabel.setText(Messages.get("settings.elevationChecking"));

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return AdminCheck.isElevated();
            }
        };
        task.setOnSucceeded(e -> elevationLabel.setText(task.getValue()
                ? Messages.get("settings.elevated")
                : Messages.get("settings.notElevated")));
        Thread thread = new Thread(task, "settings-admin-check");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void onAutoApplyToggled() {
        AppSettings.getInstance().setAutoApplyLowRisk(autoApplyCheckBox.isSelected());
    }
}
