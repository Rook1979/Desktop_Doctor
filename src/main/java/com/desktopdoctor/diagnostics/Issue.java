package com.desktopdoctor.diagnostics;

import com.desktopdoctor.repair.RepairAction;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class Issue {

    private final String id;
    private final String category;
    private final String title;
    private final String description;
    private final String explanation;
    private final Severity severity;
    private final Instant detectedAt;
    private final RepairAction repairAction;

    private IssueStatus status = IssueStatus.OPEN;

    /**
     * @param description what Desktop Doctor found (the facts: numbers, names, states)
     * @param explanation what that thing on the computer actually is, and why the finding
     *                    is (or isn't) worth acting on -- written for someone without a
     *                    technical background
     */
    public Issue(String category, String title, String description, String explanation,
                 Severity severity, RepairAction repairAction) {
        this.id = UUID.randomUUID().toString();
        this.category = category;
        this.title = title;
        this.description = description;
        this.explanation = explanation;
        this.severity = severity;
        this.detectedAt = Instant.now();
        this.repairAction = repairAction;
    }

    public static Issue advisory(String category, String title, String description, String explanation, Severity severity) {
        return new Issue(category, title, description, explanation, severity, null);
    }

    public String getId() {
        return id;
    }

    public String getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getExplanation() {
        return explanation;
    }

    public Severity getSeverity() {
        return severity;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public Optional<RepairAction> getRepairAction() {
        return Optional.ofNullable(repairAction);
    }

    public IssueStatus getStatus() {
        return status;
    }

    public void setStatus(IssueStatus status) {
        this.status = status;
    }
}
