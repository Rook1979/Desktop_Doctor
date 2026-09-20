package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Reports SMART/storage-subsystem health only -- there is deliberately no
 * automatic repair action here. A failing disk needs a backup and a
 * replacement, not software intervention.
 */
public final class DiskHealthCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return "Disk";
    }

    @Override
    public List<Issue> run() {
        String script = "try { Get-PhysicalDisk -ErrorAction Stop | ForEach-Object { " +
                "\"$($_.FriendlyName)|$($_.HealthStatus)\" } } catch { }";
        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(20));
        if (!result.succeeded()) {
            return List.of();
        }

        List<Issue> issues = new ArrayList<>();
        for (String line : result.stdout().lines().toList()) {
            String[] parts = line.split("\\|", 2);
            if (parts.length < 2) {
                continue;
            }
            String name = parts[0].trim();
            String health = parts[1].trim();
            if (name.isBlank() || health.isBlank() || health.equalsIgnoreCase("Healthy")) {
                continue;
            }
            issues.add(Issue.advisory("Disk",
                    "Disk health warning: " + name,
                    "Physical disk '" + name + "' reports health status '" + health + "'. " +
                            "Back up important data and consider replacing this drive. No automatic repair is possible for failing hardware.",
                    Severity.CRITICAL));
        }
        return issues;
    }
}
