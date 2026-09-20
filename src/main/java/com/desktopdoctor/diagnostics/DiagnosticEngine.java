package com.desktopdoctor.diagnostics;

import com.desktopdoctor.diagnostics.checks.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class DiagnosticEngine {

    private final List<DiagnosticCheck> checks;

    public DiagnosticEngine(List<DiagnosticCheck> checks) {
        this.checks = List.copyOf(checks);
    }

    public static DiagnosticEngine createDefaultWindowsEngine() {
        return new DiagnosticEngine(List.of(
                new DiskSpaceCheck(),
                new TempFilesCheck(),
                new DiskHealthCheck(),
                new MemoryUsageCheck(),
                new CpuLoadCheck(),
                new PendingRebootCheck(),
                new StoppedAutoServiceCheck(),
                new StartupImpactCheck(),
                new WindowsDefenderStatusCheck(),
                new WindowsEventLogCheck()
        ));
    }

    /**
     * Runs every check in turn. A check that throws is recorded as an INFO
     * issue naming the failed check rather than aborting the whole scan --
     * one missing PowerShell module should never hide every other result.
     */
    public List<Issue> runAll(Consumer<String> progressCallback) {
        List<Issue> allIssues = new ArrayList<>();
        for (DiagnosticCheck check : checks) {
            String name = check.getClass().getSimpleName();
            if (progressCallback != null) {
                progressCallback.accept("Running " + name + "...");
            }
            try {
                allIssues.addAll(check.run());
            } catch (Exception e) {
                allIssues.add(Issue.advisory(check.getCategory(),
                        name + " could not complete",
                        "This check failed to run: " + e.getMessage(),
                        Severity.INFO));
            }
        }
        return allIssues;
    }
}
