package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;

public final class StartServiceAction implements RepairAction {

    private final String serviceName;

    public StartServiceAction(String serviceName) {
        this.serviceName = serviceName;
    }

    @Override
    public String getTitle() {
        return Messages.get("repair.startService.title", serviceName);
    }

    @Override
    public String getDescription() {
        return Messages.get("repair.startService.description", serviceName);
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.MEDIUM;
    }

    @Override
    public RepairResult execute() {
        if (!AdminCheck.isElevated()) {
            return RepairResult.failed(Messages.get("repair.notElevated.service"));
        }
        String escaped = ProcessRunner.escapeForSingleQuotedPs(serviceName);
        ProcessResult result = ProcessRunner.runPowerShell(
                "Start-Service -Name '" + escaped + "'", Duration.ofSeconds(20));
        if (result.succeeded()) {
            return RepairResult.ok(Messages.get("repair.startService.success", serviceName));
        }
        String error = result.stderr().isBlank() ? Messages.get("repair.unknownError") : result.stderr().trim();
        return RepairResult.failed(Messages.get("repair.startService.failure", serviceName, error));
    }
}
