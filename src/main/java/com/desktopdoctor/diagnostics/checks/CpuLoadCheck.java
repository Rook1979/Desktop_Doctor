package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;

import java.lang.management.ManagementFactory;
import java.util.List;

public final class CpuLoadCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return "CPU";
    }

    @Override
    public List<Issue> run() throws InterruptedException {
        var osBean = ManagementFactory.getOperatingSystemMXBean();
        if (!(osBean instanceof com.sun.management.OperatingSystemMXBean sunBean)) {
            return List.of();
        }

        // First sample is unreliable (often -1); discard it and sample again shortly after.
        sunBean.getCpuLoad();
        Thread.sleep(500);
        double load = sunBean.getCpuLoad();

        if (load < 0 || load <= 0.90) {
            return List.of();
        }

        return List.of(Issue.advisory("CPU",
                "Sustained high CPU load",
                String.format("System-wide CPU load was %.0f%% at scan time. No automatic repair is applied; " +
                        "check Task Manager for the process responsible.", load * 100),
                Severity.MEDIUM));
    }
}
