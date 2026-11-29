package com.danghang.store;

import java.nio.file.Path;

/**
 * 应用数据目录约定，全部位于用户主目录下的 .danghang。
 */
public final class AppPaths {

    private final Path root;

    public AppPaths(Path root) {
        this.root = root;
    }

    public static AppPaths defaultPaths() {
        return new AppPaths(Path.of(System.getProperty("user.home"), ".danghang"));
    }

    public Path root() {
        return root;
    }

    public Path dataFile() {
        return root.resolve("danghang.json");
    }

    public Path backupDir() {
        return root.resolve("backups");
    }

    public Path logDir() {
        return root.resolve("logs");
    }

    public Path lockFile() {
        return root.resolve("app.lock");
    }
}
