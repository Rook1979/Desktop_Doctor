package com.desktopdoctor.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;

/**
 * Runs external commands (PowerShell, in practice) without ever building a
 * shell string out of untrusted input -- every argument is passed as its own
 * element of the process argv, so the OS never re-parses a concatenated
 * command line.
 */
public final class ProcessRunner {

    private static final ExecutorService STREAM_READERS = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "desktop-doctor-stream-reader");
        t.setDaemon(true);
        return t;
    });

    private ProcessRunner() {
    }

    public static ProcessResult runPowerShell(String script, Duration timeout) {
        List<String> command = List.of(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy", "Bypass",
                "-Command", script
        );
        return run(command, timeout);
    }

    /**
     * Runs an arbitrary (possibly multi-line, quote-heavy) script via -EncodedCommand. Java does not
     * escape embedded double quotes when building a Windows command line, so passing such a script
     * through -Command gets it re-split into separate words; Base64 of UTF-16LE text survives intact.
     */
    public static ProcessResult runPowerShellEncoded(String script, Duration timeout) {
        String encoded = java.util.Base64.getEncoder()
                .encodeToString(script.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
        return run(List.of(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy", "Bypass",
                "-EncodedCommand", encoded
        ), timeout);
    }

    public static ProcessResult run(List<String> command, Duration timeout) {
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            Process process = builder.start();

            Future<String> stdoutFuture = STREAM_READERS.submit(() -> readAll(process.getInputStream()));
            Future<String> stderrFuture = STREAM_READERS.submit(() -> readAll(process.getErrorStream()));

            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new ProcessResult(-1, "", "Timed out after " + timeout);
            }

            String stdout = stdoutFuture.get(5, TimeUnit.SECONDS);
            String stderr = stderrFuture.get(5, TimeUnit.SECONDS);
            return new ProcessResult(process.exitValue(), stdout, stderr);
        } catch (IOException | InterruptedException | ExecutionException | TimeoutException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return new ProcessResult(-1, "", "Failed to run command: " + e.getMessage());
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }

    /**
     * Escapes a value for safe interpolation inside a single-quoted
     * PowerShell string literal (doubles embedded single quotes).
     */
    public static String escapeForSingleQuotedPs(String value) {
        return value.replace("'", "''");
    }
}
