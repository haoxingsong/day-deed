package com.danghang.ui;

import com.danghang.model.Settings;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.util.Duration;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 主题管理：浅色 / 深色 / 跟随系统三档，切换时替换整份 CSS 并通知 Canvas、图表重新着色。
 */
public final class ThemeManager {

    private static final Logger LOG = Logger.getLogger(ThemeManager.class.getName());

    /** 主题档位。 */
    public enum Mode {
        LIGHT("浅色", "light"),
        DARK("深色", "dark"),
        SYSTEM("跟随系统", "system");

        private final String label;
        private final String key;

        Mode(String label, String key) {
            this.label = label;
            this.key = key;
        }

        public String label() {
            return label;
        }

        public String key() {
            return key;
        }

        public static Mode fromKey(String key) {
            for (Mode m : values()) {
                if (m.key.equals(key)) {
                    return m;
                }
            }
            return SYSTEM;
        }
    }

    private final Settings settings;
    private final List<Runnable> listeners = new ArrayList<>();
    private Scene scene;
    private boolean resolvedDark;
    private boolean attached;

    public ThemeManager(Settings settings) {
        this.settings = settings;
    }

    public void attach(Scene scene) {
        this.scene = scene;
        this.attached = true;
        resolvedDark = resolveDark();
        applyStylesheet();
        scene.getRoot().setOpacity(1);
        // 视图可能先于 attach 创建（例如启动时的今日页），这里补一次重绘通知
        notifyListeners();
    }

    public Settings settings() {
        return settings;
    }

    public Mode mode() {
        return Mode.fromKey(settings.getTheme());
    }

    public void setMode(Mode mode) {
        settings.setTheme(mode.key());
        resolvedDark = resolveDark();
        applyStylesheet();
        notifyListeners();
        animate();
    }

    public boolean isDark() {
        return resolvedDark;
    }

    public Palette palette() {
        return resolvedDark ? Palette.DARK : Palette.LIGHT;
    }

    /** 注册主题变化监听（Canvas 重绘、图表重着色）。 */
    public void addThemeListener(Runnable listener) {
        listeners.add(listener);
    }

    public String currentStylesheet() {
        return stylesheetFor(resolvedDark);
    }

    /** "跟随系统"档位下，检测系统深浅色是否变化，变化则立即应用。 */
    public void refreshSystemPreference() {
        if (!attached || mode() != Mode.SYSTEM) {
            return;
        }
        boolean dark = resolveDark();
        if (dark != resolvedDark) {
            resolvedDark = dark;
            applyStylesheet();
            notifyListeners();
            animate();
        }
    }

    private boolean resolveDark() {
        return switch (mode()) {
            case LIGHT -> false;
            case DARK -> true;
            case SYSTEM -> systemPrefersDark();
        };
    }

    private void applyStylesheet() {
        if (scene == null) {
            return;
        }
        String css = currentStylesheet();
        scene.getStylesheets().setAll(css);
        LOG.fine(() -> "应用主题：" + css);
    }

    private void notifyListeners() {
        for (Runnable listener : List.copyOf(listeners)) {
            try {
                listener.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "主题监听器执行失败", e);
            }
        }
    }

    private void animate() {
        if (scene == null) {
            return;
        }
        FadeTransition fade = new FadeTransition(Duration.millis(190), scene.getRoot());
        fade.setFromValue(0.82);
        fade.setToValue(1.0);
        fade.play();
    }

    private static String stylesheetFor(boolean dark) {
        String path = dark ? "/css/dark.css" : "/css/light.css";
        var url = ThemeManager.class.getResource(path);
        if (url == null) {
            throw new IllegalStateException("缺少样式文件 " + path);
        }
        return url.toExternalForm();
    }

    /**
     * 读取 Windows 个人化设置；任何失败都降级为浅色，绝不因此报错。
     */
    public static boolean systemPrefersDark() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (!os.contains("win")) {
            return false;
        }
        Process process = null;
        try {
            process = new ProcessBuilder("reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v", "AppsUseLightTheme")
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(2, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return false;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.ISO_8859_1))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.toUpperCase().contains("APPSUSELIGHTTHEME")) {
                        String normalized = line.toUpperCase().replace(" ", "");
                        if (normalized.endsWith("0X0")) {
                            return true;
                        }
                        if (normalized.endsWith("0X1")) {
                            return false;
                        }
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.log(Level.FINE, "读取系统主题失败，降级为浅色", e);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroy();
            }
        }
        return false;
    }

    /** 确保所有主题监听在 FX 线程执行。 */
    static void runOnFxThread(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
