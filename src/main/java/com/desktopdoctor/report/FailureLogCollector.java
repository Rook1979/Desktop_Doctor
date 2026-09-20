package com.desktopdoctor.report;

import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Pulls recent Error/Critical entries out of the Windows System and
 * Application event logs. Read-only: this never clears or modifies the
 * event log itself.
 */
public final class FailureLogCollector {

    private static final String FIELD_SEP = "~~";

    private FailureLogCollector() {
    }

    public static List<FailureLogEntry> collectRecentFailures(int hoursBack, int maxEntries) {
        String script =
                "Get-WinEvent -FilterHashtable @{LogName='System','Application'; Level=1,2; " +
                        "StartTime=(Get-Date).AddHours(-" + hoursBack + ")} -MaxEvents " + maxEntries +
                        " -ErrorAction SilentlyContinue | ForEach-Object { " +
                        "$msg = ($_.Message -replace \"`r`n\",' ' -replace \"`n\",' '); " +
                        "\"$($_.TimeCreated.ToString('o'))" + FIELD_SEP + "$($_.ProviderName)" + FIELD_SEP +
                        "$($_.Id)" + FIELD_SEP + "$($_.LevelDisplayName)" + FIELD_SEP + "$msg\" }";

        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(30));
        List<FailureLogEntry> entries = new ArrayList<>();
        if (!result.succeeded() && result.stdout().isBlank()) {
            return entries;
        }
        for (String line : result.stdout().lines().toList()) {
            parseLine(line).ifPresent(entries::add);
        }
        return entries;
    }

    static java.util.Optional<FailureLogEntry> parseLine(String line) {
        if (line == null || line.isBlank()) {
            return java.util.Optional.empty();
        }
        String[] parts = line.split(FIELD_SEP, 5);
        if (parts.length < 5) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new FailureLogEntry(parts[0], parts[1], parts[2], parts[3], parts[4]));
    }
}
