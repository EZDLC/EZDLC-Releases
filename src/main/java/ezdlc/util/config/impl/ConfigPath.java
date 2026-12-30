package ezdlc.util.config.impl;

import java.nio.file.Path;
import java.nio.file.Paths;

public class ConfigPath {

    private static final String ROOT_DIR = "EZDLC";
    private static final String CONFIG_DIR = "configs";
    private static final String MISC_DIR = "misc";
    private static final String AUTO_DIR = "autocfg";
    private static final String CONFIG_FILE = "autoconfig.json";

    private static Path runDirectory = Paths.get("").toAbsolutePath();

    public static void init() {
        runDirectory = Paths.get("").toAbsolutePath();
    }

    public static Path getConfigDirectory() {
        return getRootDirectory().resolve(CONFIG_DIR).resolve(AUTO_DIR);
    }

    public static Path getMiscDirectory() {
        return getRootDirectory().resolve(MISC_DIR);
    }

    public static Path getRootDirectory() {
        if (runDirectory == null) {
            runDirectory = Paths.get("").toAbsolutePath();
        }
        return runDirectory.resolve(ROOT_DIR);
    }

    public static Path getConfigFile() {
        return getConfigDirectory().resolve(CONFIG_FILE);
    }
}