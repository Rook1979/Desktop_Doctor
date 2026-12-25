# Desktop Doctor

A Java/JavaFX desktop diagnostic-and-repair assistant. **This v1 targets Windows only** (see [Scope](#scope) below).

Licensed under the [Apache License 2.0](LICENSE).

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

## Remote support (Fernwartung)

Desktop Doctor connects two computers so a technician on the **outside computer** can do
administrator work on the **host computer** remotely: system info, full diagnostic scans, the
built-in repairs, and **arbitrary PowerShell commands**. On the host, these run with Desktop Doctor's
own rights, so with full administrator rights when it runs elevated.

| Computer | Start | UI language |
|----------|-------|-------------|
| Host (the computer being serviced) | `Desktop Doctor.exe` -> **Fernwartung** | Always German |
| Technician (outside) | `Desktop Doctor Techniker.exe` (or `--technician`) | Follows that PC's Windows language (German/English) |

**Typical session**

1. Host: start Desktop Doctor **as administrator** (the Fernwartung screen warns and offers a restart
   button if it isn't, because admin commands fail without it). Open **Fernwartung** and click
   **Freigabe starten**.
2. Host reads the **Sitzungscode** (e.g. `7KQ2-M9XD-4TRA`) to the technician by phone.
3. Technician enters the host address, port (default `47800`) and code, then clicks **Connect**.
4. Host gets a consent dialog and clicks **Zulassen**. A red **FERNZUGRIFF AKTIV** badge then stays
   in the header for the whole session.
5. The host sees every command live in the **Protokoll**, can tick **Jeden Befehl einzeln
   bestätigen** to approve commands one by one, and can click **Verbindung trennen** at any time.

**Network.** The technician must be able to reach the host on TCP 47800 (same LAN, VPN, or a port
forward). If the host is behind a router the technician can't reach, flip the direction: the
technician picks **Wait for host** (and forwards their own port), and the host enters the
technician's address under **Oder zum Techniker verbinden**. Security is identical in both
directions. Windows Firewall will ask to allow Java/Desktop Doctor the first time a side listens.

**How it is secured** (see `com.desktopdoctor.remote.SessionCrypto`):

- **TLS 1.3 only.** Each side makes a fresh EC P-256 key and self-signed certificate for every
  session, and nothing long-lived is kept on disk.
- **Mutual authentication with the one-time code.** Each side proves it knows the code with a
  PBKDF2-stretched HMAC bound to *both* TLS certificate fingerprints and fresh nonces from both
  sides. A man-in-the-middle can't pass this, and the technician console aborts with a security
  warning if the host can't prove the code. The technician proves first, so someone probing the port
  learns nothing.
- **Brute force.** The code carries 60 bits of entropy. It is single-use (renewed after every
  successful login) and renewed after 5 wrong attempts.
- **Consent and visibility.** Nothing runs until the person at the host clicks *Zulassen*. Only one
  session runs at a time. A session ends after 60 minutes idle or when the app closes.
- **Audit trail.** Every connection attempt, decision and full command text goes to
  `%USERPROFILE%\.desktopdoctor\remote-session-log.txt`. Repairs also go to the normal repair log.

**Limits.** UAC prompts appear on the host's secure desktop and can't be answered remotely, so the
host must already be elevated. There is no screen sharing or file transfer. Commands are
non-interactive PowerShell (no prompts), with output returned when each command finishes and a
timeout of up to 60 minutes per command.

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
| System Updates | Windows updates available (not installed) | Yes - opens Windows Update settings |
| App Update  | A newer Desktop Doctor release exists     | Yes - opens the GitHub release page |

"No automatic repair" checks still show up as issues and go into the report -- they're just things
Desktop Doctor won't guess how to fix safely (e.g. it cannot know which of your 40 startup programs
you actually want).

## Updates: two different things, kept separate

Requested as one feature but deliberately implemented as two, since they're unrelated:

- **System updates** (`WindowsUpdateCheck`) -- is *Windows itself* missing updates? Queried through the
  built-in Windows Update Agent COM API (`Microsoft.Update.Session`), no extra PowerShell module
  needed. Its one-click action **opens the Windows Update settings page** rather than downloading or
  installing anything itself -- you review and install through Microsoft's own UI, with zero risk of
  Desktop Doctor triggering a surprise reboot or a failed silent install.
- **App updates** (`AppUpdateCheck`) -- is a *newer version of Desktop Doctor* available? Checks the
  GitHub Releases API for this repo (`com.desktopdoctor.app.UpdateConfig`) and compares against the
  running build's version (`com.desktopdoctor.app.AppVersion`, sourced from the Maven project version
  at build time). Its one-click action **opens the release page in your browser** -- there is no
  auto-updater; you download and run the new version yourself.

Both fail silently (no scary error) if there's no internet, GitHub is unreachable, or no release has
been published yet -- same policy as every other network-dependent check in this app.

## Restarting as Administrator

Windows does not allow a running process to elevate its own privileges in place -- that's an OS
restriction, not something any app can work around. Settings has a **"Restart as Administrator"**
button that automates the closest thing to it: it relaunches the exact same app, with a UAC consent
prompt, and closes the current (non-elevated) instance once the elevated one is confirmed to be
starting. So instead of manually closing the app, finding its shortcut, right-clicking, and choosing
"Run as administrator," it's one click plus the UAC prompt. Any scan results on screen are lost in
the process (a new process has no memory of the old one's state) -- re-run the scan afterward if you
need them. See `com.desktopdoctor.util.ElevationLauncher`.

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
privileges. Launch a terminal as Administrator before running `mvn javafx:run`, use **Settings ->
Restart as Administrator** once it's running (see above), or set a packaged shortcut to "Run as
administrator." Desktop Doctor detects and displays elevation status in the header bar and in
Settings, and any repair needing elevation will fail with a clear message (not silently) if you're
not elevated.

## Packaging: portable zip and German installer

```powershell
./packaging/windows/package.ps1
```

Builds the app, then uses `jpackage` (bundled with the JDK) to produce:

- **`target/dist/DesktopDoctor-<version>-windows-portable.zip`** -- a self-contained folder with
  `Desktop Doctor.exe` (host), `Desktop Doctor Techniker.exe` (technician console), its own private
  Java runtime and all jars. Unzip and run; no Java install, no admin rights needed. This is what
  the technician uses on the outside computer.
- **`target/dist/DesktopDoctor-<version>-Setup.exe`** -- a **German** installer for the host
  computer (Willkommen / Weiter / Installieren dialogs, choice of install folder, Start-menu and
  desktop shortcut "Desktop Doctor", uninstall via Windows Settings; re-running a newer Setup
  upgrades in place). The technician console is installed alongside but gets no shortcut. Built
  only when the WiX Toolset is available -- with JDK 24+ that is WiX 5 as a dotnet tool:

  ```powershell
  dotnet tool install --global wix --version 5.0.2
  wix extension add -g WixToolset.Util.wixext/5.0.2
  wix extension add -g WixToolset.UI.wixext/5.0.2
  ```

  (JDK 21's jpackage only understands the older WiX 3.) Without WiX the script still builds the zip.

The installer and the exes are not code-signed, so Windows SmartScreen shows "Der Computer wurde
durch Windows geschützt" on first run -- click *Weitere Informationen* -> *Trotzdem ausführen*.

The icon (`packaging/windows/app.ico`, a white stethoscope on a blue rounded square) is baked into
the generated `.exe` and used for the app's window/taskbar icon at runtime. Regenerate it any time
with `java tools/icon/GenerateIcon.java` (plain JDK, no build step) if you want a different design.

## Releasing (CI/CD)

`.github/workflows/ci.yml` builds and tests every push/PR. `.github/workflows/release.yml` runs on
any pushed tag matching `v*`: it builds the portable zip via the packaging script above and publishes
it (portable zip + German Setup .exe) as GitHub Release assets. To cut a release: bump `<version>` in `pom.xml`, commit, tag it
(`git tag v1.1.0 && git push origin v1.1.0`), and the workflow does the rest. This is also what makes
the in-app "check for app updates" feature meaningful -- it reads this repo's Releases via the GitHub
API.

## Architecture

```
com.desktopdoctor.app          - JavaFX Application entry point, AppVersion, UpdateConfig
com.desktopdoctor.ui            - FXML controllers (Dashboard, Reports, Settings)
com.desktopdoctor.diagnostics    - Issue/Severity model, DiagnosticCheck interface, DiagnosticEngine
com.desktopdoctor.diagnostics.checks - one class per real Windows check
com.desktopdoctor.repair         - RepairAction interface, RepairExecutor (the confirmation/logging gate)
com.desktopdoctor.repair.actions - one class per real repair
com.desktopdoctor.remote         - remote support: TLS 1.3 + session-code auth, host service, technician client
com.desktopdoctor.report         - failure log collection + HTML report generation
com.desktopdoctor.util           - process execution, admin-elevation check/relaunch, persisted settings, i18n
```

Adding a new check is: implement `DiagnosticCheck`, register it in
`DiagnosticEngine.createDefaultWindowsEngine()`. Adding a new repair is: implement `RepairAction` and
reference it from whichever check should offer it.

## Not implemented (by design, for now)

- macOS and Linux diagnostics/repairs (architecture supports adding them; see Scope).
- BIOS/UEFI anything.
- Any repair that requires guessing user intent (which startup apps to disable, which processes to
  kill for high CPU/memory) -- these stay advisory-only.
- Auto-updating: neither the Windows-update check nor the app-update check downloads or installs
  anything by itself -- both just take you to the standard place to do it yourself (Windows Update
  settings, or the GitHub release page).
