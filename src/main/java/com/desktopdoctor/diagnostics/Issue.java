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
    private final Severity severity;
    private final Instant detectedAt;
    private final RepairAction repairAction;

    private String status = "Open";

    public Issue(String category, String title, String description, Severity severity, RepairAction repairAction) {
        this.id = UUID.randomUUID().toString();
        this.category = category;
        this.title = title;
        this.description = description;
        this.severity = severity;
        this.detectedAt = Instant.now();
        this.repairAction = repairAction;
    }

    public static Issue advisory(String category, String title, String description, Severity severity) {
        return new Issue(category, title, description, severity, null);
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

    public Severity getSeverity() {
        return severity;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public Optional<RepairAction> getRepairAction() {
        return Optional.ofNullable(repairAction);
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
