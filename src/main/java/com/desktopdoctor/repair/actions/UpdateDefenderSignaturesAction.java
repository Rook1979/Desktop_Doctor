package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.AdminCheck;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;

public final class UpdateDefenderSignaturesAction implements RepairAction {

    @Override
    public String getTitle() {
        return "Update Windows Defender virus definitions";
    }

    @Override
    public String getDescription() {
        return "Runs Update-MpSignature to download the latest antivirus definitions. " +
                "Requires administrator privileges and internet access.";
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.LOW;
    }

    @Override
    public RepairResult execute() {
        if (!AdminCheck.isElevated()) {
            return RepairResult.failed("Desktop Doctor is not running as Administrator. " +
                    "Restart it elevated to update Defender signatures.");
        }
        ProcessResult result = ProcessRunner.runPowerShell("Update-MpSignature", Duration.ofSeconds(60));
        if (result.succeeded()) {
            return RepairResult.ok("Virus definitions updated.");
        }
        return RepairResult.failed("Could not update definitions: " +
                (result.stderr().isBlank() ? "unknown error" : result.stderr().trim()));
    }
}
