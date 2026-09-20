package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.EnableDefenderRealtimeAction;
import com.desktopdoctor.repair.actions.UpdateDefenderSignaturesAction;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Skips silently (no issues, no error) when Defender's PowerShell module
 * isn't present -- e.g. a third-party antivirus has taken over -- rather
 * than treating that as a failure.
 */
public final class WindowsDefenderStatusCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return Messages.get("category.security");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.defender.name");
    }

    @Override
    public List<Issue> run() {
        String script = "try { $s = Get-MpComputerStatus -ErrorAction Stop; " +
                "\"$($s.RealTimeProtectionEnabled)|$($s.AntivirusSignatureAge)\" } catch { 'UNAVAILABLE' }";
        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(15));

        String output = result.stdout().trim();
        if (!result.succeeded() || output.isBlank() || output.equals("UNAVAILABLE")) {
            return List.of();
        }

        String[] parts = output.split("\\|", 2);
        if (parts.length < 2) {
            return List.of();
        }

        List<Issue> issues = new ArrayList<>();
        boolean realTimeEnabled = Boolean.parseBoolean(parts[0].trim());
        if (!realTimeEnabled) {
            issues.add(new Issue(getCategory(),
                    Messages.get("issue.defenderRealtime.title"),
                    Messages.get("issue.defenderRealtime.description"),
                    Messages.get("issue.defenderRealtime.explanation"),
                    Severity.HIGH,
                    new EnableDefenderRealtimeAction()));
        }

        try {
            int signatureAgeDays = Integer.parseInt(parts[1].trim());
            if (signatureAgeDays > 7) {
                issues.add(new Issue(getCategory(),
                        Messages.get("issue.defenderSignatures.title"),
                        Messages.get("issue.defenderSignatures.description", signatureAgeDays),
                        Messages.get("issue.defenderSignatures.explanation"),
                        Severity.MEDIUM,
                        new UpdateDefenderSignaturesAction()));
            }
        } catch (NumberFormatException ignored) {
            // Signature age not reported; skip that half of the check.
        }

        return issues;
    }
}
