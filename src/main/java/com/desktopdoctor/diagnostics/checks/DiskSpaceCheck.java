package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.DeleteTempFilesAction;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.util.ArrayList;
import java.util.List;

public final class DiskSpaceCheck implements DiagnosticCheck {

    private static final long GB = 1024L * 1024 * 1024;

    @Override
    public String getCategory() {
        return "Disk";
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

                if (usable < GB) {
                    issues.add(new Issue("Disk",
                            "Critically low disk space on " + store,
                            String.format("Only %.2f GB free (%.1f%% used) on %s.", usable / (double) GB, usedPercent, store),
                            Severity.CRITICAL,
                            new DeleteTempFilesAction()));
                } else if (usable < 5 * GB || usedPercent > 90) {
                    issues.add(new Issue("Disk",
                            "Low disk space on " + store,
                            String.format("%.2f GB free (%.1f%% used) on %s.", usable / (double) GB, usedPercent, store),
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
