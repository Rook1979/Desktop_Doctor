package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.Messages;

import java.lang.management.ManagementFactory;
import java.util.List;

public final class CpuLoadCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return Messages.get("category.cpu");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.cpu.name");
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

        String loadPct = Messages.number("%.0f", load * 100);
        return List.of(Issue.advisory(getCategory(),
                Messages.get("issue.cpu.title"),
                Messages.get("issue.cpu.description", loadPct),
                Messages.get("issue.cpu.explanation"),
                Severity.MEDIUM));
    }
}
