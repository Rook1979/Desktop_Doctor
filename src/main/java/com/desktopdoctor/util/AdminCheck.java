package com.desktopdoctor.util;

import java.time.Duration;

/**
 * Some repairs (starting a service, changing Defender preferences) require
 * an elevated (Run as Administrator) process. `net session` succeeds only
 * when the current process already holds admin rights, with no UAC prompt
 * and no state change -- a standard, side-effect-free elevation probe.
 */
public final class AdminCheck {

    private AdminCheck() {
    }

    public static boolean isElevated() {
        ProcessResult result = ProcessRunner.run(
                java.util.List.of("cmd.exe", "/c", "net session >nul 2>&1"),
                Duration.ofSeconds(5)
        );
        return result.succeeded();
    }
}
