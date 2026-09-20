package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;

import java.lang.management.ManagementFactory;
import java.util.List;

public final class MemoryUsageCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return "Memory";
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
        return List.of(Issue.advisory("Memory",
                "High physical memory usage",
                String.format("%.1f%% of RAM in use (%.1f GB of %.1f GB). Consider closing unused applications; " +
                                "no automatic repair is applied since Desktop Doctor cannot know which processes are safe to close.",
                        usedPercent, (total - free) / 1e9, total / 1e9),
                severity));
    }
}
