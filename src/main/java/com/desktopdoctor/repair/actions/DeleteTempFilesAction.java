package com.desktopdoctor.repair.actions;

import com.desktopdoctor.repair.RepairAction;
import com.desktopdoctor.repair.RepairResult;
import com.desktopdoctor.repair.RiskLevel;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Deletes regular files (not directories) under the user and system temp
 * folders. Files currently in use are simply skipped (their delete fails
 * and is counted, not thrown) -- nothing forces a handle closed.
 */
public final class DeleteTempFilesAction implements RepairAction {

    private final List<Path> targetDirs;

    public DeleteTempFilesAction() {
        this.targetDirs = List.of(
                Path.of(System.getProperty("java.io.tmpdir")),
                Path.of("C:\\Windows\\Temp")
        );
    }

    @Override
    public String getTitle() {
        return "Clear temporary files";
    }

    @Override
    public String getDescription() {
        return "Deletes files (not folders) inside:\n" +
                targetDirs.stream().map(Path::toString).reduce((a, b) -> a + "\n" + b).orElse("") +
                "\nFiles currently open/in use are left alone. This does not touch anything outside these two folders.";
    }

    @Override
    public RiskLevel getRiskLevel() {
        return RiskLevel.LOW;
    }

    @Override
    public RepairResult execute() {
        AtomicLong bytesFreed = new AtomicLong();
        AtomicLong filesDeleted = new AtomicLong();
        AtomicLong filesSkipped = new AtomicLong();

        for (Path dir : targetDirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try {
                Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        try {
                            long size = attrs.size();
                            Files.delete(file);
                            bytesFreed.addAndGet(size);
                            filesDeleted.incrementAndGet();
                        } catch (IOException e) {
                            filesSkipped.incrementAndGet();
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc) {
                        filesSkipped.incrementAndGet();
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException e) {
                // Directory itself could not be walked (permissions); move on.
            }
        }

        double freedMb = bytesFreed.get() / (1024.0 * 1024.0);
        return RepairResult.ok(String.format(
                "Freed %.1f MB (%d files deleted, %d skipped because they were in use or protected).",
                freedMb, filesDeleted.get(), filesSkipped.get()));
    }
}
