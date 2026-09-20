package com.desktopdoctor.diagnostics.checks;

import com.desktopdoctor.diagnostics.DiagnosticCheck;
import com.desktopdoctor.diagnostics.Issue;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.actions.DeleteTempFilesAction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class TempFilesCheck implements DiagnosticCheck {

    private static final long MB = 1024L * 1024;
    private static final long THRESHOLD_MB = 500;
    private static final List<Path> TEMP_DIRS = List.of(
            Path.of(System.getProperty("java.io.tmpdir")),
            Path.of("C:\\Windows\\Temp")
    );

    @Override
    public String getCategory() {
        return "Disk";
    }

    @Override
    public List<Issue> run() {
        long totalBytes = 0;
        for (Path dir : TEMP_DIRS) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (var stream = Files.walk(dir)) {
                totalBytes += stream
                        .filter(Files::isRegularFile)
                        .mapToLong(p -> {
                            try {
                                return Files.size(p);
                            } catch (IOException e) {
                                return 0L;
                            }
                        })
                        .sum();
            } catch (IOException e) {
                // Permission-denied subfolders are common in Windows\Temp; ignore and continue.
            }
        }

        long totalMb = totalBytes / MB;
        if (totalMb < THRESHOLD_MB) {
            return List.of();
        }
        return List.of(new Issue("Disk",
                "Temporary files are taking up significant space",
                String.format("Temp folders contain roughly %d MB of files.", totalMb),
                Severity.MEDIUM,
                new DeleteTempFilesAction()));
    }
}
