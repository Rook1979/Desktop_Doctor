package com.desktopdoctor.repair;

import com.desktopdoctor.util.AppSettings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * The single choke point every repair goes through. Nothing in this app is
 * allowed to call RepairAction.execute() directly -- going through here is
 * what guarantees every applied fix is logged, and that only LOW-risk
 * actions can ever bypass the user confirmation dialog (and only when the
 * user has explicitly opted into that in Settings).
 */
public final class RepairExecutor {

    private static final Path LOG_FILE = AppSettings.getDataDir().resolve("repair-log.txt");

    private RepairExecutor() {
    }

    public static boolean canAutoApplyWithoutConfirmation(RepairAction action) {
        return action.getRiskLevel() == RiskLevel.LOW && AppSettings.getInstance().isAutoApplyLowRisk();
    }

    public static RepairResult execute(RepairAction action) {
        RepairResult result;
        try {
            result = action.execute();
        } catch (RuntimeException e) {
            result = RepairResult.failed("Unexpected error: " + e.getMessage());
        }
        log(action, result);
        return result;
    }

    private static void log(RepairAction action, RepairResult result) {
        String line = String.format("[%s] %-8s %-45s -> %s: %s%n",
                DateTimeFormatter.ISO_INSTANT.format(Instant.now()),
                action.getRiskLevel(),
                action.getTitle(),
                result.success() ? "SUCCESS" : "FAILED",
                result.message());
        try {
            Files.createDirectories(AppSettings.getDataDir());
            Files.writeString(LOG_FILE, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // Logging failure must never prevent the repair result from reaching the user.
        }
    }

    public static Path getLogFile() {
        return LOG_FILE;
    }
}
