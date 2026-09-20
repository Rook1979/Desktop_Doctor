package com.desktopdoctor.app;

/**
 * A plain (non-Application) entry point. The `java` launcher special-cases
 * a jar whose Main-Class directly extends javafx.application.Application:
 * it refuses to start from the classpath alone and demands a module-path,
 * even though the JavaFX jars are right there next to it. Routing through
 * a class that does NOT extend Application sidesteps that check, so this
 * jar runs the same way whether launched via a bundled jpackage .exe or
 * plain `java -jar`.
 */
public final class Launcher {

    public static void main(String[] args) {
        Main.main(args);
    }
}
