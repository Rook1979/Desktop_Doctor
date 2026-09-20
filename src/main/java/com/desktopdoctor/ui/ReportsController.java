package com.desktopdoctor.ui;

import com.desktopdoctor.util.AppSettings;
import com.desktopdoctor.util.Messages;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public final class ReportsController {

    @FXML private ListView<Path> reportsList;
    @FXML private Button openButton;

    private final Path reportsDir = AppSettings.getDataDir().resolve("reports");

    @FXML
    private void initialize() {
        reportsList.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Path item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFileName().toString());
            }
        });
        reportsList.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldV, newV) -> openButton.setDisable(newV == null));
        onRefresh();
    }

    @FXML
    private void onRefresh() {
        if (!Files.isDirectory(reportsDir)) {
            reportsList.setItems(FXCollections.observableArrayList());
            return;
        }
        try (var stream = Files.list(reportsDir)) {
            List<Path> files = stream
                    .filter(p -> p.toString().endsWith(".html"))
                    .sorted(Comparator.comparing(this::lastModifiedSafe).reversed())
                    .toList();
            reportsList.setItems(FXCollections.observableArrayList(files));
        } catch (IOException e) {
            reportsList.setItems(FXCollections.observableArrayList());
        }
    }

    private java.nio.file.attribute.FileTime lastModifiedSafe(Path path) {
        try {
            return Files.getLastModifiedTime(path);
        } catch (IOException e) {
            return java.nio.file.attribute.FileTime.fromMillis(0);
        }
    }

    @FXML
    private void onOpen() {
        Path selected = reportsList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(selected.toFile());
            }
        } catch (IOException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, Messages.get("reports.openFailed", String.valueOf(e.getMessage())));
            alert.showAndWait();
        }
    }
}
