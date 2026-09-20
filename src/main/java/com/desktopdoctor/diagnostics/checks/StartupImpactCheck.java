package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.List;

public final class StartupImpactCheck implements DiagnosticCheck {

    private static final int THRESHOLD = 12;

    @Override
    public String getCategory() {
        return "Startup";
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

        return List.of(Issue.advisory("Startup",
                "High number of startup programs",
                count + " programs are registered to launch at sign-in, which can slow down startup. " +
                        "No automatic repair is applied; review them individually in Task Manager > Startup apps, " +
                        "since Desktop Doctor cannot safely guess which ones you need.",
                Severity.LOW));
    }
}
