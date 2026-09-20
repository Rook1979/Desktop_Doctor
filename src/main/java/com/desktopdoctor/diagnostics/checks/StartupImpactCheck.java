package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.List;

public final class StartupImpactCheck implements DiagnosticCheck {

    private static final int THRESHOLD = 12;

    @Override
    public String getCategory() {
        return Messages.get("category.startup");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.startup.name");
    }

    @Override
    public List<Issue> run() {
        String script =
                "$count = 0; " +
                        "foreach ($path in 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Run', " +
                        "'HKLM:\\Software\\Microsoft\\Windows\\CurrentVersion\\Run') { " +
                        "try { $count += (Get-Item $path -ErrorAction Stop).Property.Count } catch {} }; " +
                        "$count";

        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(15));
        if (!result.succeeded()) {
            return List.of();
        }

        int count;
        try {
            count = Integer.parseInt(result.stdout().trim());
        } catch (NumberFormatException e) {
            return List.of();
        }

        if (count <= THRESHOLD) {
            return List.of();
        }

        return List.of(Issue.advisory(getCategory(),
                Messages.get("issue.startup.title"),
                Messages.get("issue.startup.description", count),
                Messages.get("issue.startup.explanation"),
                Severity.LOW));
    }
}
