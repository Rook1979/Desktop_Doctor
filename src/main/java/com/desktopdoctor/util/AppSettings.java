package com.desktopdoctor.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Small persisted preference set. Kept deliberately minimal: the one setting
 * that changes runtime behavior in a safety-relevant way is
 * autoApplyLowRisk, which is OFF by default. Everything above LOW risk
 * always requires an explicit confirmation dialog, regardless of this flag.
 */
public final class AppSettings {

    private static final Path SETTINGS_DIR = Path.of(System.getProperty("user.home"), ".desktopdoctor");
    private static final Path SETTINGS_FILE = SETTINGS_DIR.resolve("settings.properties");
    private static AppSettings instance;

    private boolean autoApplyLowRisk = false;

    private AppSettings() {
        load();
    }

    public static synchronized AppSettings getInstance() {
        if (instance == null) {
            instance = new AppSettings();
        }
        return instance;
    }

    public boolean isAutoApplyLowRisk() {
        return autoApplyLowRisk;
    }

    public void setAutoApplyLowRisk(boolean value) {
        this.autoApplyLowRisk = value;
        save();
    }

    public static Path getDataDir() {
        return SETTINGS_DIR;
    }

    private void load() {
        if (!Files.exists(SETTINGS_FILE)) {
            return;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(SETTINGS_FILE)) {
            props.load(in);
            autoApplyLowRisk = Boolean.parseBoolean(props.getProperty("autoApplyLowRisk", "false"));
        } catch (IOException e) {
            // Corrupt or unreadable settings file: fall back to safe defaults.
        }
    }

    private void save() {
        Properties props = new Properties();
        props.setProperty("autoApplyLowRisk", Boolean.toString(autoApplyLowRisk));
        try {
            Files.createDirectories(SETTINGS_DIR);
            try (OutputStream out = Files.newOutputStream(SETTINGS_FILE)) {
                props.store(out, "Desktop Doctor settings");
            }
        } catch (IOException e) {
            // Best-effort persistence; in-memory value still applies this session.
        }
    }
}
