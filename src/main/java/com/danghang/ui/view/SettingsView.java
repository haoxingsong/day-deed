package com.danghang.ui.view;

import com.danghang.AppInfo;
import com.danghang.model.Settings;
import com.danghang.model.TaskDef;
import com.danghang.ui.AppContext;
import com.danghang.ui.AppPage;
import com.danghang.ui.ThemeManager;
import com.danghang.ui.UiUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.awt.Desktop;
import java.io.File;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 设置页：主题三档、体验开关、数据导入导出、备份恢复、归档任务管理与关于。
 */
public final class SettingsView implements AppPage {

    private static final Logger LOG = Logger.getLogger(SettingsView.class.getName());
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日");

    private final AppContext ctx;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(16);
    private final ScrollPane scroll = new ScrollPane();
    private final ToggleGroup themeGroup = new ToggleGroup();
    private final Map<ThemeManager.Mode, ToggleButton> themeButtons = new EnumMap<>(ThemeManager.Mode.class);
    private final CheckBox soundBox = new CheckBox("启用");
    private final CheckBox celebrationBox = new CheckBox("启用");
    private final CheckBox autoUpdateBox = new CheckBox("自动检查更新");
    private final VBox archivedList = new VBox(8);
    private final VBox backupList = new VBox(8);
    private final Button sampleButton = new Button();
    private final Label sampleHint = new Label();
    private boolean syncing;

    public SettingsView(AppContext ctx) {
        this.ctx = ctx;
        root.getStyleClass().add("page");
        root.setPadding(new Insets(26, 32, 20, 32));
        root.setTop(new VBox(4,
                UiUtils.label("按自己的方式", "page-overline"),
                UiUtils.label("设置", "page-title"),
                UiUtils.label("所有选择都保存在本机，下次启动会自动恢复。", "page-subtitle")));
        BorderPane.setMargin(root.getTop(), new Insets(0, 0, 16, 0));

        content.setPadding(new Insets(0, 6, 12, 0));
        content.getChildren().addAll(
                buildThemeCard(),
                buildExperienceCard(),
                buildDataCard(),
                buildBackupCard(),
                buildArchiveCard(),
                buildSampleCard(),
                buildAboutCard());
        scroll.setContent(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("dh-scroll");
        UiUtils.installFasterScrolling(scroll, 2.8);
        root.setCenter(scroll);

        ctx.theme().addThemeListener(this::syncControls);
        refresh();
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
        syncControls();
        rebuildArchived();
        rebuildBackups();
        Settings settings = ctx.data().getSettings();
        sampleButton.setText(ctx.data().isSampleData() ? "清空示例数据" : "载入示例数据");
        sampleHint.setText(ctx.data().isSampleData()
                ? "当前数据中包含示例任务，清空只会移除示例内容。"
                : "示例数据全部为虚构内容，可用于快速体验统计与热力图。载入前会清空现有任务与记录。");
    }

    private void syncControls() {
        syncing = true;
        ThemeManager.Mode mode = ctx.theme().mode();
        ToggleButton button = themeButtons.get(mode);
        if (button != null) {
            themeGroup.selectToggle(button);
        }
        Settings settings = ctx.data().getSettings();
        soundBox.setSelected(settings.isSoundEnabled());
        celebrationBox.setSelected(settings.isCelebrationEnabled());
        autoUpdateBox.setSelected(settings.isUpdateCheckEnabled());
        syncing = false;
    }

    private VBox buildThemeCard() {
        HBox segments = new HBox(8);
        for (ThemeManager.Mode mode : ThemeManager.Mode.values()) {
            ToggleButton button = new ToggleButton(mode.label());
            button.setToggleGroup(themeGroup);
            button.getStyleClass().add("chip");
            button.setUserData(mode);
            themeButtons.put(mode, button);
            segments.getChildren().add(button);
        }
        themeGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (syncing || selected == null) {
                return;
            }
            ThemeManager.Mode mode = (ThemeManager.Mode) selected.getUserData();
            ctx.theme().setMode(mode);
            ctx.save();
        });
        Label hint = UiUtils.label("「跟随系统」读取 Windows 的应用主题设置；读取失败时自动使用浅色。", "card-subtitle");
        hint.setWrapText(true);
        return card("外观", "浅色如宣纸暖白，深色如墨蓝夜航，两套主题都与图表、热力图联动。",
                segments, hint);
    }

    private VBox buildExperienceCard() {
        soundBox.getStyleClass().add("dh-check");
        soundBox.setSelected(ctx.data().getSettings().isSoundEnabled());
        soundBox.selectedProperty().addListener((obs, old, value) -> {
            if (syncing) {
                return;
            }
            ctx.data().getSettings().setSoundEnabled(value);
            ctx.save();
            if (value) {
                ctx.sound().preview();
            }
        });

        celebrationBox.getStyleClass().add("dh-check");
        celebrationBox.setSelected(ctx.data().getSettings().isCelebrationEnabled());
        celebrationBox.selectedProperty().addListener((obs, old, value) -> {
            if (syncing) {
                return;
            }
            ctx.data().getSettings().setCelebrationEnabled(value);
            ctx.save();
        });

        HBox soundRow = settingRow("完成音效", "打勾时播放一声轻响，可在专注时关闭。", soundBox);
        HBox celebrationRow = settingRow("庆祝动画", "打勾彩带与全部完成时的满屏庆祝。关闭后仍保留完成状态提示。",
                celebrationBox);
        return card("体验", null, soundRow, celebrationRow);
    }

    private VBox buildDataCard() {
        Button export = new Button("导出数据…");
        export.getStyleClass().add("ghost-button");
        export.setOnAction(event -> exportData());

        Button importButton = new Button("导入数据…");
        importButton.getStyleClass().add("ghost-button");
        importButton.setOnAction(event -> importData());

        Button openDir = new Button("打开数据目录");
        openDir.getStyleClass().add("ghost-button");
        openDir.setOnAction(event -> openDataDir());

        HBox buttons = new HBox(10, export, importButton, openDir);
        buttons.setAlignment(Pos.CENTER_LEFT);

        Label path = UiUtils.label("数据文件：" + ctx.store().dataFile(), "path-text");
        path.setWrapText(true);
        Label hint = UiUtils.label("每次启动自动保留最近 7 份备份；导出文件可作为长期存档。", "card-subtitle");
        hint.setWrapText(true);
        return card("数据", "所有数据都在本机，不上传任何服务器。", buttons, path, hint);
    }

    private VBox buildBackupCard() {
        Label hint = UiUtils.label("选择一份备份即可回滚；恢复前会先把当前数据再备份一次。", "card-subtitle");
        hint.setWrapText(true);
        return card("备份", null, backupList, hint);
    }

    private VBox buildArchiveCard() {
        Label hint = UiUtils.label("归档的任务不会出现在今日列表，也不会再计入应完成天数；历史与统计保留。",
                "card-subtitle");
        hint.setWrapText(true);
        Label title = UiUtils.label("已归档任务", "card-section-title");
        VBox card = card("任务管理", null, title, archivedList, hint);
        return card;
    }

    private VBox buildSampleCard() {
        sampleButton.getStyleClass().add("ghost-button");
        sampleButton.setOnAction(event -> {
            if (ctx.data().isSampleData()) {
                ctx.clearSampleData();
            } else {
                ctx.loadSampleData();
            }
            refresh();
        });
        sampleHint.getStyleClass().add("card-subtitle");
        sampleHint.setWrapText(true);
        return card("示例数据", null, sampleHint, sampleButton);
    }

    private VBox buildAboutCard() {
        Label name = UiUtils.label(AppInfo.NAME + "  v" + AppInfo.VERSION, "about-title");
        Label tech = UiUtils.label("Java 17 · JavaFX 17 · Jackson · Maven", "card-subtitle");
        Label tagline = UiUtils.label("「" + AppInfo.TAGLINE + "」——完全离线，无需账号，数据只在本机。", "card-subtitle");
        tagline.setWrapText(true);

        autoUpdateBox.getStyleClass().add("dh-check");
        autoUpdateBox.setSelected(ctx.data().getSettings().isUpdateCheckEnabled());
        autoUpdateBox.selectedProperty().addListener((obs, old, value) -> {
            if (syncing) {
                return;
            }
            ctx.data().getSettings().setUpdateCheckEnabled(value);
            ctx.save();
        });

        Button checkUpdate = new Button("检查更新");
        checkUpdate.getStyleClass().add("ghost-button");
        checkUpdate.setOnAction(event -> ctx.checkForUpdates(true));

        HBox updateRow = new HBox(14, autoUpdateBox, checkUpdate);
        updateRow.setAlignment(Pos.CENTER_LEFT);

        Label updateHint = UiUtils.label("启动时会自动检查 GitHub 上的新版本；发现更新后可一键下载并安装。",
                "card-subtitle");
        updateHint.setWrapText(true);
        return card("关于", null, name, tech, tagline, updateRow, updateHint);
    }

    private VBox card(String title, String subtitle, Node... body) {
        Label titleLabel = UiUtils.label(title, "card-title");
        VBox box = new VBox(10);
        box.getStyleClass().add("card");
        box.setPadding(new Insets(16, 18, 18, 18));
        box.getChildren().add(titleLabel);
        if (subtitle != null && !subtitle.isBlank()) {
            Label sub = UiUtils.label(subtitle, "card-subtitle");
            sub.setWrapText(true);
            box.getChildren().add(sub);
        }
        box.getChildren().addAll(body);
        return box;
    }

    private HBox settingRow(String title, String desc, CheckBox control) {
        VBox text = new VBox(2,
                UiUtils.label(title, "setting-title"),
                UiUtils.label(desc, "setting-desc"));
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(14, text, control);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("setting-row");
        row.setPadding(new Insets(10, 12, 10, 12));
        return row;
    }

    private void rebuildArchived() {
        archivedList.getChildren().clear();
        List<TaskDef> archived = ctx.data().archivedTasks();
        if (archived.isEmpty()) {
            archivedList.getChildren().add(UiUtils.label("还没有归档的任务。", "empty-hint"));
            return;
        }
        for (TaskDef task : archived) {
            Label name = UiUtils.label(task.name(), "archive-name");
            HBox.setHgrow(name, Priority.ALWAYS);
            Label date = UiUtils.label(task.archivedAt() == null ? "" : "归档于 " + task.archivedAt().format(DAY),
                    "archive-date");
            Button restore = new Button("恢复");
            restore.getStyleClass().add("small-button");
            restore.setOnAction(event -> ctx.restoreTask(task));
            HBox row = new HBox(12, name, date, restore);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("archive-row");
            row.setPadding(new Insets(8, 10, 8, 10));
            archivedList.getChildren().add(row);
        }
    }

    private void rebuildBackups() {
        backupList.getChildren().clear();
        List<Path> backups = ctx.backups().listBackups();
        if (backups.isEmpty()) {
            backupList.getChildren().add(UiUtils.label("暂无备份，下次启动会自动生成。", "empty-hint"));
            return;
        }
        int limit = Math.min(backups.size(), 7);
        for (int i = 0; i < limit; i++) {
            Path file = backups.get(i);
            String raw = file.getFileName().toString();
            Label name = UiUtils.label(friendlyBackupName(raw), "backup-name");
            HBox.setHgrow(name, Priority.ALWAYS);
            Button restore = new Button("恢复");
            restore.getStyleClass().add("small-button");
            restore.setOnAction(event -> ctx.restoreBackup(file));
            HBox row = new HBox(12, name, restore);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("backup-row");
            row.setPadding(new Insets(8, 10, 8, 10));
            backupList.getChildren().add(row);
        }
    }

    private String friendlyBackupName(String raw) {
        String name = raw.startsWith("danghang-") ? raw.substring("danghang-".length()) : raw;
        if (name.endsWith(".json")) {
            name = name.substring(0, name.length() - ".json".length());
        }
        String[] parts = name.split("-");
        if (parts.length >= 2) {
            String date = parts[0];
            String time = parts[1];
            String reason = parts.length > 2 ? parts[2] : "auto";
            String reasonText = switch (reason) {
                case "startup" -> "启动备份";
                case "beforeimport" -> "导入前备份";
                case "beforerestore" -> "恢复前备份";
                default -> "自动备份";
            };
            try {
                String pretty = date.substring(0, 4) + "-" + date.substring(4, 6) + "-" + date.substring(6, 8)
                        + " " + time.substring(0, 2) + ":" + time.substring(2, 4) + ":" + time.substring(4, 6);
                return pretty + " · " + reasonText;
            } catch (RuntimeException ignored) {
                return raw;
            }
        }
        return raw;
    }

    private void exportData() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("导出「当行」数据");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON 数据文件", "*.json"));
        chooser.setInitialFileName("当行备份-" + ctx.time().today() + ".json");
        File file = chooser.showSaveDialog(ctx.stage());
        if (file != null) {
            ctx.exportTo(file);
        }
    }

    private void importData() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("导入「当行」数据");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON 数据文件", "*.json"));
        File file = chooser.showOpenDialog(ctx.stage());
        if (file != null) {
            ctx.importFrom(file);
            refresh();
        }
    }

    private void openDataDir() {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(ctx.paths().root().toFile());
                return;
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "打开数据目录失败", e);
        }
        ctx.showInfo("数据目录", ctx.paths().root().toString());
    }
}
