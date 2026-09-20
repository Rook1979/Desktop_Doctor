package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;

public final class EnableDefenderRealtimeAction implements RepairAction {

    @Override
    public String getTitle() {
        return Messages.get("repair.enableDefender.title");
    }

    @Override
    public String getDescription() {
        return Messages.get("repair.enableDefender.description");
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.HIGH;
    }

    @Override
    public RepairResult execute() {
        if (!AdminCheck.isElevated()) {
            return RepairResult.failed(Messages.get("repair.notElevated.defenderSettings"));
        }
        ProcessResult result = ProcessRunner.runPowerShell(
                "Set-MpPreference -DisableRealtimeMonitoring $false", Duration.ofSeconds(20));
        if (result.succeeded()) {
            return RepairResult.ok(Messages.get("repair.enableDefender.success"));
        }
        String error = result.stderr().isBlank() ? Messages.get("repair.unknownError") : result.stderr().trim();
        return RepairResult.failed(Messages.get("repair.enableDefender.failure", error));
    }
}
