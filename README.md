# Desktop Doctor

A Java/JavaFX desktop diagnostic-and-repair assistant. **This v1 targets Windows only** (see [Scope](#scope) below).

## Explanations and language

Clicking any issue in the Dashboard table fills the Details pane below it with two sections: **what
Desktop Doctor found** (the technical facts -- numbers, names, states) and **what this means** --
a plain-language explanation of what that part of the computer actually is, and why the finding is
(or isn't) something to act on. Aimed at someone without a technical background, not just at
developers.

The entire UI, every issue description, and every repair message follow the operating system's
configured display language automatically (via Java's `Locale.getDefault()`, which reflects Windows'
own language setting) -- there's no in-app language picker. Currently shipped: English (default/
fallback), German, Spanish, French. Any other configured Windows language falls back to English
rather than showing a mix of languages or raw translation keys. Adding another language is a matter
of adding one `src/main/resources/i18n/messages_XX.properties` file with the same keys as
`messages.properties` -- see `com.desktopdoctor.util.Messages`.

## Safety model

This is the most important part of this project, so it comes first:

- Every scan is **read-only**. Nothing is changed on your system just by clicking "Run Full Scan."
- Every issue that has an automatic fix shows a **Repair** button. Clicking it opens a confirmation
  dialog that states exactly what command will run and its risk level (LOW / MEDIUM / HIGH) *before*
  anything happens.
- The only way a repair runs without a confirmation dialog is the optional **"Automatically apply
  LOW-risk repairs"** setting (off by default, in Settings). Even with it on, MEDIUM and HIGH risk
  repairs (restarting a service, changing Windows Defender settings) always require your explicit
  confirmation.
- Every repair attempt -- confirmed or auto-applied -- is appended to a permanent log at
  `%USERPROFILE%\.desktopdoctor\repair-log.txt`.
- Desktop Doctor **never touches BIOS/UEFI firmware settings**. It has no code path that can.

## Scope

Requested as a cross-platform (Windows/macOS/Linux) tool with full repair autonomy. For this v1, the
following deliberate scope decisions were made (see conversation for rationale):

- **Windows only.** The build/dev environment this was created in is Windows, so this is the only
  platform whose diagnostics and repairs are actually implemented and testable end-to-end. The
  architecture (`DiagnosticCheck` / `RepairAction` interfaces) is OS-agnostic, so adding a
  `com.desktopdoctor.diagnostics.checks.mac` / `.linux` package and equivalent repair actions later is
  additive, not a rewrite.
- **Report + confirm, not full autonomy.** Every non-trivial repair requires a human click. This is a
  deliberate deviation from "full autonomy to repair issues" -- autonomously modifying a real OS
  (deleting files, stopping/starting services, changing security settings) with no human in the loop
  risks data loss and broken systems, and there is no way to make that safe by writing more code. If
  you want closer-to-autonomous behavior for specific low-risk actions (currently: clearing temp files,
  updating Defender signatures), turn on the auto-apply setting.
- **Native JavaFX UI**, not an embedded browser/JS frontend, per your choice during setup.

## What it checks (Windows)

| Category    | Check                                   | Automatic repair available? |
|-------------|------------------------------------------|------------------------------|
| Disk        | Free space per volume                    | Yes - clear temp files |
| Disk        | Temp folder size                         | Yes - clear temp files |
| Disk        | Physical disk SMART/health status        | No (advisory: back up + replace hardware) |
| Memory      | Physical RAM usage                       | No (advisory) |
| CPU         | Sustained system-wide CPU load           | No (advisory) |
| System      | Pending reboot                           | No (advisory: reboot) |
| Services    | Automatic services that aren't running   | Yes - start the service (needs admin) |
| Startup     | Number of sign-in startup programs       | No (advisory) |
| Security    | Windows Defender real-time protection    | Yes - re-enable it (needs admin, HIGH risk) |
| Security    | Windows Defender signature age           | Yes - update signatures (needs admin) |
| Event Log   | Repeated Error/Critical events (24h)     | No (advisory: investigate in Event Viewer) |

"No automatic repair" checks still show up as issues and go into the report -- they're just things
Desktop Doctor won't guess how to fix safely (e.g. it cannot know which of your 40 startup programs
you actually want).

## Reports

"Generate Report" produces a timestamped HTML file under `%USERPROFILE%\.desktopdoctor\reports\`,
containing every issue found in that scan plus the last 24 hours of Windows System/Application
Error and Critical event log entries, for a full record of what was wrong and what (if anything)
was done about it.

## Building and running

Requires JDK 21+ and Maven.

```powershell
mvn javafx:run
```

To run tests:

```powershell
mvn test
```

To build a runnable jar (JavaFX modules still need to be on the module path/classpath at runtime;
`javafx:run` handles that for you during development):

```powershell
mvn package
```

## Running with full repair capability

Some repairs (starting a service, changing Windows Defender settings) require administrator
privileges. Launch a terminal as Administrator before running `mvn javafx:run`, or package the app
and set its shortcut to "Run as administrator." Desktop Doctor detects and displays elevation status
in the header bar and in Settings, and any repair needing elevation will fail with a clear message
(not silently) if you're not elevated.

## Architecture

```
com.desktopdoctor.app          - JavaFX Application entry point
com.desktopdoctor.ui            - FXML controllers (Dashboard, Reports, Settings)
com.desktopdoctor.diagnostics    - Issue/Severity model, DiagnosticCheck interface, DiagnosticEngine
com.desktopdoctor.diagnostics.checks - one class per real Windows check
com.desktopdoctor.repair         - RepairAction interface, RepairExecutor (the confirmation/logging gate)
com.desktopdoctor.repair.actions - one class per real repair
com.desktopdoctor.report         - failure log collection + HTML report generation
com.desktopdoctor.util           - process execution, admin-elevation check, persisted settings
```

Adding a new check is: implement `DiagnosticCheck`, register it in
`DiagnosticEngine.createDefaultWindowsEngine()`. Adding a new repair is: implement `RepairAction` and
reference it from whichever check should offer it.

## Not implemented (by design, for now)

- macOS and Linux diagnostics/repairs (architecture supports adding them; see Scope).
- BIOS/UEFI anything.
- Any repair that requires guessing user intent (which startup apps to disable, which processes to
  kill for high CPU/memory) -- these stay advisory-only.
