/*
 * Copyright (c) 2008-2019 Emmanuel Dupuy.
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.util;

import java.io.File;

public class ConfigFileUtil {

    private static final String CONFIG_FILENAME = "jd-gui.cfg";

    private ConfigFileUtil() {
    }

    public static File getJDGUIConfigFile() {
        String configFilePath = System.getProperty(CONFIG_FILENAME);
        if (configFilePath != null && !configFilePath.isBlank()) {
            return new File(configFilePath);
        }

        PlatformService platform = PlatformService.getInstance();
        if (platform.isLinux()) {
            return linuxConfigFile();
        }
        if (platform.isWindows()) {
            return windowsConfigFile();
        }
        if (platform.isMac()) {
            return macConfigFile();
        }
        return new File(CONFIG_FILENAME);
    }

    private static File linuxConfigFile() {
        String xdgConfigHome = System.getenv("XDG_CONFIG_HOME");
        if (xdgConfigHome != null && !xdgConfigHome.isBlank()) {
            File dir = new File(xdgConfigHome);
            ensureDirectory(dir);
            if (dir.isDirectory()) {
                return new File(dir, CONFIG_FILENAME);
            }
            return new File(CONFIG_FILENAME);
        }
        return platformDirOrLegacy(new File(System.getProperty("user.home"), ".config"));
    }

    private static File windowsConfigFile() {
        String roamingConfigHome = System.getenv("APPDATA");
        if (roamingConfigHome != null && !roamingConfigHome.isBlank()) {
            File dir = new File(roamingConfigHome);
            ensureDirectory(dir);
            if (dir.isDirectory()) {
                return new File(dir, CONFIG_FILENAME);
            }
        }
        return new File(CONFIG_FILENAME);
    }

    private static File macConfigFile() {
        return platformDirOrLegacy(new File(System.getProperty("user.home"), "Library/Preferences"));
    }

    private static File platformDirOrLegacy(File platformDir) {
        File platformConfig = new File(platformDir, CONFIG_FILENAME);
        File legacyConfig = new File(CONFIG_FILENAME);
        if (!platformConfig.exists() && legacyConfig.isFile()) {
            return legacyConfig;
        }
        ensureDirectory(platformDir);
        if (platformDir.isDirectory()) {
            return platformConfig;
        }
        return legacyConfig;
    }

    private static void ensureDirectory(File dir) {
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }
}
