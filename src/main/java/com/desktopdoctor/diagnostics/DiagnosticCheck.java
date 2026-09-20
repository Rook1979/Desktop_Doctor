package com.desktopdoctor.diagnostics;

import java.util.List;

/**
 * A single, focused probe (disk space, a service, an event log, ...).
 * Implementations must never throw for "nothing found" -- return an empty
 * list. A thrown exception is treated by {@link DiagnosticEngine} as the
 * check itself failing (e.g. the underlying OS command isn't available).
 */
public interface DiagnosticCheck {

    String getCategory();

    List<Issue> run() throws Exception;
}
