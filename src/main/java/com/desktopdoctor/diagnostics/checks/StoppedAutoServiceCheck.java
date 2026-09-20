package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.StartServiceAction;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class StoppedAutoServiceCheck implements DiagnosticCheck {

    private static final int MAX_REPORTED = 10;

    @Override
    public String getCategory() {
        return Messages.get("category.services");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.services.name");
    }

    @Override
    public List<Issue> run() {
        String script = "Get-Service | Where-Object { $_.StartType -eq 'Automatic' -and $_.Status -ne 'Running' } " +
                "| Select-Object -ExpandProperty Name";
        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(20));
        if (!result.succeeded()) {
            return List.of();
        }

        List<Issue> issues = new ArrayList<>();
        List<String> names = result.stdout().lines().map(String::trim).filter(s -> !s.isBlank()).toList();
        for (String name : names.subList(0, Math.min(names.size(), MAX_REPORTED))) {
            issues.add(new Issue(getCategory(),
                    Messages.get("issue.service.title", name),
                    Messages.get("issue.service.description", name),
                    Messages.get("issue.service.explanation"),
                    Severity.MEDIUM,
                    new StartServiceAction(name)));
        }
        return issues;
    }
}
