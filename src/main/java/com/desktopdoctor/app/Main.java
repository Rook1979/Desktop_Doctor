package com.desktopdoctor.app;

import com.desktopdoctor.util.Messages;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

public final class Main extends Application {

    private static final int[] ICON_SIZES = {16, 32, 48, 64, 128, 256};

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MainView.fxml"), Messages.getBundle());
        Parent root = loader.load();

        Scene scene = new Scene(root, 1100, 720);
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/css/app.css")).toExternalForm());

        stage.setTitle("Desktop Doctor");
        stage.getIcons().addAll(loadIcons());
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
    }

    /** Windows picks whichever size fits the context (taskbar, alt-tab, title bar), so all are supplied. */
    private static List<Image> loadIcons() {
        return java.util.Arrays.stream(ICON_SIZES)
                .mapToObj(size -> new Image(Objects.requireNonNull(
                        Main.class.getResourceAsStream("/icons/app-" + size + ".png"))))
                .toList();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
