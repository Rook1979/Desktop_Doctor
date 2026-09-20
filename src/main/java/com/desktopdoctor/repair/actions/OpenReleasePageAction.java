package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;
import com.desktopdoctor.util.Messages;

import java.awt.Desktop;
import java.net.URI;

/**
 * Opens the new release's GitHub page in the default browser. Deliberately
 * does not download or install anything itself -- there is no auto-updater
 * here, by design; the user reviews and installs the new version themselves.
 */
public final class OpenReleasePageAction implements RepairAction {

    private final String releaseUrl;

    public OpenReleasePageAction(String releaseUrl) {
        this.releaseUrl = releaseUrl;
    }

    @Override
    public String getTitle() {
        return Messages.get("repair.openReleasePage.title");
    }

    @Override
    public String getDescription() {
        return Messages.get("repair.openReleasePage.description", releaseUrl);
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.LOW;
    }

    @Override
    public RepairResult execute() {
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                return RepairResult.failed(Messages.get("repair.openReleasePage.failure", Messages.get("repair.unknownError")));
            }
            Desktop.getDesktop().browse(URI.create(releaseUrl));
            return RepairResult.ok(Messages.get("repair.openReleasePage.success"));
        } catch (Exception e) {
            return RepairResult.failed(Messages.get("repair.openReleasePage.failure", String.valueOf(e.getMessage())));
        }
    }
}
