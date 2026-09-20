package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.DeleteTempFilesAction;
import com.desktopdoctor.util.Messages;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.util.ArrayList;
import java.util.List;

public final class DiskSpaceCheck implements DiagnosticCheck {

    private static final long GB = 1024L * 1024 * 1024;

    @Override
    public String getCategory() {
        return Messages.get("category.disk");
    }

    @Override
    public String getDisplayName() {
        return Messages.get("check.diskSpace.name");
    }

    @Override
    public List<Issue> run() {
        List<Issue> issues = new ArrayList<>();
        for (FileStore store : FileSystems.getDefault().getFileStores()) {
            try {
                long total = store.getTotalSpace();
                if (total <= 0) {
                    continue;
                }
                long usable = store.getUsableSpace();
                double usedPercent = 100.0 * (total - usable) / total;
                String freeGb = Messages.number("%.2f", usable / (double) GB);
                String usedPct = Messages.number("%.1f", usedPercent);
                String storeName = store.toString();

                if (usable < GB) {
                    issues.add(new Issue(getCategory(),
                            Messages.get("issue.diskSpace.critical.title", storeName),
                            Messages.get("issue.diskSpace.critical.description", freeGb, usedPct, storeName),
                            Messages.get("issue.diskSpace.explanation"),
                            Severity.CRITICAL,
                            new DeleteTempFilesAction()));
                } else if (usable < 5 * GB || usedPercent > 90) {
                    issues.add(new Issue(getCategory(),
                            Messages.get("issue.diskSpace.high.title", storeName),
                            Messages.get("issue.diskSpace.high.description", freeGb, usedPct, storeName),
                            Messages.get("issue.diskSpace.explanation"),
                            Severity.HIGH,
                            new DeleteTempFilesAction()));
                }
            } catch (IOException e) {
                // Unreadable file store (e.g. disconnected network drive); skip it.
            }
        }
        return issues;
    }
}
