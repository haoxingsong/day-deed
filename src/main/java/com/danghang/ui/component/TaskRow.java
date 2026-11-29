package com.danghang.ui.component;

import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import com.danghang.ui.AppContext;
import com.danghang.ui.UiUtils;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * 今日列表中的一行任务：拖拽手柄、勾选、图标、名称备注、连续天数徽标与操作菜单。
 */
public final class TaskRow extends HBox {

    private final AppContext ctx;
    private final TaskDef task;
    private final StackPane check;
    private final StackPane iconBox;
    private final Label checkMark;
    private final Label nameLabel;
    private final Label noteLabel;
    private final Label streakBadge;
    private final Label dragHandle;
    private final Button more;
    private final ContextMenu menu;
    private final Runnable onToggle;

    private boolean completed;

    public TaskRow(AppContext ctx, TaskDef task, TaskSnapshot snapshot, int streakDays,
                   Runnable onToggle, Runnable onEdit, Runnable onArchive, Runnable onDelete) {
        this.ctx = ctx;
        this.task = task;
        this.onToggle = onToggle;
        this.completed = snapshot.completed();

        getStyleClass().add("task-row");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(12);
        setPadding(new Insets(11, 14, 11, 10));
        setMaxWidth(Double.MAX_VALUE);

        String taskHex = UiUtils.hex(accentColor());
        Region colorBar = new Region();
        colorBar.getStyleClass().add("task-color-bar");
        colorBar.setMinSize(4, 28);
        colorBar.setPrefSize(4, 28);
        colorBar.setMaxSize(4, 28);
        colorBar.setStyle("-fx-background-color: " + taskHex + "; -fx-background-radius: 999;");

        dragHandle = new Label("⋮⋮");
        dragHandle.getStyleClass().add("drag-handle");
        dragHandle.setTooltip(new Tooltip("拖动调整顺序"));
        dragHandle.setOnMouseClicked(event -> event.consume());

        checkMark = new Label("✓");
        checkMark.getStyleClass().add("task-check-mark");
        checkMark.setVisible(completed);

        check = new StackPane(checkMark);
        check.getStyleClass().add("task-check");
        check.setMinSize(26, 26);
        check.setPrefSize(26, 26);
        check.setMaxSize(26, 26);
        check.setCursor(javafx.scene.Cursor.HAND);
        check.setOnMouseClicked(event -> {
            event.consume();
            if (event.getButton() == MouseButton.PRIMARY) {
                onToggle.run();
            }
        });

        iconBox = new StackPane();
        iconBox.getStyleClass().add("task-icon");
        iconBox.setMinSize(34, 34);
        iconBox.setPrefSize(34, 34);
        iconBox.setMaxSize(34, 34);
        // 用任务主色的浅色底衬托图标，让颜色在列表中一眼可辨
        iconBox.setStyle("-fx-background-color: " + taskHex + "22; -fx-background-radius: 11;");
        if (task.icon() != null && !task.icon().isBlank()) {
            Label glyph = new Label(task.icon());
            glyph.getStyleClass().add("task-icon-glyph");
            glyph.setTextFill(UiUtils.color(task.color(), ctx.theme().palette().accent()));
            iconBox.getChildren().add(glyph);
        } else {
            Circle dot = new Circle(5);
            dot.setFill(UiUtils.color(task.color(), ctx.theme().palette().accent()));
            iconBox.getChildren().add(dot);
        }

        nameLabel = new Label(task.name());
        nameLabel.getStyleClass().add("task-name");
        noteLabel = new Label(task.note() == null ? "" : task.note());
        noteLabel.getStyleClass().add("task-note");
        noteLabel.setVisible(task.note() != null && !task.note().isBlank());
        noteLabel.setManaged(noteLabel.isVisible());

        VBox textBox = new VBox(3, nameLabel, noteLabel);
        textBox.setAlignment(Pos.CENTER_LEFT);
        textBox.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(textBox, Priority.ALWAYS);

        streakBadge = new Label();
        streakBadge.getStyleClass().add("streak-badge");
        updateStreak(streakDays);

        menu = new ContextMenu();
        menu.getStyleClass().add("dh-context-menu");
        MenuItem edit = new MenuItem("编辑任务");
        edit.setOnAction(event -> onEdit.run());
        MenuItem archive = new MenuItem("归档任务…");
        archive.setOnAction(event -> onArchive.run());
        MenuItem delete = new MenuItem("永久删除…");
        delete.getStyleClass().add("danger-menu-item");
        delete.setOnAction(event -> onDelete.run());
        menu.getItems().addAll(edit, archive, new SeparatorMenuItem(), delete);

        more = new Button("⋯");
        more.getStyleClass().add("row-more");
        more.setFocusTraversable(false);
        more.setOnAction(event -> menu.show(more, javafx.geometry.Side.BOTTOM, -8, 6));
        more.setOnMouseClicked(event -> event.consume());

        setOnContextMenuRequested(event -> menu.show(this, event.getScreenX(), event.getScreenY()));

        getChildren().addAll(colorBar, dragHandle, check, iconBox, textBox, streakBadge, more);

        setOnMouseClicked(event -> {
            if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 1) {
                return;
            }
            if (isInside(event.getTarget(), more) || isInside(event.getTarget(), dragHandle)) {
                return;
            }
            onToggle.run();
        });

        applyVisualState();
    }

    public TaskDef task() {
        return task;
    }

    public Label dragHandle() {
        return dragHandle;
    }

    /** 刷新完成状态与连续天数（不触发动画）。 */
    public void applyState(TaskSnapshot snapshot, int streakDays) {
        this.completed = snapshot.completed();
        applyVisualState();
        updateStreak(streakDays);
    }

    /** 勾选/取消后的动画。 */
    public void playToggleAnimation(boolean nowCompleted) {
        if (nowCompleted) {
            Timeline pop = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(check.scaleXProperty(), 1.0),
                            new KeyValue(check.scaleYProperty(), 1.0)),
                    new KeyFrame(Duration.millis(110),
                            new KeyValue(check.scaleXProperty(), 1.22, javafx.animation.Interpolator.EASE_OUT),
                            new KeyValue(check.scaleYProperty(), 1.22, javafx.animation.Interpolator.EASE_OUT)),
                    new KeyFrame(Duration.millis(280),
                            new KeyValue(check.scaleXProperty(), 1.0, javafx.animation.Interpolator.EASE_IN),
                            new KeyValue(check.scaleYProperty(), 1.0, javafx.animation.Interpolator.EASE_IN)));
            pop.play();
            if (!getStyleClass().contains("flash")) {
                getStyleClass().add("flash");
                PauseTransition pause = new PauseTransition(Duration.millis(520));
                pause.setOnFinished(event -> getStyleClass().remove("flash"));
                pause.play();
            }
        } else {
            Timeline shrink = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(check.scaleXProperty(), 1.0)),
                    new KeyFrame(Duration.millis(90), new KeyValue(check.scaleXProperty(), 0.88)),
                    new KeyFrame(Duration.millis(180), new KeyValue(check.scaleXProperty(), 1.0)));
            shrink.play();
        }
    }

    /** 勾选按钮在屏幕上的中心位置，用于彩带喷射起点。 */
    public javafx.geometry.Point2D checkCenterIn(javafx.scene.Node ancestor) {
        javafx.geometry.Bounds bounds = check.localToScene(check.getLayoutBounds());
        return ancestor.sceneToLocal(bounds.getCenterX(), bounds.getCenterY());
    }

    private void applyVisualState() {
        checkMark.setVisible(completed);
        toggleClass(this, "done", completed);
        toggleClass(check, "done", completed);
        toggleClass(nameLabel, "done", completed);
        if (completed) {
            // 完成态沿用任务主色，让选择颜色在完成后依然清晰可见
            String hex = UiUtils.hex(accentColor());
            check.setStyle("-fx-background-color: " + hex + "; -fx-border-color: " + hex + ";");
        } else {
            check.setStyle("");
        }
    }

    private void updateStreak(int streakDays) {
        boolean show = streakDays > 0;
        streakBadge.setText("连续 " + streakDays + " 天");
        streakBadge.setVisible(show);
        streakBadge.setManaged(show);
    }

    private static void toggleClass(javafx.scene.Node node, String styleClass, boolean enabled) {
        if (enabled) {
            if (!node.getStyleClass().contains(styleClass)) {
                node.getStyleClass().add(styleClass);
            }
        } else {
            node.getStyleClass().remove(styleClass);
        }
    }

    private static boolean isInside(Object target, javafx.scene.Node ancestor) {
        if (!(target instanceof javafx.scene.Node node)) {
            return false;
        }
        javafx.scene.Node cursor = node;
        while (cursor != null) {
            if (cursor == ancestor) {
                return true;
            }
            cursor = cursor.getParent();
        }
        return false;
    }

    /** 供外部更新颜色（通常主题切换会整体刷新）。 */
    public Color accentColor() {
        return UiUtils.color(task.color(), ctx.theme().palette().accent());
    }
}
