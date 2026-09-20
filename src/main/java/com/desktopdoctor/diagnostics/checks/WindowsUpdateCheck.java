package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.OpenWindowsUpdateSettingsAction;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.List;

/**
 * "System updates": whether Windows itself has updates available (not yet
 * installed), via the built-in Windows Update Agent COM API -- no extra
 * PowerShell module required. Distinct from {@link AppUpdateCheck}, which
 * checks for a newer version of Desktop Doctor itself.
 *
 * A first-time search can legitimately take a while (Windows Update Agent
 * may need to refresh its local metadata), so this uses a generous timeout
 * and, like the other network/COM-dependent checks, fails silently rather
 * than surfacing a scary "check failed" issue if it times out or the
 * service is unavailable.
 */
public final class WindowsUpdateCheck implements DiagnosticCheck {

    private static final int MAX_TITLES_SHOWN = 5;

    @Override
    public String getCategory() {
        return Messages.get("category.systemUpdate");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.systemUpdate.name");
    }

    @Override
    public List<Issue> run() {
        String script =
                "try { " +
                        "$session = New-Object -ComObject Microsoft.Update.Session; " +
                        "$searcher = $session.CreateUpdateSearcher(); " +
                        "$result = $searcher.Search('IsInstalled=0 and IsHidden=0'); " +
                        "Write-Output $result.Updates.Count; " +
                        "$result.Updates | Select-Object -First " + MAX_TITLES_SHOWN + " -ExpandProperty Title " +
                        "} catch { Write-Output 'UNAVAILABLE' }";

        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(90));
        List<String> lines = result.stdout().lines().map(String::trim).filter(s -> !s.isBlank()).toList();
        if (!result.succeeded() || lines.isEmpty() || lines.get(0).equals("UNAVAILABLE")) {
            return List.of();
        }

        int count;
        try {
            count = Integer.parseInt(lines.get(0));
        } catch (NumberFormatException e) {
            return List.of();
        }
        if (count <= 0) {
            return List.of();
        }

        List<String> titles = lines.size() > 1 ? lines.subList(1, lines.size()) : List.of();
        String titleList = String.join("\n - ", titles);

        return List.of(new Issue(getCategory(),
                Messages.get("issue.systemUpdate.title", count),
                titleList.isBlank()
                        ? Messages.get("issue.systemUpdate.description", count)
                        : Messages.get("issue.systemUpdate.descriptionWithTitles", count, titleList),
                Messages.get("issue.systemUpdate.explanation"),
                Severity.LOW,
                new OpenWindowsUpdateSettingsAction()));
    }
}
