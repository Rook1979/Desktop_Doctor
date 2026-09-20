package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.util.Messages;

import java.lang.management.ManagementFactory;
import java.util.List;

public final class MemoryUsageCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return Messages.get("category.memory");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.memory.name");
    }

    @Override
    public List<Issue> run() {
        var osBean = ManagementFactory.getOperatingSystemMXBean();
        if (!(osBean instanceof com.sun.management.OperatingSystemMXBean sunBean)) {
            return List.of();
        }

        long total = sunBean.getTotalMemorySize();
        long free = sunBean.getFreeMemorySize();
        if (total <= 0) {
            return List.of();
        }
        double usedPercent = 100.0 * (total - free) / total;

        if (usedPercent < 90) {
            return List.of();
        }

        Severity severity = usedPercent > 96 ? Severity.HIGH : Severity.MEDIUM;
        String usedPct = Messages.number("%.1f", usedPercent);
        String usedGb = Messages.number("%.1f", (total - free) / 1e9);
        String totalGb = Messages.number("%.1f", total / 1e9);

        return List.of(Issue.advisory(getCategory(),
                Messages.get("issue.memory.title"),
                Messages.get("issue.memory.description", usedPct, usedGb, totalGb),
                Messages.get("issue.memory.explanation"),
                severity));
    }
}
