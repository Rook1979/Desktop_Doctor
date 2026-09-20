package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.report.FailureLogCollector;
import com.desktopdoctor.report.FailureLogEntry;
import com.desktopdoctor.util.Messages;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class WindowsEventLogCheck implements DiagnosticCheck {

    @Override
    public String getCategory() {
        return Messages.get("category.eventLog");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.eventLog.name");
    }

    @Override
    public List<Issue> run() {
        List<FailureLogEntry> entries = FailureLogCollector.collectRecentFailures(24, 500);

        Map<String, List<FailureLogEntry>> bySource = new LinkedHashMap<>();
        for (FailureLogEntry entry : entries) {
            bySource.computeIfAbsent(entry.source(), k -> new ArrayList<>()).add(entry);
        }

        List<Issue> issues = new ArrayList<>();
        for (var e : bySource.entrySet()) {
            int count = e.getValue().size();
            if (count < 3) {
                continue;
            }
            FailureLogEntry latest = e.getValue().get(0);
            Severity severity = count >= 10 ? Severity.HIGH : Severity.MEDIUM;
            issues.add(Issue.advisory(getCategory(),
                    Messages.get("issue.eventLog.title", e.getKey(), count),
                    Messages.get("issue.eventLog.description", count, latest.level(), latest.eventId(),
                            truncate(latest.message(), 300)),
                    Messages.get("issue.eventLog.explanation"),
                    severity));
        }
        return issues;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
