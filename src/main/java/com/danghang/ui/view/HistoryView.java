package com.danghang.ui.view;

import com.danghang.model.DayRecord;
import com.danghang.model.TaskSnapshot;
import com.danghang.service.DayStat;
import com.danghang.ui.AppContext;
import com.danghang.ui.AppPage;
import com.danghang.ui.UiUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

/**
 * 历史页：月历色块 + 任意过去日期的只读快照详情。
 */
public final class HistoryView implements AppPage {

    private static final DateTimeFormatter MONTH_TITLE = DateTimeFormatter.ofPattern("yyyy 年 M 月");

    private final AppContext ctx;
    private final BorderPane root = new BorderPane();
    private final GridPane calendar = new GridPane();
    private final Label monthLabel = new Label();
    private final VBox detailContent = new VBox(14);
    private final ScrollPane detailScroll = new ScrollPane();
    private final VBox calendarCard = new VBox(12);
    private final VBox detailCard = new VBox();
    private final HBox wideBody = new HBox(18);
    private final VBox narrowBody = new VBox(16);
    private ScrollPane bodyScroll;
    private boolean narrowLayout;

    private YearMonth month;
    private LocalDate selected;

    public HistoryView(AppContext ctx) {
        this.ctx = ctx;
        this.month = YearMonth.from(ctx.time().today());
        root.getStyleClass().add("page");
        root.setPadding(new Insets(26, 32, 20, 32));

        VBox header = new VBox(4,
                UiUtils.label("回看每一天", "page-overline"),
                UiUtils.label("历史", "page-title"),
                UiUtils.label("今天以前的记录保持只读，点击任意日期查看当天的任务快照。", "page-subtitle"));
        root.setTop(header);
        BorderPane.setMargin(header, new Insets(0, 0, 16, 0));

        calendar.setHgap(6);
        calendar.setVgap(6);
        for (int i = 0; i < 7; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / 7);
            cc.setHgrow(Priority.ALWAYS);
            calendar.getColumnConstraints().add(cc);
        }

        calendarCard.getChildren().addAll(buildToolbar(), calendar);
        calendarCard.getStyleClass().add("card");
        calendarCard.setPadding(new Insets(16, 16, 16, 16));
        calendarCard.setMinWidth(500);
        HBox.setHgrow(calendarCard, Priority.ALWAYS);

        detailScroll.setContent(detailContent);
        detailScroll.setFitToWidth(true);
        detailScroll.getStyleClass().add("dh-scroll");
        detailScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        detailScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        detailCard.getChildren().setAll(detailScroll);
        detailCard.getStyleClass().add("card");
        detailCard.setPadding(new Insets(16));
        detailCard.setPrefWidth(330);
        detailCard.setMinWidth(300);
        detailCard.setMaxWidth(360);
        VBox.setVgrow(detailScroll, Priority.ALWAYS);

        wideBody.getChildren().addAll(calendarCard, detailCard);
        bodyScroll = new ScrollPane(wideBody);
        bodyScroll.setFitToWidth(true);
        bodyScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        bodyScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        bodyScroll.getStyleClass().add("dh-scroll");
        UiUtils.installFasterScrolling(bodyScroll, 2.8);
        UiUtils.installFasterScrolling(detailScroll, 2.8);
        var viewportHeight = javafx.beans.binding.Bindings.createDoubleBinding(
                () -> Math.max(0, bodyScroll.getViewportBounds().getHeight()),
                bodyScroll.viewportBoundsProperty());
        wideBody.minHeightProperty().bind(viewportHeight);
        narrowBody.minHeightProperty().bind(viewportHeight);
        bodyScroll.viewportBoundsProperty().addListener((obs, old, bounds) ->
                applyResponsiveLayout(bounds.getWidth() < 880));
        root.setCenter(bodyScroll);

        ctx.theme().addThemeListener(this::refresh);
        refresh();
    }

    @Override
    public Node node() {
        return root;
    }

    /** 窄窗口时把"只读详情"移到月历下方，避免两栏挤压。 */
    private void applyResponsiveLayout(boolean narrow) {
        if (narrow == narrowLayout) {
            return;
        }
        narrowLayout = narrow;
        if (narrow) {
            wideBody.getChildren().clear();
            detailCard.setPrefWidth(Region.USE_COMPUTED_SIZE);
            detailCard.setMinWidth(0);
            detailCard.setMaxWidth(Double.MAX_VALUE);
            detailCard.setPrefHeight(360);
            narrowBody.getChildren().setAll(calendarCard, detailCard);
            bodyScroll.setContent(narrowBody);
        } else {
            narrowBody.getChildren().clear();
            detailCard.setPrefWidth(330);
            detailCard.setMinWidth(300);
            detailCard.setMaxWidth(360);
            detailCard.setPrefHeight(Region.USE_COMPUTED_SIZE);
            wideBody.getChildren().setAll(calendarCard, detailCard);
            bodyScroll.setContent(wideBody);
        }
    }

    private Node buildToolbar() {
        Button prev = new Button("‹");
        prev.getStyleClass().add("icon-button");
        prev.setOnAction(event -> shiftMonth(-1));

        Button next = new Button("›");
        next.getStyleClass().add("icon-button");
        next.setOnAction(event -> shiftMonth(1));

        monthLabel.getStyleClass().add("month-title");
        monthLabel.setMinWidth(Region.USE_PREF_SIZE);

        Button today = new Button("回到今天");
        today.getStyleClass().add("ghost-button");
        today.setMinWidth(Region.USE_PREF_SIZE);
        today.setOnAction(event -> {
            month = YearMonth.from(ctx.time().today());
            selected = ctx.time().today();
            refresh();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(10, prev, monthLabel, next, spacer, today);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        return toolbar;
    }

    private void shiftMonth(int delta) {
        month = month.plusMonths(delta);
        if (selected != null && YearMonth.from(selected).equals(month)) {
            // 保持选中
        } else {
            selected = null;
        }
        refresh();
    }

    /** 从统计热力图跳转过来时定位到该日期。 */
    public void focusDate(LocalDate date) {
        LocalDate today = ctx.time().today();
        LocalDate target = date.isAfter(today) ? today : date;
        month = YearMonth.from(target);
        selected = target;
        refresh();
    }

    @Override
    public void refresh() {
        LocalDate today = ctx.time().today();
        if (month == null) {
            month = YearMonth.from(today);
        }
        if (selected != null && !YearMonth.from(selected).equals(month)) {
            selected = null;
        }
        monthLabel.setText(month.format(MONTH_TITLE));
        rebuildCalendar(today);
        rebuildDetail(today);
    }

    private void rebuildCalendar(LocalDate today) {
        calendar.getChildren().clear();
        for (int i = 0; i < 7; i++) {
            Label header = new Label(new String[]{"一", "二", "三", "四", "五", "六", "日"}[i]);
            header.getStyleClass().add("calendar-weekday");
            header.setMaxWidth(Double.MAX_VALUE);
            header.setAlignment(Pos.CENTER);
            calendar.add(header, i, 0);
        }
        LocalDate first = month.atDay(1);
        int offset = (first.getDayOfWeek().getValue() + 6) % 7;
        int length = month.lengthOfMonth();
        int cellIndex = 0;
        for (int row = 1; row <= 6; row++) {
            for (int col = 0; col < 7; col++) {
                int dayNumber = cellIndex - offset + 1;
                Node cell;
                if (dayNumber < 1 || dayNumber > length) {
                    Region blank = new Region();
                    blank.getStyleClass().addAll("calendar-cell", "blank");
                    cell = blank;
                } else {
                    LocalDate date = month.atDay(dayNumber);
                    cell = buildCell(date, today);
                }
                calendar.add(cell, col, row);
                cellIndex++;
            }
        }
    }

    private Node buildCell(LocalDate date, LocalDate today) {
        boolean future = date.isAfter(today);
        DayStat stat = ctx.stats().dayStat(ctx.data(), date);
        VBox cell = new VBox(3);
        cell.getStyleClass().add("calendar-cell");
        cell.setMinHeight(74);
        cell.setMaxWidth(Double.MAX_VALUE);

        if (date.equals(today)) {
            cell.getStyleClass().add("today");
        }
        if (future) {
            cell.getStyleClass().add("future");
        } else if (stat.due() == 0) {
            cell.getStyleClass().add("no-task");
        } else if (stat.complete()) {
            cell.getStyleClass().addAll("complete", "heat-high");
        } else if (stat.ratio() >= 0.5) {
            cell.getStyleClass().addAll("partial", "heat-mid");
        } else if (stat.done() > 0) {
            cell.getStyleClass().add("heat-low");
        } else {
            cell.getStyleClass().add("missed");
        }
        if (date.equals(selected)) {
            cell.getStyleClass().add("selected");
        }

        Label day = new Label(String.valueOf(date.getDayOfMonth()));
        day.getStyleClass().add("calendar-day");
        Label info = new Label();
        info.getStyleClass().add("calendar-info");
        if (!future) {
            if (stat.due() == 0) {
                info.setText("—");
            } else {
                info.setText(stat.done() + "/" + stat.due());
                if (stat.complete()) {
                    info.getStyleClass().add("done");
                }
            }
        }
        cell.getChildren().addAll(day, info);

        if (!future) {
            cell.setOnMouseClicked(event -> {
                selected = date;
                refresh();
            });
        }
        return cell;
    }

    private void rebuildDetail(LocalDate today) {
        detailContent.getChildren().clear();
        if (selected == null) {
            VBox empty = new VBox(8,
                    UiUtils.label("选一天看看", "detail-title"),
                    UiUtils.label("点击左侧任意日期，查看那天的任务快照与完成时间。", "detail-hint"));
            empty.setPadding(new Insets(16, 8, 8, 8));
            detailContent.getChildren().add(empty);
            return;
        }
        DayRecord record = ctx.data().day(selected).orElse(null);
        Label dateLabel = UiUtils.label(UiUtils.fullDate(selected), "detail-title");
        dateLabel.setWrapText(true);
        Label summary = UiUtils.label("", "detail-summary");
        VBox head = new VBox(4, dateLabel, summary);
        detailContent.getChildren().add(head);

        if (record == null || record.items().isEmpty()) {
            summary.setText("当天没有任务记录");
            detailContent.getChildren().add(UiUtils.label("这一天没有应做任务，也没有打卡记录。", "detail-hint"));
        } else {
            summary.setText("完成 " + record.completedCount() + " / " + record.totalCount()
                    + " 项 · " + UiUtils.percent(record.completionRatio()));
            VBox list = new VBox(8);
            for (TaskSnapshot snapshot : record.items()) {
                list.getChildren().add(buildSnapshotRow(snapshot));
            }
            detailContent.getChildren().add(list);
        }

        Label note = UiUtils.label("历史记录不可修改，也不支持补卡。", "detail-hint");
        note.setWrapText(true);
        Region spacer = new Region();
        spacer.setMinHeight(6);
        detailContent.getChildren().addAll(spacer, note);
        if (!selected.isAfter(today)) {
            detailScroll.setVvalue(0);
        }
    }

    private Node buildSnapshotRow(TaskSnapshot snapshot) {
        Color color = UiUtils.color(snapshot.color(), ctx.theme().palette().accent());
        Region dot = new Region();
        dot.getStyleClass().add("snapshot-dot");
        dot.setStyle("-fx-background-color: " + UiUtils.hex(color) + ";");
        dot.setMinSize(9, 9);
        dot.setPrefSize(9, 9);
        dot.setMaxSize(9, 9);

        Label name = UiUtils.label(snapshot.name(), "snapshot-name");
        name.setWrapText(true);
        HBox.setHgrow(name, Priority.ALWAYS);
        Label status = new Label(snapshot.completed() ? UiUtils.shortTime(snapshot.completedAt()) + " 完成" : "未完成");
        status.getStyleClass().addAll("snapshot-status", snapshot.completed() ? "done" : "missed");

        HBox row = new HBox(9, dot, name, status);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("snapshot-row");
        row.setPadding(new Insets(9, 10, 9, 10));
        return row;
    }
}
