package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.Messages;
import com.desktopdoctor.util.ProcessResult;
import com.desktopdoctor.util.ProcessRunner;

import java.time.Duration;
import java.util.List;

/**
 * Deliberately does NOT download or install updates itself. Opens the
 * standard Windows Update settings page so the user reviews and installs
 * through Microsoft's own UI -- no risk of triggering a silent install or
 * an unexpected reboot.
 */
public final class OpenWindowsUpdateSettingsAction implements RepairAction {

    @Override
    public String getTitle() {
        return Messages.get("repair.openWindowsUpdate.title");
    }

    @Override
    public String getDescription() {
        return Messages.get("repair.openWindowsUpdate.description");
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.LOW;
    }

    @Override
    public RepairResult execute() {
        ProcessResult result = ProcessRunner.run(
                List.of("cmd.exe", "/c", "start", "", "ms-settings:windowsupdate"),
                Duration.ofSeconds(10));
        if (result.succeeded()) {
            return RepairResult.ok(Messages.get("repair.openWindowsUpdate.success"));
        }
        String error = result.stderr().isBlank() ? Messages.get("repair.unknownError") : result.stderr().trim();
        return RepairResult.failed(Messages.get("repair.openWindowsUpdate.failure", error));
    }
}
