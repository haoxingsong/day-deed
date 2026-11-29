package com.danghang.ui;

import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Optional;

/**
 * 新建 / 编辑任务的对话框。仅返回用户填写的草稿，数据落地由调用方负责。
 */
public final class TaskEditorDialog {

    /** 用户填写的任务草稿。 */
    public record Draft(String name, String note, String color, String icon) {
    }

    private static final String[] COLORS = {
            "#2F6F5E", "#3D6E9E", "#8A6BA8", "#C2852F", "#B4513F",
            "#4C9AA8", "#7A8B3F", "#5B5F8F", "#A8577E", "#6B6B6B"
    };

    private static final String[] ICONS = {
            "书", "跑", "码", "水", "静", "学", "写", "算", "琴", "画", "药", "早", "夜", "家", "财", "旅"
    };

    private TaskEditorDialog() {
    }

    public static Optional<Draft> show(Window owner, ThemeManager theme, String currentName,
                                       String currentNote, String currentColor, String currentIcon) {
        Dialog<Draft> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(currentName == null ? "新建任务" : "编辑任务");
        UiUtils.applyTheme(dialog, theme);
        ButtonType save = new ButtonType("保存", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(cancel, save);

        TextField nameField = new TextField(currentName == null ? "" : currentName);
        nameField.setPromptText("例如：晨间阅读 30 分钟");
        nameField.getStyleClass().add("dh-text-field");

        TextField noteField = new TextField(currentNote == null ? "" : currentNote);
        noteField.setPromptText("可选，写一句给自己的提醒");
        noteField.getStyleClass().add("dh-text-field");

        String[] selectedColor = {currentColor == null || currentColor.isBlank() ? COLORS[0] : currentColor};
        ToggleGroup colorGroup = new ToggleGroup();
        FlowPane colorPane = new FlowPane(10, 10);
        for (String hex : COLORS) {
            ToggleButton swatch = new ToggleButton();
            swatch.setToggleGroup(colorGroup);
            swatch.getStyleClass().add("color-swatch");
            swatch.setStyle("-fx-background-color: " + hex + ";");
            swatch.setUserData(hex);
            if (hex.equalsIgnoreCase(selectedColor[0])) {
                swatch.setSelected(true);
            }
            colorPane.getChildren().add(swatch);
        }
        colorGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (selected == null) {
                // 再次点击已选颜色时不允许取消选择，始终保留一个颜色
                if (old != null) {
                    old.setSelected(true);
                }
                return;
            }
            selectedColor[0] = (String) selected.getUserData();
        });

        String[] selectedIcon = {currentIcon == null ? "" : currentIcon};
        TextField customIcon = new TextField();
        customIcon.getStyleClass().add("dh-text-field");
        customIcon.setPromptText("自拟图标，如：练");
        customIcon.setPrefColumnCount(6);
        customIcon.setTextFormatter(new javafx.scene.control.TextFormatter<String>(change -> {
            String text = change.getControlNewText();
            return text.codePointCount(0, text.length()) <= 2 ? change : null;
        }));

        ToggleGroup iconGroup = new ToggleGroup();
        FlowPane iconPane = new FlowPane(8, 8);
        ToggleButton none = new ToggleButton("无");
        none.setToggleGroup(iconGroup);
        none.getStyleClass().add("icon-swatch");
        none.setUserData("");
        iconPane.getChildren().add(none);
        for (String icon : ICONS) {
            ToggleButton button = new ToggleButton(icon);
            button.setToggleGroup(iconGroup);
            button.getStyleClass().add("icon-swatch");
            button.setUserData(icon);
            if (icon.equals(selectedIcon[0])) {
                button.setSelected(true);
            }
            iconPane.getChildren().add(button);
        }
        boolean customInitial = !selectedIcon[0].isEmpty() && !java.util.Arrays.asList(ICONS).contains(selectedIcon[0]);
        if (selectedIcon[0].isEmpty()) {
            none.setSelected(true);
        } else if (customInitial) {
            customIcon.setText(selectedIcon[0]);
        }

        boolean[] syncing = {false};
        iconGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (syncing[0] || selected == null) {
                return;
            }
            selectedIcon[0] = (String) selected.getUserData();
            syncing[0] = true;
            customIcon.clear();
            syncing[0] = false;
        });
        customIcon.textProperty().addListener((obs, old, text) -> {
            if (syncing[0]) {
                return;
            }
            String value = text == null ? "" : text.trim();
            syncing[0] = true;
            if (value.isEmpty()) {
                selectedIcon[0] = "";
                none.setSelected(true);
            } else {
                selectedIcon[0] = value;
                iconGroup.selectToggle(null);
            }
            syncing[0] = false;
        });

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(10);
        grid.add(UiUtils.label("名称", "field-label"), 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(UiUtils.label("备注", "field-label"), 0, 1);
        grid.add(noteField, 1, 1);
        grid.add(UiUtils.label("颜色", "field-label"), 0, 2);
        grid.add(colorPane, 1, 2);
        grid.add(UiUtils.label("图标", "field-label"), 0, 3);
        grid.add(iconPane, 1, 3);
        grid.add(UiUtils.label("自拟", "field-label"), 0, 4);
        grid.add(customIcon, 1, 4);
        GridPane.setHgrow(nameField, javafx.scene.layout.Priority.ALWAYS);
        GridPane.setHgrow(noteField, javafx.scene.layout.Priority.ALWAYS);

        Label hint = UiUtils.label("颜色与图标会显示在今日列表中。自拟图标可填 1–2 个字符（如「练」），会覆盖上方预设。历史记录保留当时的名称与颜色，编辑只影响今天及以后。", "hint-text");
        hint.setWrapText(true);

        VBox content = new VBox(16, grid, hint);
        content.setPadding(new Insets(4, 4, 0, 4));
        content.setPrefWidth(460);
        dialog.getDialogPane().setContent(content);

        javafx.scene.Node saveButton = dialog.getDialogPane().lookupButton(save);
        saveButton.setDisable(nameField.getText().isBlank() || nameField.getText().trim().isEmpty());
        nameField.textProperty().addListener((obs, old, text) ->
                saveButton.setDisable(text == null || text.isBlank()));

        dialog.setResultConverter(button -> {
            if (button != save) {
                return null;
            }
            return new Draft(nameField.getText().trim(), noteField.getText().trim(),
                    selectedColor[0], selectedIcon[0]);
        });

        javafx.application.Platform.runLater(nameField::requestFocus);
        return dialog.showAndWait();
    }
}
