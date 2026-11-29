package com.danghang.ui.view;

import com.danghang.service.DayStat;
import com.danghang.service.Overview;
import com.danghang.service.TaskStat;
import com.danghang.ui.AppContext;
import com.danghang.ui.AppPage;
import com.danghang.ui.Palette;
import com.danghang.ui.UiUtils;
import com.danghang.ui.component.HeatmapCanvas;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.util.List;

/**
 * 统计页：区间切换、总览卡片、逐任务完成率、每日趋势折线与 Canvas 年度热力图。
 */
public final class StatsView implements AppPage {

    private enum Period {
        LAST_7("近 7 天"),
        LAST_30("近 30 天"),
        THIS_MONTH("本月"),
        THIS_YEAR("今年"),
        CUSTOM("自定义");

        private final String label;

        Period(String label) {
            this.label = label;
        }
    }

    private final AppContext ctx;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(16);
    private final ScrollPane scroll = new ScrollPane();
    private final GridPane overviewGrid = new GridPane();
    private final VBox taskBars = new VBox(12);
    private final VBox trendHolder = new VBox();
    private final HeatmapCanvas heatmap;
    private final Label heatYearLabel = new Label();
    private final HBox legend = new HBox(6);
    private final Label rangeLabel = new Label();
    private final DatePicker fromPicker = new DatePicker();
    private final DatePicker toPicker = new DatePicker();
    private final HBox customBox = new HBox(8);
    private final Label rateValue = new Label();
    private final Label doneValue = new Label();
    private final Label currentValue = new Label();
    private final Label longestValue = new Label();
    private final ToggleGroup periodGroup = new ToggleGroup();

    private Period period = Period.LAST_7;
    private LocalDate rangeFrom;
    private LocalDate rangeTo;

    public StatsView(AppContext ctx) {
        this.ctx = ctx;
        this.heatmap = new HeatmapCanvas(ctx);
        root.getStyleClass().add("page");
        root.setPadding(new Insets(26, 32, 20, 32));

        VBox header = new VBox(12, buildTitle(), buildPeriodBar());
        header.setPadding(new Insets(0, 0, 16, 0));
        root.setTop(header);

        buildOverviewGrid();
        buildSections();
        scroll.setContent(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("dh-scroll");
        UiUtils.installFasterScrolling(scroll, 2.8);
        root.setCenter(scroll);

        ctx.theme().addThemeListener(this::refresh);
        refresh();
    }

    @Override
    public Node node() {
        return root;
    }

    private Node buildTitle() {
        VBox box = new VBox(4,
                UiUtils.label("看见积累", "page-overline"),
                UiUtils.label("统计", "page-title"),
                UiUtils.label("完成率按「应完成天数」计算；创建之前与归档之后的日子不计入分母。", "page-subtitle"));
        return box;
    }

    private Node buildPeriodBar() {
        HBox chips = new HBox(8);
        for (Period p : Period.values()) {
            ToggleButton chip = new ToggleButton(p.label);
            chip.setToggleGroup(periodGroup);
            chip.getStyleClass().add("chip");
            chip.setUserData(p);
            if (p == Period.LAST_7) {
                chip.setSelected(true);
            }
            chips.getChildren().add(chip);
        }
        periodGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (selected == null) {
                if (old != null) {
                    old.setSelected(true);
                }
                return;
            }
            period = (Period) selected.getUserData();
            customBox.setVisible(period == Period.CUSTOM);
            customBox.setManaged(period == Period.CUSTOM);
            refresh();
        });

        LocalDate today = ctx.time().today();
        fromPicker.setValue(today.minusDays(29));
        toPicker.setValue(today);
        fromPicker.getStyleClass().add("dh-date-picker");
        toPicker.getStyleClass().add("dh-date-picker");
        Label dash = UiUtils.label("至", "hint-text");
        customBox.getChildren().addAll(fromPicker, dash, toPicker);
        customBox.setAlignment(Pos.CENTER_LEFT);
        customBox.setVisible(false);
        customBox.setManaged(false);
        fromPicker.valueProperty().addListener((obs, old, value) -> {
            if (period == Period.CUSTOM) {
                refresh();
            }
        });
        toPicker.valueProperty().addListener((obs, old, value) -> {
            if (period == Period.CUSTOM) {
                refresh();
            }
        });

        rangeLabel.getStyleClass().add("range-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(12, chips, customBox, spacer, rangeLabel);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private void buildOverviewGrid() {
        overviewGrid.setHgap(12);
        overviewGrid.setVgap(12);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            overviewGrid.getColumnConstraints().add(cc);
        }
        overviewGrid.add(statCard("整体完成率", rateValue, "accent"), 0, 0);
        overviewGrid.add(statCard("完成总次数", doneValue, "amber"), 1, 0);
        overviewGrid.add(statCard("当前连续", currentValue, "accent"), 2, 0);
        overviewGrid.add(statCard("最长连续", longestValue, "amber"), 3, 0);
    }

    private Node statCard(String caption, Label value, String tone) {
        value.getStyleClass().addAll("stat-value", "tone-" + tone);
        Label captionLabel = UiUtils.label(caption, "stat-caption");
        VBox card = new VBox(4, value, captionLabel);
        card.getStyleClass().add("stat-card");
        card.setPadding(new Insets(14, 16, 14, 16));
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private void buildSections() {
        VBox taskCard = new VBox(12,
                UiUtils.label("各任务完成率", "card-title"),
                taskBars);
        taskCard.getStyleClass().add("card");
        taskCard.setPadding(new Insets(16, 18, 18, 18));

        trendHolder.getStyleClass().add("chart-holder");

        VBox trendCard = new VBox(10,
                UiUtils.label("每日趋势", "card-title"),
                UiUtils.label("悬停折线上的点可查看当天明细。", "card-subtitle"),
                trendHolder);
        trendCard.getStyleClass().add("card");
        trendCard.setPadding(new Insets(16, 18, 18, 18));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        heatYearLabel.getStyleClass().add("card-subtitle");
        HBox heatHead = new HBox(10, UiUtils.label("年度热力图", "card-title"), spacer, heatYearLabel);
        heatHead.setAlignment(Pos.BASELINE_LEFT);

        HBox legendRow = buildLegend();
        VBox heatCard = new VBox(10, heatHead, heatmap, legendRow);
        heatCard.getStyleClass().add("card");
        heatCard.setPadding(new Insets(16, 18, 14, 18));

        content.getChildren().addAll(overviewGrid, taskCard, trendCard, heatCard);
    }

    private HBox buildLegend() {
        legend.setAlignment(Pos.CENTER_RIGHT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(6, spacer, UiUtils.label("少", "legend-label"));
        row.setAlignment(Pos.CENTER_RIGHT);
        row.getChildren().addAll(legend, UiUtils.label("多", "legend-label"));
        legend.getChildren().clear();
        Palette p = ctx.theme().palette();
        for (var color : new javafx.scene.paint.Color[]{
                p.heat0(), p.heat1(), p.heat2(), p.heat3(), p.heat4()}) {
            Region box = new Region();
            box.getStyleClass().add("legend-box");
            box.setStyle("-fx-background-color: " + UiUtils.hex(color) + ";");
            legend.getChildren().add(box);
        }
        return row;
    }

    @Override
    public void refresh() {
        LocalDate[] range = resolveRange();
        rangeFrom = range[0];
        rangeTo = range[1];
        rangeLabel.setText(UiUtils.monthDay(rangeFrom) + " — " + UiUtils.monthDay(rangeTo));

        Overview overview = ctx.stats().overview(ctx.data(), rangeFrom, rangeTo);
        rateValue.setText(UiUtils.percent(overview.rate()));
        doneValue.setText(String.valueOf(overview.totalDone()));
        currentValue.setText(overview.currentStreak() + " 天");
        longestValue.setText(overview.longestStreak() + " 天");

        rebuildTaskBars(rangeFrom, rangeTo);
        rebuildTrend(rangeFrom, rangeTo);
        int year = rangeTo.getYear();
        heatYearLabel.setText(year + " 年 · 点击格子查看当天");
        heatmap.setYear(year);
        rebuildLegendColors();
    }

    private void rebuildLegendColors() {
        Palette p = ctx.theme().palette();
        var colors = new javafx.scene.paint.Color[]{
                p.heat0(), p.heat1(), p.heat2(), p.heat3(), p.heat4()};
        for (int i = 0; i < legend.getChildren().size() && i < colors.length; i++) {
            legend.getChildren().get(i).setStyle("-fx-background-color: " + UiUtils.hex(colors[i]) + ";");
        }
    }

    private LocalDate[] resolveRange() {
        LocalDate today = ctx.time().today();
        return switch (period) {
            case LAST_7 -> new LocalDate[]{today.minusDays(6), today};
            case LAST_30 -> new LocalDate[]{today.minusDays(29), today};
            case THIS_MONTH -> new LocalDate[]{today.withDayOfMonth(1), today};
            case THIS_YEAR -> new LocalDate[]{today.withDayOfYear(1), today};
            case CUSTOM -> {
                LocalDate from = fromPicker.getValue() == null ? today.minusDays(29) : fromPicker.getValue();
                LocalDate to = toPicker.getValue() == null ? today : toPicker.getValue();
                if (from.isAfter(to)) {
                    LocalDate tmp = from;
                    from = to;
                    to = tmp;
                }
                if (to.isAfter(today)) {
                    to = today;
                }
                yield new LocalDate[]{from, to};
            }
        };
    }

    private void rebuildTaskBars(LocalDate from, LocalDate to) {
        taskBars.getChildren().clear();
        List<TaskStat> stats = ctx.stats().taskStats(ctx.data(), from, to);
        if (stats.isEmpty()) {
            taskBars.getChildren().add(UiUtils.label("所选区间内没有应完成的任务。", "empty-hint"));
            return;
        }
        Palette palette = ctx.theme().palette();
        for (TaskStat stat : stats) {
            Label name = UiUtils.label(stat.name(), "task-bar-name");
            name.setMinWidth(150);
            name.setPrefWidth(150);
            name.setMaxWidth(150);

            ProgressBar bar = new ProgressBar(0);
            bar.getStyleClass().add("task-bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.setStyle("-fx-accent: " + UiUtils.hex(UiUtils.color(stat.color(), palette.accent())) + ";");
            HBox.setHgrow(bar, Priority.ALWAYS);

            Label value = UiUtils.label(UiUtils.percent(stat.rate()) + " · "
                    + UiUtils.ratioText(stat.doneDays(), stat.dueDays()), "task-bar-value");
            value.setMinWidth(118);
            value.setAlignment(Pos.CENTER_RIGHT);

            HBox row = new HBox(12, name, bar, value);
            row.setAlignment(Pos.CENTER_LEFT);
            taskBars.getChildren().add(row);

            double target = Double.isNaN(stat.rate()) ? 0 : stat.rate();
            Timeline grow = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(bar.progressProperty(), 0)),
                    new KeyFrame(Duration.millis(520), new KeyValue(bar.progressProperty(), target,
                            javafx.animation.Interpolator.EASE_OUT)));
            grow.play();
        }
    }

    private void rebuildTrend(LocalDate from, LocalDate to) {
        List<DayStat> daily = ctx.stats().dailyStats(ctx.data(), from, to);
        Palette palette = ctx.theme().palette();
        int n = daily.size();
        int maxDue = Math.max(1, daily.stream().mapToInt(DayStat::due).max().orElse(1));

        NumberAxis xAxis = new NumberAxis(0, Math.max(1, n - 1), Math.max(1, Math.ceil(n / 7.0)));
        xAxis.setAutoRanging(false);
        xAxis.setLowerBound(0);
        xAxis.setUpperBound(Math.max(1, n - 1));
        xAxis.setTickUnit(Math.max(1, Math.ceil(n / 7.0)));
        xAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                if (value == null) {
                    return "";
                }
                int index = (int) Math.round(value.doubleValue());
                if (index < 0 || index >= daily.size()) {
                    return "";
                }
                LocalDate d = daily.get(index).date();
                return d.getMonthValue() + "/" + d.getDayOfMonth();
            }

            @Override
            public Number fromString(String string) {
                return 0;
            }
        });

        NumberAxis yAxis = new NumberAxis(0, maxDue, maxDue <= 8 ? 1 : Math.ceil(maxDue / 5.0));
        yAxis.setMinorTickVisible(false);
        yAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return value == null ? "" : String.valueOf(value.intValue());
            }

            @Override
            public Number fromString(String string) {
                return 0;
            }
        });

        LineChart<Number, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setCreateSymbols(true);
        chart.setPrefHeight(270);
        chart.setMinHeight(240);
        chart.setHorizontalGridLinesVisible(true);
        chart.setVerticalGridLinesVisible(false);
        chart.getStyleClass().add("dh-chart");

        XYChart.Series<Number, Number> dueSeries = new XYChart.Series<>();
        dueSeries.setName("应完成");
        XYChart.Series<Number, Number> doneSeries = new XYChart.Series<>();
        doneSeries.setName("已完成");
        for (int i = 0; i < daily.size(); i++) {
            DayStat stat = daily.get(i);
            XYChart.Data<Number, Number> duePoint = new XYChart.Data<>(i, stat.due());
            XYChart.Data<Number, Number> donePoint = new XYChart.Data<>(i, stat.done());
            dueSeries.getData().add(duePoint);
            doneSeries.getData().add(donePoint);
            stylePoint(duePoint, palette.subtext());
            stylePoint(donePoint, palette.accent());
            String tip = UiUtils.fullDate(stat.date()) + "\n应完成 " + stat.due() + " · 已完成 " + stat.done()
                    + "（" + UiUtils.percent(stat.ratio()) + "）";
            installTooltip(duePoint, tip);
            installTooltip(donePoint, tip);
        }
        chart.getData().addAll(List.of(dueSeries, doneSeries));

        styleSeries(dueSeries, "-fx-stroke: " + UiUtils.hex(palette.subtext()) + "; -fx-stroke-dash-array: 5 5;"
                + " -fx-stroke-width: 1.6;");
        styleSeries(doneSeries, "-fx-stroke: " + UiUtils.hex(palette.accent()) + "; -fx-stroke-width: 2.2;");

        HBox legendRow = new HBox(18,
                legendItem(palette.subtext(), "应完成"),
                legendItem(palette.accent(), "已完成"));
        legendRow.setAlignment(Pos.CENTER_RIGHT);
        trendHolder.getChildren().setAll(chart, legendRow);
    }

    private void stylePoint(XYChart.Data<Number, Number> data, javafx.scene.paint.Color color) {
        String style = "-fx-background-color: " + UiUtils.hex(color) + ";"
                + " -fx-background-radius: 999; -fx-padding: 3;";
        if (data.getNode() != null) {
            data.getNode().setStyle(style);
        }
        data.nodeProperty().addListener((obs, old, node) -> {
            if (node != null) {
                node.setStyle(style);
            }
        });
    }

    private HBox legendItem(javafx.scene.paint.Color color, String text) {
        Region dot = new Region();
        dot.setMinSize(8, 8);
        dot.setPrefSize(8, 8);
        dot.setMaxSize(8, 8);
        dot.setStyle("-fx-background-color: " + UiUtils.hex(color) + "; -fx-background-radius: 999;");
        return new HBox(6, dot, UiUtils.label(text, "legend-text"));
    }

    /** 系列节点要等图表布局后才存在，这里在可用时着色。 */
    private void styleSeries(XYChart.Series<Number, Number> series, String style) {
        if (series.getNode() != null) {
            series.getNode().setStyle(style);
        }
        series.nodeProperty().addListener((obs, old, node) -> {
            if (node != null) {
                node.setStyle(style);
            }
        });
    }

    private void installTooltip(XYChart.Data<Number, Number> data, String text) {
        Tooltip tooltip = new Tooltip(text);
        if (data.getNode() != null) {
            Tooltip.install(data.getNode(), tooltip);
        } else {
            data.nodeProperty().addListener((obs, old, node) -> {
                if (node != null) {
                    Tooltip.install(node, tooltip);
                }
            });
        }
    }
}
