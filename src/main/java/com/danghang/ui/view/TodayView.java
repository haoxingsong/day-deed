package com.danghang.ui.view;

import com.danghang.AppInfo;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import com.danghang.ui.AppContext;
import com.danghang.ui.AppPage;
import com.danghang.ui.Palette;
import com.danghang.ui.UiUtils;
import com.danghang.ui.component.ConfettiLayer;
import com.danghang.ui.component.ProgressRing;
import com.danghang.ui.component.TaskRow;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 今日视图：日期、进度环、任务打勾、彩带庆祝、拖拽排序与空状态引导。
 */
public final class TodayView implements AppPage {

    private static final String[] CELEBRATION_PHRASES = {
            "了不起，把今天过成了想要的样子。",
            "今天的所有约定，你都一一兑现了。",
            "清单清零，心里也跟着轻了。",
            "认真过完的一天，就是对自己的交代。",
            "你守住了对自己的承诺，漂亮。",
            "每一步都算数，今天一步没落。",
            "忙碌里也没丢掉自己，辛苦了。",
            "今天的你，比昨天更靠近想去的地方。",
            "全部划掉，今晚可以安心睡了。",
            "把该做的做完，是一种了不起的自由。"
    };

    private final AppContext ctx;
    private final Random random = new Random();
    private String lastPhrase;
    private final BorderPane root = new BorderPane();
    private final ScrollPane scroll = new ScrollPane();
    private final VBox list = new VBox(10);
    private final StackPane overlay = new StackPane();
    private final ConfettiLayer confetti;
    private final ProgressRing ring;
    private final Label dateLabel = new Label();
    private final Label titleLabel = new Label("今天");
    private final Label summaryLabel = new Label();
    private final Label countLabel = new Label();
    private final Label celebrationTitle = new Label("今日全部完成");
    private final Label celebrationSub = new Label("了不起，把今天过成了想要的样子。");
    private final HBox celebrationBanner = new HBox(14);
    private final Map<String, TaskRow> rowsById = new LinkedHashMap<>();
    private final Canvas emptyArt = new Canvas(168, 122);
    private boolean lastAllDone;
    private boolean initialized;

    public TodayView(AppContext ctx) {
        this.ctx = ctx;
        this.confetti = new ConfettiLayer(ctx.theme());
        this.confetti.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        this.ring = new ProgressRing(ctx.theme(), 86);

        root.getStyleClass().add("page");
        root.setPadding(new Insets(26, 32, 18, 32));
        root.setTop(buildHeader());
        root.setCenter(buildBody());
        ctx.theme().addThemeListener(() -> {
            drawEmptyArt();
            refresh();
        });
    }

    @Override
    public Node node() {
        return root;
    }

    private VBox buildHeader() {
        dateLabel.getStyleClass().add("page-overline");
        titleLabel.getStyleClass().add("page-title");
        summaryLabel.getStyleClass().add("page-subtitle");
        summaryLabel.setWrapText(true);

        VBox titleBox = new VBox(4, dateLabel, titleLabel, summaryLabel);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        Button addButton = new Button("＋ 新建任务");
        addButton.getStyleClass().add("primary-button");
        addButton.setOnAction(event -> ctx.createTask());

        VBox ringBox = new VBox(2, ring, UiUtils.label("今日进度", "ring-caption"));
        ringBox.setAlignment(Pos.CENTER);

        HBox topRow = new HBox(26, titleBox, addButton, ringBox);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Label check = new Label("✓");
        check.getStyleClass().add("celebration-check");
        VBox celebrationText = new VBox(2, celebrationTitle, celebrationSub);
        celebrationTitle.getStyleClass().add("celebration-title");
        celebrationSub.getStyleClass().add("celebration-sub");
        celebrationBanner.getChildren().addAll(check, celebrationText);
        celebrationBanner.getStyleClass().add("celebration-banner");
        celebrationBanner.setAlignment(Pos.CENTER_LEFT);
        celebrationBanner.setVisible(false);
        celebrationBanner.setManaged(false);

        VBox header = new VBox(16, topRow, celebrationBanner);
        header.setPadding(new Insets(0, 0, 18, 0));
        return header;
    }

    private VBox buildBody() {
        Label section = UiUtils.label("今日清单", "section-title");
        countLabel.getStyleClass().add("section-count");
        HBox sectionRow = new HBox(10, section, countLabel);
        sectionRow.setAlignment(Pos.BASELINE_LEFT);
        sectionRow.setPadding(new Insets(0, 0, 4, 2));

        list.setPadding(new Insets(0, 4, 12, 0));

        VBox content = new VBox(12, sectionRow, list);
        content.setPadding(new Insets(0, 8, 0, 0));

        scroll.setContent(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("dh-scroll");
        scroll.setPadding(new Insets(0));
        UiUtils.installFasterScrolling(scroll, 2.8);

        overlay.getChildren().addAll(scroll, confetti);
        StackPane.setAlignment(scroll, Pos.TOP_LEFT);
        StackPane.setAlignment(confetti, Pos.TOP_LEFT);
        return new VBox(overlay);
    }

    @Override
    public void refresh() {
        LocalDate today = ctx.time().today();
        dateLabel.setText(UiUtils.fullDate(today));
        DayRecord record = ctx.data().day(today).orElse(DayRecord.empty(today));
        updateHeader(record);
        rebuildRows(record);
        updateCelebration(record.allDone(), false);
        initialized = true;
    }

    @Override
    public void onDayChanged() {
        confetti.clearParticles();
        lastAllDone = false;
        refresh();
    }

    private void rebuildRows(DayRecord record) {
        double scrollValue = scroll.getVvalue();
        list.getChildren().clear();
        rowsById.clear();

        List<TaskDef> active = ctx.data().activeTasks();
        countLabel.setText(active.isEmpty() ? "" : active.size() + " 项");

        if (active.isEmpty()) {
            list.getChildren().add(buildEmptyState());
            scroll.setVvalue(0);
            return;
        }

        for (TaskDef task : active) {
            TaskSnapshot snapshot = record.find(task.id()).orElse(TaskSnapshot.of(task));
            int streak = ctx.stats().taskStreak(ctx.data(), task.id());
            TaskRow row = new TaskRow(ctx, task, snapshot, streak,
                    () -> toggle(task),
                    () -> ctx.editTask(task),
                    () -> ctx.archiveTask(task),
                    () -> ctx.deleteTask(task));
            attachDragAndDrop(row);
            rowsById.put(task.id(), row);
            list.getChildren().add(row);
        }

        Label hint = UiUtils.label("拖动左侧手柄调整顺序 · 点击任意任务行即可打勾", "list-hint");
        list.getChildren().add(hint);
        scroll.setVvalue(scrollValue);
        javafx.application.Platform.runLater(() -> scroll.setVvalue(scrollValue));
    }

    private void toggle(TaskDef task) {
        boolean nowDone = ctx.dayService().toggleToday(ctx.data(), task.id());
        if (!ctx.save()) {
            return;
        }
        LocalDate today = ctx.time().today();
        DayRecord record = ctx.data().day(today).orElse(DayRecord.empty(today));
        TaskRow row = rowsById.get(task.id());
        if (row != null) {
            TaskSnapshot snapshot = record.find(task.id()).orElse(TaskSnapshot.of(task));
            row.applyState(snapshot, ctx.stats().taskStreak(ctx.data(), task.id()));
            row.playToggleAnimation(nowDone);
        }
        updateHeader(record);
        boolean allDone = record.allDone();
        if (nowDone) {
            // 若这是最后一项，改由 celebration 播放更完整的庆祝音效，避免两段声音重叠
            if (!allDone) {
                ctx.sound().playCompletion();
            }
            if (ctx.data().getSettings().isCelebrationEnabled() && row != null) {
                javafx.geometry.Point2D point = row.checkCenterIn(confetti);
                confetti.burst(point.getX(), point.getY(), 24);
            }
        }
        updateCelebration(allDone, nowDone);
    }

    private void updateHeader(DayRecord record) {
        int done = record.completedCount();
        int total = record.totalCount();
        ring.setProgress(done, total);
        if (total == 0) {
            summaryLabel.setText("还没有安排。写下第一件想完成的小事吧。");
        } else if (done == total) {
            summaryLabel.setText("已完成 " + done + " 项，今天的清单全部划掉了。");
        } else {
            summaryLabel.setText("已完成 " + done + " 项，还剩 " + (total - done) + " 项。");
        }
    }

    private void updateCelebration(boolean allDone, boolean justCompleted) {
        boolean show = allDone;
        if (show) {
            celebrationBanner.setVisible(true);
            celebrationBanner.setManaged(true);
            if (!lastAllDone) {
                lastAllDone = true;
                celebrationSub.setText(nextPhrase());
                if (initialized) {
                    ctx.sound().playCelebration();
                    if (ctx.data().getSettings().isCelebrationEnabled()) {
                        ScaleTransition scale = new ScaleTransition(Duration.millis(420), celebrationBanner);
                        scale.setFromX(0.94);
                        scale.setFromY(0.94);
                        scale.setToX(1);
                        scale.setToY(1);
                        scale.play();
                        PauseTransition delay = new PauseTransition(Duration.millis(justCompleted ? 240 : 0));
                        delay.setOnFinished(event -> confetti.celebrate());
                        delay.play();
                    }
                }
            }
        } else {
            celebrationBanner.setVisible(false);
            celebrationBanner.setManaged(false);
            lastAllDone = false;
        }
    }

    /** 随机挑一句鼓励语，避免与上一句重复。 */
    private String nextPhrase() {
        if (CELEBRATION_PHRASES.length == 1) {
            return CELEBRATION_PHRASES[0];
        }
        String phrase;
        do {
            phrase = CELEBRATION_PHRASES[random.nextInt(CELEBRATION_PHRASES.length)];
        } while (phrase.equals(lastPhrase));
        lastPhrase = phrase;
        return phrase;
    }

    private VBox buildEmptyState() {
        drawEmptyArt();
        Label title = UiUtils.label("今天还没有安排", "empty-title");
        Label desc = UiUtils.label("写下第一件想完成的小事，晚上回看时会很有成就感。", "empty-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(360);
        desc.setTextAlignment(TextAlignment.CENTER);

        Button create = new Button("创建第一个任务");
        create.getStyleClass().add("primary-button");
        create.setOnAction(event -> ctx.createTask());

        Button sample = new Button("载入示例数据");
        sample.getStyleClass().add("ghost-button");
        sample.setOnAction(event -> ctx.loadSampleData());

        HBox actions = new HBox(12, create, sample);
        actions.setAlignment(Pos.CENTER);

        VBox box = new VBox(12, emptyArt, title, desc, actions);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(34, 24, 40, 24));
        box.getStyleClass().add("empty-card");
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private void drawEmptyArt() {
        Palette p = ctx.theme().palette();
        GraphicsContext g = emptyArt.getGraphicsContext2D();
        double w = emptyArt.getWidth();
        double h = emptyArt.getHeight();
        g.clearRect(0, 0, w, h);
        g.setFill(p.accentSoft());
        g.fillOval(14, 4, 112, 112);
        g.setFill(p.surface());
        g.fillRoundRect(44, 22, 84, 84, 14, 14);
        g.setStroke(p.border());
        g.setLineWidth(1.4);
        g.strokeRoundRect(44, 22, 84, 84, 14, 14);

        g.setStroke(p.subtext());
        g.setLineWidth(4);
        g.setLineCap(StrokeLineCap.ROUND);
        g.strokeLine(58, 44, 108, 44);
        g.strokeLine(58, 58, 96, 58);
        g.strokeLine(58, 72, 86, 72);

        g.setStroke(p.amber());
        g.setLineWidth(6);
        g.strokeArc(64, 70, 52, 52, 0, 360, ArcType.OPEN);

        g.setFill(p.amber());
        g.setStroke(p.amber());
        g.setLineWidth(5);
        g.setLineCap(StrokeLineCap.ROUND);
        g.strokeLine(84, 96, 92, 104);
        g.strokeLine(92, 104, 106, 88);

        g.setFill(p.accent());
        g.fillOval(132, 20, 10, 10);
        g.setFill(p.amber());
        g.fillOval(24, 92, 8, 8);
    }

    private void attachDragAndDrop(TaskRow row) {
        row.dragHandle().setOnDragDetected(event -> {
            Dragboard board = row.dragHandle().startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.putString(row.task().id());
            board.setContent(content);
            row.getStyleClass().add("dragging");
            event.consume();
        });
        row.dragHandle().setOnDragDone(event -> row.getStyleClass().remove("dragging"));

        row.setOnDragOver(event -> {
            if (event.getGestureSource() != row && event.getDragboard().hasString()) {
                event.acceptTransferModes(TransferMode.MOVE);
                if (!row.getStyleClass().contains("drag-over")) {
                    row.getStyleClass().add("drag-over");
                }
            }
            event.consume();
        });
        row.setOnDragExited(event -> row.getStyleClass().remove("drag-over"));
        row.setOnDragDropped(event -> {
            row.getStyleClass().remove("drag-over");
            String draggedId = event.getDragboard().getString();
            if (draggedId == null) {
                event.setDropCompleted(false);
                return;
            }
            List<TaskDef> ordered = new ArrayList<>(ctx.data().activeTasks());
            TaskDef dragged = ordered.stream().filter(t -> t.id().equals(draggedId)).findFirst().orElse(null);
            if (dragged == null || draggedId.equals(row.task().id())) {
                event.setDropCompleted(false);
                return;
            }
            ordered.remove(dragged);
            int targetIndex = 0;
            for (int i = 0; i < ordered.size(); i++) {
                if (ordered.get(i).id().equals(row.task().id())) {
                    targetIndex = i;
                    break;
                }
            }
            ordered.add(targetIndex, dragged);
            ctx.setTaskOrder(ordered);
            event.setDropCompleted(true);
            event.consume();
        });
    }
}
