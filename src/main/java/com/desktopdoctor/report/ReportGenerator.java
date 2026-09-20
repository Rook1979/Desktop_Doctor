package com.desktopdoctor.report;

import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.util.AppSettings;
import com.desktopdoctor.util.Messages;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class ReportGenerator {

    private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");
    private static final DateTimeFormatter DISPLAY_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ReportGenerator() {
    }

    public static Path generate(List<Issue> issues, List<FailureLogEntry> failureLog) throws IOException {
        Path reportsDir = AppSettings.getDataDir().resolve("reports");
        Files.createDirectories(reportsDir);

        LocalDateTime now = LocalDateTime.now();
        Path file = reportsDir.resolve("report-" + now.format(FILE_STAMP) + ".html");

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
                .append("<title>").append(escape(Messages.get("report.title"))).append("</title>")
                .append("<style>")
                .append("body{font-family:Segoe UI,Arial,sans-serif;margin:24px;color:#1c1c1c;}")
                .append("h1{margin-bottom:0;} .subtitle{color:#666;margin-top:4px;}")
                .append("table{border-collapse:collapse;width:100%;margin-bottom:32px;}")
                .append("th,td{border:1px solid #ddd;padding:8px;text-align:left;font-size:14px;vertical-align:top;}")
                .append("th{background:#f4f4f4;}")
                .append(".CRITICAL{color:#a30000;font-weight:bold;} .HIGH{color:#c15400;font-weight:bold;}")
                .append(".MEDIUM{color:#8a6d00;} .LOW{color:#2e7d32;} .INFO{color:#555;}")
                .append("</style></head><body>");

        html.append("<h1>").append(escape(Messages.get("report.title"))).append("</h1>")
                .append("<div class='subtitle'>").append(escape(Messages.get("report.generatedAt", now.format(DISPLAY_STAMP)))).append("</div>");

        html.append("<h2>").append(escape(Messages.get("report.issuesFound", issues.size()))).append("</h2>");
        html.append("<table><tr><th>").append(escape(Messages.get("report.column.severity"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.category"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.title"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.description"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.status"))).append("</th></tr>");
        for (Issue issue : issues) {
            html.append("<tr>")
                    .append("<td class='").append(issue.getSeverity()).append("'>").append(escape(Messages.forSeverity(issue.getSeverity()))).append("</td>")
                    .append("<td>").append(escape(issue.getCategory())).append("</td>")
                    .append("<td>").append(escape(issue.getTitle())).append("</td>")
                    .append("<td>").append(escape(issue.getDescription())).append("<br><br><i>").append(escape(issue.getExplanation())).append("</i></td>")
                    .append("<td>").append(escape(Messages.forStatus(issue.getStatus()))).append("</td>")
                    .append("</tr>");
        }
        html.append("</table>");

        html.append("<h2>").append(escape(Messages.get("report.failureLog", failureLog.size()))).append("</h2>");
        html.append("<table><tr><th>").append(escape(Messages.get("report.column.time"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.source"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.eventId"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.level"))).append("</th>")
                .append("<th>").append(escape(Messages.get("report.column.message"))).append("</th></tr>");
        for (FailureLogEntry entry : failureLog) {
            html.append("<tr>")
                    .append("<td>").append(escape(entry.timeCreated())).append("</td>")
                    .append("<td>").append(escape(entry.source())).append("</td>")
                    .append("<td>").append(escape(entry.eventId())).append("</td>")
                    .append("<td>").append(escape(entry.level())).append("</td>")
                    .append("<td>").append(escape(entry.message())).append("</td>")
                    .append("</tr>");
        }
        html.append("</table>");

        html.append("<h2>").append(escape(Messages.get("report.repairLogHeading"))).append("</h2><p>")
                .append(escape(Messages.get("report.repairLogBody", com.desktopdoctor.repair.RepairExecutor.getLogFile().toString())))
                .append("</p>");

        html.append("</body></html>");

        Files.writeString(file, html.toString());
        return file;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
