package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.AdminCheck;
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
        return "Start service: " + serviceName;
    }

    @Override
    public String getDescription() {
        return "Runs Start-Service on '" + serviceName + "', which is configured to start automatically " +
                "but is currently stopped. Requires administrator privileges.";
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.MEDIUM;
    }

    @Override
    public RepairResult execute() {
        if (!AdminCheck.isElevated()) {
            return RepairResult.failed("Desktop Doctor is not running as Administrator. " +
                    "Restart it elevated to start Windows services.");
        }
        String escaped = ProcessRunner.escapeForSingleQuotedPs(serviceName);
        ProcessResult result = ProcessRunner.runPowerShell(
                "Start-Service -Name '" + escaped + "'", Duration.ofSeconds(20));
        if (result.succeeded()) {
            return RepairResult.ok("Service '" + serviceName + "' started.");
        }
        return RepairResult.failed("Could not start '" + serviceName + "': " +
                (result.stderr().isBlank() ? "unknown error" : result.stderr().trim()));
    }
}
