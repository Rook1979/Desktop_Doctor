package com.desktopdoctor.util;

import java.time.Duration;

/**
 * Windows does not allow a running process to elevate its own token in
 * place -- an admin-vs-standard process is fixed at creation time. The only
 * real mechanism is to launch a brand new elevated process (which triggers
 * the UAC consent prompt) and exit the current one. This class automates
 * that whole sequence into one call, so the user only has to click one
 * button and answer the UAC prompt, instead of manually closing the app,
 * finding its shortcut, right-clicking, and choosing "Run as administrator".
 *
 * Relaunches with the exact same command and arguments the current process
 * was started with (via ProcessHandle), so this works identically whether
 * running from `mvn javafx:run` or from an installed, packaged app.
 */
public final class ElevationLauncher {

    private ElevationLauncher() {
    }

    public static ElevationResult relaunchElevated() {
        ProcessHandle.Info info = ProcessHandle.current().info();
        String command = info.command().orElse(null);
        if (command == null) {
            return ElevationResult.failed(Messages.get("elevation.error.unknownCommand"));
        }
        String[] args = info.arguments().orElse(new String[0]);

        StringBuilder argumentList = new StringBuilder();
        for (String arg : args) {
            if (argumentList.length() > 0) {
                argumentList.append(",");
            }
            argumentList.append("'").append(ProcessRunner.escapeForSingleQuotedPs(arg)).append("'");
        }

        String script = "Start-Process -FilePath '" + ProcessRunner.escapeForSingleQuotedPs(command) + "'" +
                (argumentList.length() > 0 ? " -ArgumentList " + argumentList : "") +
                " -Verb RunAs";

        ProcessResult result = ProcessRunner.runPowerShell(script, Duration.ofSeconds(20));
        if (result.succeeded()) {
            return ElevationResult.ok();
        }
        String error = result.stderr().isBlank() ? Messages.get("elevation.error.cancelled") : result.stderr().trim();
        return ElevationResult.failed(error);
    }
}
