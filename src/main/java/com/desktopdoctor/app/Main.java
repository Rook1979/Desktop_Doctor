package com.desktopdoctor.app;

import com.desktopdoctor.ui.RemoteHostController;
import com.desktopdoctor.ui.TechnicianApp;
import com.desktopdoctor.util.Messages;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Two modes from one build:
 * <ul>
 *   <li>default: the host app (diagnostics, repairs, and the "Fernwartung" remote-support screen),
 *       always shown in German;</li>
 *   <li>{@code --technician}: the technician console used on the outside computer, which follows that
 *       computer's display language.</li>
 * </ul>
 */
public final class Main extends Application {

    public static final String TECHNICIAN_FLAG = "--technician";
    private static final int[] ICON_SIZES = {16, 32, 48, 64, 128, 256};

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MainView.fxml"), Messages.getBundle());
        Parent root = loader.load();

        Scene scene = new Scene(root, 1100, 760);
        scene.getStylesheets().add(stylesheet());

        stage.setTitle("Desktop Doctor");
        stage.getIcons().addAll(loadIcons());
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        RemoteHostController.shutdown();
    }

    public static String stylesheet() {
        return Objects.requireNonNull(Main.class.getResource("/css/app.css")).toExternalForm();
    }

    /** Windows picks whichever size fits the context (taskbar, alt-tab, title bar), so all are supplied. */
    public static List<Image> loadIcons() {
        return Arrays.stream(ICON_SIZES)
                .mapToObj(size -> new Image(Objects.requireNonNull(
                        Main.class.getResourceAsStream("/icons/app-" + size + ".png"))))
                .toList();
    }

    public static void main(String[] args) {
        if (Arrays.asList(args).contains(TECHNICIAN_FLAG)) {
            Application.launch(TechnicianApp.class, args);
            return;
        }
        // The host GUI is always German, whatever the Windows display language is. Must happen before
        // anything touches Messages, whose bundle is resolved once from the default locale.
        Locale.setDefault(Locale.GERMANY);
        launch(args);
    }
}
