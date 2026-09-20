package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.List;

public final class PendingRebootCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return "System";
    }

    @Override
    public List<Issue> run() {
        String script =
                "$a = Test-Path 'HKLM:\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Component Based Servicing\\RebootPending'; " +
                        "$b = $false; " +
                        "try { $b = $null -ne (Get-ItemProperty 'HKLM:\\SYSTEM\\CurrentControlSet\\Control\\Session Manager' " +
                        "-Name PendingFileRenameOperations -ErrorAction Stop) } catch {}; " +
                        "if ($a -or $b) { 'PENDING' } else { 'CLEAR' }";

        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(15));
        if (!result.succeeded() || !result.stdout().contains("PENDING")) {
            return List.of();
        }

        return List.of(Issue.advisory("System",
                "System reboot pending",
                "Windows has queued changes (e.g. an update or component install) that require a restart to finish applying. " +
                        "No automatic repair is applied; reboot when convenient.",
                Severity.LOW));
    }
}
