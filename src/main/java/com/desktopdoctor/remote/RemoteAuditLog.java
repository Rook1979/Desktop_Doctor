package com.desktopdoctor.remote;

import com.desktopdoctor.util.AppSettings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Permanent, append-only record on the host of every remote-support event: who connected from where,
 * whether the host user allowed it, and every command the technician ran (with its full text).
 */
public final class RemoteAuditLog {

    private static final Path LOG_FILE = AppSettings.getDataDir().resolve("remote-session-log.txt");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private RemoteAuditLog() {
    }

    /** Appends the line to the log file and returns it with its timestamp, ready for display. */
    public static synchronized String append(String message) {
        String line = "[" + TIME.format(LocalDateTime.now()) + "] " + message;
        try {
            Files.createDirectories(LOG_FILE.getParent());
            Files.writeString(LOG_FILE, line + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // A failing log write must never break the session itself; the line is still shown on screen.
        }
        return line;
    }

    public static Path getLogFile() {
        return LOG_FILE;
    }
}
