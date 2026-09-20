package com.desktopdoctor.ui;

import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.AppSettings;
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
        elevationLabel.setText("Checking administrator privileges...");

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return AdminCheck.isElevated();
            }
        };
        task.setOnSucceeded(e -> elevationLabel.setText(task.getValue()
                ? "Desktop Doctor is running as Administrator. All repair actions are available."
                : "Desktop Doctor is NOT running as Administrator. Repairs that need elevated rights " +
                        "(services, Windows Defender) will fail until you restart it elevated."));
        Thread thread = new Thread(task, "settings-admin-check");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void onAutoApplyToggled() {
        AppSettings.getInstance().setAutoApplyLowRisk(autoApplyCheckBox.isSelected());
    }
}
