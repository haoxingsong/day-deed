package com.danghang.ui;

import com.danghang.AppInfo;
import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.Settings;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import com.danghang.service.DayService;
import com.danghang.service.SampleData;
import com.danghang.service.StatsService;
import com.danghang.service.TimeSource;
import com.danghang.service.UpdateService;
import com.danghang.service.UpdateService.UpdateInfo;
import com.danghang.store.AppPaths;
import com.danghang.store.BackupService;
import com.danghang.store.DataException;
import com.danghang.store.DataStore;
import com.danghang.ui.TaskEditorDialog.Draft;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 应用上下文：持有服务与数据，集中处理任务编辑、数据导入导出等跨页面动作。
 */
public final class AppContext {

    private static final Logger LOG = Logger.getLogger(AppContext.class.getName());

    private final AppData data;
    private final DataStore store;
    private final BackupService backups;
    private final DayService dayService;
    private final StatsService stats;
    private final TimeSource time;
    private final ThemeManager theme;
    private final SoundPlayer sound;
    private final AppPaths paths;
    private final Stage stage;
    private final UpdateService updates = new UpdateService();

    private MainShell shell;

    public AppContext(AppData data, DataStore store, BackupService backups, DayService dayService,
                      StatsService stats, TimeSource time, ThemeManager theme, SoundPlayer sound,
                      AppPaths paths, Stage stage) {
        this.data = data;
        this.store = store;
        this.backups = backups;
        this.dayService = dayService;
        this.stats = stats;
        this.time = time;
        this.theme = theme;
        this.sound = sound;
        this.paths = paths;
        this.stage = stage;
    }

    public void setShell(MainShell shell) {
        this.shell = shell;
    }

    public AppData data() {
        return data;
    }

    public DataStore store() {
        return store;
    }

    public BackupService backups() {
        return backups;
    }

    public DayService dayService() {
        return dayService;
    }

    public StatsService stats() {
        return stats;
    }

    public TimeSource time() {
        return time;
    }

    public ThemeManager theme() {
        return theme;
    }

    public SoundPlayer sound() {
        return sound;
    }

    public AppPaths paths() {
        return paths;
    }

    public Stage stage() {
        return stage;
    }

    public Window window() {
        return stage;
    }

    public boolean save() {
        try {
            store.save(data);
            return true;
        } catch (DataException e) {
            LOG.log(Level.SEVERE, "保存失败", e);
            UiUtils.error(stage, theme, "保存失败", e.getMessage());
            return false;
        }
    }

    public void saveOnExit() {
        try {
            store.save(data);
        } catch (DataException e) {
            LOG.log(Level.SEVERE, "退出前保存失败", e);
        }
    }

    public void refreshAll() {
        if (shell != null) {
            shell.refreshCurrent();
        }
    }

    /** 跨天刷新：通知所有页面更新，保留当前页签。 */
    public void onDayChanged() {
        if (shell != null) {
            shell.onDayChanged();
        }
    }

    public void navigate(Page page) {
        if (shell != null) {
            shell.navigate(page);
        }
    }

    public void openHistory(LocalDate date) {
        if (shell != null) {
            shell.openHistory(date);
        }
    }

    public void showError(String header, String content) {
        UiUtils.error(stage, theme, header, content);
    }

    public void showInfo(String header, String content) {
        UiUtils.info(stage, theme, header, content);
    }

    // ---------------------------------------------------------------- 任务管理

    public void createTask() {
        TaskEditorDialog.show(stage, theme, null, null, null, null).ifPresent(this::applyNewTask);
    }

    private void applyNewTask(Draft draft) {
        int order = data.getTasks().stream().mapToInt(TaskDef::sortOrder).max().orElse(-1) + 1;
        TaskDef task = new TaskDef(UUID.randomUUID().toString(), draft.name(), draft.note(),
                draft.color(), draft.icon(), time.today(), null, order);
        data.addTask(task);
        dayService.syncToday(data);
        if (save()) {
            refreshAll();
        }
    }

    public void editTask(TaskDef task) {
        TaskEditorDialog.show(stage, theme, task.name(), task.note(), task.color(), task.icon())
                .ifPresent(draft -> {
                    TaskDef updated = task
                            .withName(draft.name())
                            .withNote(draft.note())
                            .withColor(draft.color())
                            .withIcon(draft.icon());
                    data.replaceTask(updated);
                    // 仅同步今天：历史记录保留旧名称与颜色
                    dayService.syncToday(data);
                    if (save()) {
                        refreshAll();
                    }
                });
    }

    public void archiveTask(TaskDef task) {
        boolean ok = UiUtils.confirm(stage, theme,
                "归档「" + task.name() + "」？",
                "归档后它不再出现在今日列表，也不会再计入应完成天数；历史记录与统计仍会保留，之后可以在设置页恢复。",
                "归档");
        if (!ok) {
            return;
        }
        data.replaceTask(task.withArchivedAt(time.today()));
        dayService.syncToday(data);
        if (save()) {
            refreshAll();
        }
    }

    /** 永久删除任务：连同全部历史记录一并移除，不可撤销。 */
    public void deleteTask(TaskDef task) {
        boolean ok = UiUtils.confirm(stage, theme,
                "永久删除「" + task.name() + "」？",
                "这是不可撤销的操作：任务本身以及它在全部历史记录里的打卡情况都会被清除，统计也会随之变化。\n\n"
                        + "如果只是不想再看到它，建议改用「归档」——今日列表隐藏，但历史与统计都会保留。\n\n"
                        + "确认这是一次误创建，仍要永久删除吗？",
                "永久删除");
        if (!ok) {
            return;
        }
        List<TaskDef> tasks = new ArrayList<>(data.getTasks());
        tasks.removeIf(t -> t.id().equals(task.id()));
        data.setTasks(tasks);

        Iterator<Map.Entry<String, DayRecord>> it = data.getDays().entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, DayRecord> entry = it.next();
            DayRecord record = entry.getValue();
            List<TaskSnapshot> kept = record.items().stream()
                    .filter(s -> !s.taskId().equals(task.id()))
                    .toList();
            if (kept.size() == record.items().size()) {
                continue;
            }
            if (kept.isEmpty()) {
                it.remove();
            } else {
                entry.setValue(record.withItems(kept));
            }
        }

        dayService.syncToday(data);
        if (save()) {
            refreshAll();
        }
    }

    public void restoreTask(TaskDef task) {
        data.replaceTask(task.withArchivedAt(null));
        dayService.syncToday(data);
        if (save()) {
            refreshAll();
        }
    }

    public void setTaskOrder(java.util.List<TaskDef> orderedActiveTasks) {
        for (int i = 0; i < orderedActiveTasks.size(); i++) {
            TaskDef task = orderedActiveTasks.get(i);
            if (task.sortOrder() != i) {
                data.replaceTask(task.withSortOrder(i));
            }
        }
        dayService.syncToday(data);
        if (save()) {
            refreshAll();
        }
    }

    // ---------------------------------------------------------------- 示例数据

    public void loadSampleData() {
        boolean ok = UiUtils.confirm(stage, theme,
                "载入示例数据？",
                "会先清空当前全部任务与记录，再写入一组虚构的示例任务与最近 24 天的打卡记录，方便快速体验。",
                "载入示例");
        if (!ok) {
            return;
        }
        SampleData.install(data, dayService);
        if (save()) {
            navigate(Page.TODAY);
        }
    }

    public void clearSampleData() {
        boolean ok = UiUtils.confirm(stage, theme,
                "清空示例数据？",
                "将移除全部示例任务及其记录，你自己后来创建的任务与记录会保留。",
                "清空示例");
        if (!ok) {
            return;
        }
        SampleData.clear(data);
        dayService.syncToday(data);
        if (save()) {
            refreshAll();
        }
    }

    // ---------------------------------------------------------------- 备份与导入导出

    public void exportTo(File file) {
        try {
            store.exportTo(file.toPath(), data);
            showInfo("导出完成", "数据已保存到：\n" + file.getAbsolutePath());
        } catch (DataException e) {
            LOG.log(Level.WARNING, "导出失败", e);
            showError("导出失败", e.getMessage());
        }
    }

    public void importFrom(File file) {
        AppData imported;
        try {
            imported = store.readFrom(file.toPath());
        } catch (DataException e) {
            LOG.log(Level.WARNING, "导入校验失败", e);
            showError("无法导入该文件", e.getMessage());
            return;
        }
        boolean ok = UiUtils.confirm(stage, theme,
                "导入会覆盖当前全部数据",
                "文件校验通过。导入前会自动把当前数据备份到数据目录的 backups 子目录。",
                "覆盖并导入");
        if (!ok) {
            return;
        }
        try {
            backups.backup(data, "before-import");
            backups.prune(7);
        } catch (DataException e) {
            LOG.log(Level.WARNING, "导入前备份失败", e);
            showError("导入已取消", "导入前的自动备份失败，为安全起见未覆盖现有数据：\n" + e.getMessage());
            return;
        }
        data.copyFrom(imported);
        dayService.settle(data);
        dayService.syncToday(data);
        if (save()) {
            navigate(Page.TODAY);
            showInfo("导入完成", "已还原 " + data.getTasks().size() + " 个任务、"
                    + data.getDays().size() + " 天记录。");
        }
    }

    public void restoreBackup(Path backupFile) {
        boolean ok = UiUtils.confirm(stage, theme,
                "用该备份覆盖当前数据？",
                backupFile.getFileName() + "\n当前数据会先自动备份一份，再恢复为所选备份。",
                "恢复备份");
        if (!ok) {
            return;
        }
        try {
            AppData restored = backups.restore(backupFile);
            backups.backup(data, "before-restore");
            backups.prune(7);
            data.copyFrom(restored);
            dayService.settle(data);
            dayService.syncToday(data);
            if (save()) {
                navigate(Page.TODAY);
                showInfo("恢复完成", "已从备份恢复。");
            }
        } catch (DataException e) {
            LOG.log(Level.WARNING, "恢复备份失败", e);
            showError("恢复失败", e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 检查更新

    /** 检查 GitHub 上的新版本；manual 为 true 时无论是否自动检查都执行并给出结果提示。 */
    public void checkForUpdates(boolean manual) {
        if (!manual && !data.getSettings().isUpdateCheckEnabled()) {
            return;
        }
        Thread thread = new Thread(() -> {
            Optional<UpdateInfo> found = Optional.empty();
            Exception failure = null;
            try {
                found = updates.checkForUpdate(AppInfo.VERSION);
            } catch (Exception e) {
                failure = e;
            }
            Optional<UpdateInfo> result = found;
            Exception error = failure;
            Platform.runLater(() -> handleUpdateResult(result, error, manual));
        }, "danghang-update-check");
        thread.setDaemon(true);
        thread.start();
    }

    private void handleUpdateResult(Optional<UpdateInfo> found, Exception error, boolean manual) {
        if (error != null) {
            LOG.log(Level.WARNING, "检查更新失败", error);
            if (manual) {
                showError("检查更新失败", "暂时无法连接 GitHub，请稍后再试。\n" + error.getMessage());
            }
            return;
        }
        if (found.isEmpty()) {
            if (manual) {
                showInfo("已是最新版本", "当前版本 v" + AppInfo.VERSION + " 已是最新。");
            }
            return;
        }

        UpdateInfo info = found.get();
        Settings settings = data.getSettings();
        if (!manual) {
            if (info.version().equals(settings.getSkippedVersion())
                    || info.version().equals(settings.getLastNotifiedVersion())) {
                return;
            }
            settings.setLastNotifiedVersion(info.version());
            save();
        }

        UpdateDialog.Choice choice = UpdateDialog.show(stage, theme, info, AppInfo.VERSION);
        if (choice == UpdateDialog.Choice.UPDATE) {
            downloadAndInstall(info);
        } else if (choice == UpdateDialog.Choice.SKIP) {
            settings.setSkippedVersion(info.version());
            save();
        }
    }

    private void downloadAndInstall(UpdateInfo info) {
        Path dir = paths.root().resolve("updates");
        Path target = dir.resolve(info.msiName());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "创建更新目录失败", e);
            showError("无法开始更新", "无法创建更新目录：\n" + dir + "\n" + e.getMessage());
            return;
        }

        UpdateDialog.ProgressHandle progress = UpdateDialog.openProgress(stage, theme, info.version());
        Thread thread = new Thread(() -> {
            try {
                updates.download(info, target,
                        fraction -> Platform.runLater(() -> progress.update(fraction,
                                "已下载 " + Math.round(fraction * 100) + "%")));
                Platform.runLater(() -> {
                    progress.update(1, "下载完成，正在启动安装程序…");
                    progress.close();
                    try {
                        UpdateInstaller.installAndExit(target);
                        Platform.exit();
                    } catch (IOException e) {
                        LOG.log(Level.SEVERE, "启动安装失败", e);
                        showError("无法启动安装", "安装包已下载到：\n" + target
                                + "\n\n请手动双击安装。\n" + e.getMessage());
                    }
                });
            } catch (Exception e) {
                LOG.log(Level.WARNING, "下载更新失败", e);
                Platform.runLater(() -> {
                    progress.close();
                    showError("更新下载失败", e.getMessage()
                            + "\n\n也可以到发布页手动下载最新版：\n" + info.releaseUrl());
                });
            }
        }, "danghang-update-download");
        thread.setDaemon(true);
        thread.start();
    }

    public void log(String message, Throwable error) {
        LOG.log(Level.INFO, message, error);
    }
}
