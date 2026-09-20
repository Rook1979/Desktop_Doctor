package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.app.AppVersion;
import com.desktopdoctor.app.UpdateConfig;
import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.OpenReleasePageAction;
import com.desktopdoctor.util.Messages;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "App updates": is a newer release of Desktop Doctor itself available on
 * GitHub. Distinct from {@link WindowsUpdateCheck}, which checks Windows
 * itself. No JSON dependency -- GitHub's response is small and stable
 * enough that pulling two fields out with a regex is simpler than adding a
 * library, consistent with how the rest of this app avoids JSON parsing.
 *
 * Never surfaces an error for "couldn't reach GitHub" / "repo has no
 * releases yet" -- both are silently treated as "nothing to report", the
 * same policy as every other network-dependent check in this app.
 */
public final class AppUpdateCheck implements DiagnosticCheck {

    private static final Pattern TAG_NAME = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern HTML_URL = Pattern.compile("\"html_url\"\\s*:\\s*\"([^\"]+)\"");

    @Override
    public String getCategory() {
        return Messages.get("category.appUpdate");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.appUpdate.name");
    }

    @Override
    public List<Issue> run() {
        String apiUrl = "https://api.github.com/repos/" + UpdateConfig.GITHUB_OWNER + "/" + UpdateConfig.GITHUB_REPO + "/releases/latest";

        String body;
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                    .header("Accept", "application/vnd.github+json")
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return List.of();
            }
            body = response.body();
        } catch (Exception e) {
            // No internet, GitHub unreachable, no releases published yet, etc. -- not worth alarming the user over.
            return List.of();
        }

        Matcher tagMatcher = TAG_NAME.matcher(body);
        Matcher urlMatcher = HTML_URL.matcher(body);
        if (!tagMatcher.find() || !urlMatcher.find()) {
            return List.of();
        }

        String latestTag = tagMatcher.group(1);
        String releaseUrl = urlMatcher.group(1);

        if (!AppVersion.isNewer(latestTag, AppVersion.CURRENT)) {
            return List.of();
        }

        return List.of(new Issue(getCategory(),
                Messages.get("issue.appUpdate.title", latestTag),
                Messages.get("issue.appUpdate.description", AppVersion.CURRENT, latestTag),
                Messages.get("issue.appUpdate.explanation"),
                Severity.LOW,
                new OpenReleasePageAction(releaseUrl)));
    }
}
