package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;

public final class EnableDefenderRealtimeAction implements RepairAction {

    @Override
    public String getTitle() {
        return "Re-enable Windows Defender real-time protection";
    }

    @Override
    public String getDescription() {
        return "Runs Set-MpPreference -DisableRealtimeMonitoring $false. Requires administrator privileges.";
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.HIGH;
    }

    @Override
    public RepairResult execute() {
        if (!AdminCheck.isElevated()) {
            return RepairResult.failed("Desktop Doctor is not running as Administrator. " +
                    "Restart it elevated to change Defender settings.");
        }
        ProcessResult result = ProcessRunner.runPowerShell(
                "Set-MpPreference -DisableRealtimeMonitoring $false", Duration.ofSeconds(20));
        if (result.succeeded()) {
            return RepairResult.ok("Real-time protection re-enabled.");
        }
        return RepairResult.failed("Could not change Defender settings: " +
                (result.stderr().isBlank() ? "unknown error" : result.stderr().trim()));
    }
}
