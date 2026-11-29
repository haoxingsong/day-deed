package com.danghang.ui;

import com.danghang.service.UpdateService.UpdateInfo;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.awt.Desktop;
import java.net.URI;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 更新提示与下载进度窗口。
 */
public final class UpdateDialog {

    private static final Logger LOG = Logger.getLogger(UpdateDialog.class.getName());

    public enum Choice {
        UPDATE, LATER, SKIP
    }

    private UpdateDialog() {
    }

    /** 展示新版本信息，返回用户选择。 */
    public static Choice show(Window owner, ThemeManager theme, UpdateInfo info, String currentVersion) {
        Dialog<Choice> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("发现新版本");
        UiUtils.applyTheme(dialog, theme);

        ButtonType update = new ButtonType("立即更新", ButtonBar.ButtonData.OK_DONE);
        ButtonType later = new ButtonType("稍后", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType skip = new ButtonType("跳过此版本", ButtonBar.ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().addAll(later, skip, update);

        Label title = UiUtils.label("当行 v" + info.version() + " 已发布", "about-title");
        Label subtitle = UiUtils.label("当前版本 v" + currentVersion + " · 更新包约 "
                + readableSize(info.msiSize()) + "，下载后会自动安装并重启。", "card-subtitle");
        subtitle.setWrapText(true);

        Label notes = new Label(info.notes() == null || info.notes().isBlank()
                ? "本次更新包含问题修复与体验改进。" : info.notes().trim());
        notes.setWrapText(true);
        notes.getStyleClass().add("hint-text");
        ScrollPane notesScroll = new ScrollPane(notes);
        notesScroll.setFitToWidth(true);
        notesScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        notesScroll.setPrefHeight(220);
        notesScroll.getStyleClass().add("dh-scroll");

        Hyperlink releaseLink = new Hyperlink("在浏览器中查看发布说明");
        releaseLink.getStyleClass().add("update-link");
        releaseLink.setOnAction(event -> {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(URI.create(info.releaseUrl()));
                }
            } catch (Exception e) {
                LOG.log(Level.FINE, "打开发布页失败", e);
            }
        });

        VBox content = new VBox(10, title, subtitle, notesScroll, releaseLink);
        content.setPadding(new Insets(4, 4, 0, 4));
        content.setPrefWidth(500);
        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(button -> {
            if (button == update) {
                return Choice.UPDATE;
            }
            if (button == skip) {
                return Choice.SKIP;
            }
            return Choice.LATER;
        });
        Optional<Choice> result = dialog.showAndWait();
        return result.orElse(Choice.LATER);
    }

    /** 打开不可关闭的下载进度窗口。 */
    public static ProgressHandle openProgress(Window owner, ThemeManager theme, String version) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("正在更新当行");
        stage.setResizable(false);
        stage.setOnCloseRequest(Event::consume);

        Label title = UiUtils.label("正在下载 当行 v" + version, "card-title");
        ProgressBar bar = new ProgressBar(0);
        bar.setPrefWidth(380);
        Label detail = UiUtils.label("准备下载…", "hint-text");

        VBox root = new VBox(12, title, bar, detail);
        root.setPadding(new Insets(22, 24, 22, 24));
        root.setPrefWidth(430);

        Scene scene = new Scene(root);
        scene.getStylesheets().setAll(theme.currentStylesheet());
        stage.setScene(scene);
        stage.show();
        return new ProgressHandle(stage, bar, detail);
    }

    private static String readableSize(long bytes) {
        if (bytes <= 0) {
            return "59 MB";
        }
        return String.format("%.1f MB", bytes / 1024d / 1024d);
    }

    /** 进度窗口句柄。 */
    public record ProgressHandle(Stage stage, ProgressBar bar, Label detail) {

        public void update(double fraction, String text) {
            bar.setProgress(Math.max(0, Math.min(1, fraction)));
            if (text != null) {
                detail.setText(text);
            }
        }

        public void close() {
            stage.close();
        }
    }
}
