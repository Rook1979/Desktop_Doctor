package com.desktopdoctor.repair;

/**
 * A single, reversible-as-possible corrective action Desktop Doctor can take.
 * Every implementation must be safe to describe to a user BEFORE it runs --
 * {@link #getDescription()} is shown in the confirmation dialog, so it must
 * name exactly what will change on disk / in the registry / in a service.
 */
public interface RepairAction {

    String getTitle();

    String getDescription();

    RiskLevel getRiskLevel();

    RepairResult execute();
}
