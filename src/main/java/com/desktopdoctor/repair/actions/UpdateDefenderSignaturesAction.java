package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;

public final class UpdateDefenderSignaturesAction implements RepairAction {

    @Override
    public String getTitle() {
        return Messages.get("repair.updateDefender.title");
    }

    @Override
    public String getDescription() {
        return Messages.get("repair.updateDefender.description");
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.LOW;
    }

    @Override
    public RepairResult execute() {
        if (!AdminCheck.isElevated()) {
            return RepairResult.failed(Messages.get("repair.notElevated.defenderUpdate"));
        }
        ProcessResult result = ProcessRunner.runPowerShell("Update-MpSignature", Duration.ofSeconds(60));
        if (result.succeeded()) {
            return RepairResult.ok(Messages.get("repair.updateDefender.success"));
        }
        String error = result.stderr().isBlank() ? Messages.get("repair.unknownError") : result.stderr().trim();
        return RepairResult.failed(Messages.get("repair.updateDefender.failure", error));
    }
}
