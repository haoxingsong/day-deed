package com.danghang;

import com.danghang.model.AppData;
import com.danghang.service.DayService;
import com.danghang.service.StatsService;
import com.danghang.service.SystemTimeSource;
import com.danghang.service.TimeSource;
import com.danghang.store.AppPaths;
import com.danghang.store.BackupService;
import com.danghang.store.DataException;
import com.danghang.store.DataStore;
import com.danghang.store.SingleInstanceLock;
import com.danghang.ui.AppContext;
import com.danghang.ui.MainShell;
import com.danghang.ui.SoundPlayer;
import com.danghang.ui.ThemeManager;
import com.danghang.ui.UiUtils;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * 应用入口：单实例锁、数据恢复、主题、主界面、跨天刷新与退出落盘。
 */
public final class DangHangApp extends Application {

    private static final Logger LOG = Logger.getLogger(DangHangApp.class.getName());
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private AppPaths paths;
    private DataStore store;
    private BackupService backups;
    private AppData data;
    private TimeSource time;
    private DayService dayService;
    private StatsService stats;
    private ThemeManager theme;
    private SoundPlayer sound;
    private AppContext ctx;
    private SingleInstanceLock lock;
    private Stage stage;
    private Timeline ticker;
    private Timeline midnightTimer;

    private boolean lockBusy;
    private String fatalMessage;
    private String startupNotice;
    private boolean recoveredFromBackup;

    @Override
    public void init() {
        paths = AppPaths.defaultPaths();
        setupLogging();
        try {
            Files.createDirectories(paths.root());
        } catch (IOException e) {
            fatalMessage = "无法创建数据目录：" + paths.root() + "\n" + e.getMessage();
            LOG.log(Level.SEVERE, "创建数据目录失败", e);
            return;
        }
        try {
            lock = SingleInstanceLock.tryAcquire(paths.lockFile());
            if (lock == null) {
                lockBusy = true;
                return;
            }
            store = new DataStore(paths.root());
            backups = new BackupService(paths.backupDir(), store);
            time = new SystemTimeSource();
            dayService = new DayService(time);
            stats = new StatsService(time);
            boolean hadData = store.exists();
            loadWithRecovery();
            dayService.settle(data);
            dayService.syncToday(data);
            store.save(data);
            if (hadData && !recoveredFromBackup) {
                backups.backup(data, "startup");
                backups.prune(7);
            }
        } catch (IOException e) {
            fatalMessage = "无法初始化应用：" + e.getMessage();
            LOG.log(Level.SEVERE, "初始化失败", e);
        } catch (DataException e) {
            fatalMessage = e.getMessage();
            LOG.log(Level.SEVERE, "数据初始化失败", e);
        }
    }

    /** 主数据损坏时：另存损坏文件、尝试从最新备份恢复，否则以空数据启动并提示。 */
    private void loadWithRecovery() throws DataException {
        try {
            data = store.load();
        } catch (DataException e) {
            LOG.log(Level.SEVERE, "主数据读取失败，尝试恢复备份", e);
            Path corruptCopy = null;
            try {
                if (Files.exists(store.dataFile())) {
                    corruptCopy = store.dataFile().resolveSibling(
                            "danghang-corrupt-" + LocalDateTime.now().format(STAMP) + ".json");
                    Files.move(store.dataFile(), corruptCopy, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException io) {
                LOG.log(Level.WARNING, "另存损坏文件失败", io);
            }
            Path latest = backups.latestValidBackup();
            if (latest != null) {
                try {
                    data = backups.restore(latest);
                    recoveredFromBackup = true;
                    startupNotice = "主数据文件无法读取，已自动从备份「" + latest.getFileName() + "」恢复。\n"
                            + (corruptCopy == null ? "" : "损坏文件已另存为：" + corruptCopy.getFileName());
                    return;
                } catch (DataException restoreError) {
                    LOG.log(Level.SEVERE, "备份恢复失败", restoreError);
                }
            }
            data = new AppData();
            startupNotice = "主数据文件无法读取，已新建空数据。"
                    + (corruptCopy == null ? "" : "\n原文件已另存为：" + corruptCopy.getFileName())
                    + "\n可在设置页尝试从备份恢复。";
        }
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        if (fatalMessage != null) {
            showBlockingMessage("无法启动当行", fatalMessage);
            Platform.exit();
            return;
        }
        if (lockBusy) {
            showBlockingMessage("当行已经在运行", "检测到另一个「当行」窗口正在运行。\n请切换到已打开的窗口；如确认没有，请稍后重试。");
            Platform.exit();
            return;
        }

        theme = new ThemeManager(data.getSettings());
        sound = new SoundPlayer(data.getSettings());
        ctx = new AppContext(data, store, backups, dayService, stats, time, theme, sound, paths, stage);
        MainShell shell = new MainShell(ctx);
        ctx.setShell(shell);

        Scene scene = new Scene(shell.root(), windowWidth(), windowHeight());
        UiUtils.applyCommon(scene);
        theme.attach(scene);

        stage.setScene(scene);
        stage.setTitle("当行");
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        loadIcons();
        stage.focusedProperty().addListener((obs, old, focused) -> {
            if (focused) {
                checkDate();
            }
        });
        stage.setOnCloseRequest(event -> {
            if (ctx != null) {
                ctx.saveOnExit();
            }
        });
        stage.show();

        startTimers();
        PauseTransition updateDelay = new PauseTransition(Duration.seconds(3));
        updateDelay.setOnFinished(event -> ctx.checkForUpdates(false));
        updateDelay.play();
        if (startupNotice != null) {
            String notice = startupNotice;
            Platform.runLater(() -> UiUtils.info(stage, theme, "数据提示", notice));
        }
        LOG.info("当行启动完成，数据文件：" + store.dataFile());
    }

    private void loadIcons() {
        for (String path : new String[]{"/icons/app.png", "/icons/danghang-32.png"}) {
            try (InputStream in = DangHangApp.class.getResourceAsStream(path)) {
                if (in != null) {
                    stage.getIcons().add(new Image(in));
                }
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.FINE, "图标加载失败：" + path, e);
            }
        }
    }

    /** 初始窗口尺寸：适配屏幕可用区域，同时不低于 960×640。 */
    private static double windowWidth() {
        javafx.geometry.Rectangle2D bounds = javafx.stage.Screen.getPrimary().getVisualBounds();
        return Math.min(1240, Math.max(960, bounds.getWidth() - 80));
    }

    private static double windowHeight() {
        javafx.geometry.Rectangle2D bounds = javafx.stage.Screen.getPrimary().getVisualBounds();
        return Math.min(820, Math.max(640, bounds.getHeight() - 80));
    }

    private void startTimers() {
        // 每 12 秒比对一次日期：兼顾休眠唤醒、系统时间或时区被修改
        ticker = new Timeline(new KeyFrame(Duration.seconds(12), event -> checkDate()));
        ticker.setCycleCount(Timeline.INDEFINITE);
        ticker.play();
        scheduleMidnight();
    }

    private void scheduleMidnight() {
        if (midnightTimer != null) {
            midnightTimer.stop();
        }
        LocalDateTime now = time.now();
        LocalDateTime nextMidnight = time.today().plusDays(1).atStartOfDay();
        long delayMillis = Math.max(1000, java.time.Duration.between(now, nextMidnight).toMillis() + 1500);
        midnightTimer = new Timeline(new KeyFrame(Duration.millis(delayMillis), event -> {
            checkDate();
            scheduleMidnight();
        }));
        midnightTimer.play();
        LOG.fine("下一次零点刷新将在 " + delayMillis + " 毫秒后触发");
    }

    /** 日期变化时结算并刷新界面；界面更新只在 FX 线程执行。 */
    private void checkDate() {
        if (data == null || ctx == null) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::checkDate);
            return;
        }
        theme.refreshSystemPreference();
        LocalDate today = time.today();
        if (today.equals(data.getLastActiveDate())) {
            return;
        }
        List<LocalDate> filled = dayService.settle(data);
        dayService.syncToday(data);
        ctx.save();
        ctx.onDayChanged();
        LOG.info("进入新的一天 " + today + "，补齐 " + filled.size() + " 天记录");
    }

    private void setupLogging() {
        try {
            Files.createDirectories(paths.logDir());
            FileHandler handler = new FileHandler(
                    paths.logDir().resolve("app.log").toString(), 1_000_000, 3, true);
            handler.setEncoding("UTF-8");
            handler.setFormatter(new SimpleFormatter());
            Logger.getLogger("").addHandler(handler);
            Logger.getLogger("").setLevel(Level.INFO);
        } catch (IOException e) {
            System.err.println("日志初始化失败：" + e.getMessage());
        }
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            LOG.log(Level.SEVERE, "未捕获异常", error);
            try {
                Platform.runLater(() -> {
                    if (stage != null && stage.isShowing() && theme != null) {
                        UiUtils.error(stage, theme, "出现了一个意外错误", String.valueOf(error));
                    }
                });
            } catch (IllegalStateException ignored) {
                // JavaFX 尚未启动时忽略界面提示
            }
        });
    }

    private void showBlockingMessage(String header, String content) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("当行");
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }

    @Override
    public void stop() {
        if (ticker != null) {
            ticker.stop();
        }
        if (midnightTimer != null) {
            midnightTimer.stop();
        }
        if (ctx != null) {
            ctx.saveOnExit();
        }
        if (lock != null) {
            lock.close();
        }
        LOG.info("当行已退出");
    }

    /** 供测试或调试读取当前数据文件路径。 */
    Path dataFile() {
        return paths == null ? null : paths.dataFile();
    }
}
