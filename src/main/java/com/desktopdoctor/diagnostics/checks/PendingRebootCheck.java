package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.List;

public final class PendingRebootCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return Messages.get("category.system");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.pendingReboot.name");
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

        return List.of(Issue.advisory(getCategory(),
                Messages.get("issue.pendingReboot.title"),
                Messages.get("issue.pendingReboot.description"),
                Messages.get("issue.pendingReboot.explanation"),
                Severity.LOW));
    }
}
