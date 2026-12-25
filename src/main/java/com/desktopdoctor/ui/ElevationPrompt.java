package com.desktopdoctor.ui;

import com.desktopdoctor.util.ElevationLauncher;
import com.desktopdoctor.util.ElevationResult;
import com.desktopdoctor.util.Messages;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ButtonType;

import java.util.Optional;

/** Shared "Restart as Administrator" flow (confirm, relaunch via UAC, exit this instance). */
final class ElevationPrompt {

    private ElevationPrompt() {
    }

    static void confirmAndRestartElevated(ButtonBase trigger) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle(Messages.get("settings.restartAsAdmin.confirm.title"));
        confirm.setHeaderText(Messages.get("settings.restartAsAdmin.confirm.header"));
        confirm.setContentText(Messages.get("settings.restartAsAdmin.confirm.body"));
        Optional<ButtonType> choice = confirm.showAndWait();
        if (choice.isEmpty() || choice.get() != ButtonType.OK) {
            return;
        }

        trigger.setDisable(true);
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
                trigger.setDisable(false);
                Alert error = new Alert(Alert.AlertType.ERROR);
                error.setTitle(Messages.get("settings.restartAsAdmin.failed.title"));
                error.setContentText(result.message());
                error.showAndWait();
            }
        });
        task.setOnFailed(e -> trigger.setDisable(false));

        Thread thread = new Thread(task, "restart-elevated");
        thread.setDaemon(true);
        thread.start();
    }
}
