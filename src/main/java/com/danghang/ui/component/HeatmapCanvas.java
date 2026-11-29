package com.danghang.ui.component;

import com.danghang.service.DayStat;
import com.danghang.ui.AppContext;
import com.danghang.ui.Palette;
import com.danghang.ui.UiUtils;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

/**
 * GitHub 风格的年度热力图，完全用 Canvas 自绘：
 * 7 行（周一至周日）× 52 周左右，颜色深浅表示当天完成比例；悬停显示明细，点击跳转历史。
 */
public final class HeatmapCanvas extends Region {

    private static final double GAP = 3;
    private static final double LEFT_PAD = 34;
    private static final double TOP_PAD = 24;

    private final AppContext ctx;
    private final Canvas canvas = new Canvas();
    private final Label tip = new Label();
    private final Map<LocalDate, DayStat> statMap = new HashMap<>();

    private int year;
    private LocalDate gridStart;
    private LocalDate gridEnd;
    private double cell = 12;
    private LocalDate hovered;

    public HeatmapCanvas(AppContext ctx) {
        this.ctx = ctx;
        getChildren().addAll(canvas, tip);
        tip.getStyleClass().add("heat-tooltip");
        tip.setVisible(false);
        tip.setManaged(false);
        tip.setMouseTransparent(true);
        setMinHeight(148);
        setPrefHeight(160);

        widthProperty().addListener((obs, old, value) -> redraw());
        heightProperty().addListener((obs, old, value) -> redraw());
        setOnMouseMoved(this::handleMove);
        setOnMouseExited(event -> {
            hovered = null;
            tip.setVisible(false);
            redraw();
        });
        setOnMouseClicked(event -> {
            if (hovered != null && !hovered.isAfter(ctx.time().today())) {
                ctx.openHistory(hovered);
            }
        });
        ctx.theme().addThemeListener(this::redraw);
    }

    /** 切换展示年份，默认展示当前年份；同一年再次调用会刷新数据。 */
    public void setYear(int year) {
        if (this.year != year) {
            this.year = year;
            LocalDate first = LocalDate.of(year, 1, 1);
            int offset = (first.getDayOfWeek().getValue() + 6) % 7;
            gridStart = first.minusDays(offset);
            LocalDate last = LocalDate.of(year, 12, 31);
            gridEnd = last.plusDays((7 - last.getDayOfWeek().getValue()) % 7);
        } else if (gridStart == null) {
            return;
        }
        statMap.clear();
        LocalDate first = LocalDate.of(year, 1, 1);
        LocalDate last = LocalDate.of(year, 12, 31);
        LocalDate today = ctx.time().today();
        if (!today.isBefore(first)) {
            LocalDate end = today.isAfter(last) ? last : today;
            for (DayStat stat : ctx.stats().dailyStats(ctx.data(), first, end)) {
                statMap.put(stat.date(), stat);
            }
        }
        redraw();
    }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        redraw();
    }

    private void handleMove(javafx.scene.input.MouseEvent event) {
        if (year == 0 || gridStart == null) {
            return;
        }
        int weeks = (int) ((gridEnd.toEpochDay() - gridStart.toEpochDay()) / 7) + 1;
        double step = cell + GAP;
        double x = event.getX() - LEFT_PAD;
        double y = event.getY() - TOP_PAD;
        if (x < 0 || y < 0) {
            hideTip();
            return;
        }
        int col = (int) (x / step);
        int row = (int) (y / step);
        if (col < 0 || col >= weeks || row < 0 || row > 6) {
            hideTip();
            return;
        }
        double localX = x - col * step;
        double localY = y - row * step;
        if (localX > cell || localY > cell) {
            hideTip();
            return;
        }
        LocalDate date = gridStart.plusDays((long) col * 7 + row);
        if (date.getYear() != year) {
            hideTip();
            return;
        }
        hovered = date;
        DayStat stat = statMap.get(date);
        String text;
        if (date.isAfter(ctx.time().today())) {
            text = UiUtils.monthDay(date) + " · 未来日期";
        } else if (stat == null || stat.due() == 0) {
            text = UiUtils.monthDay(date) + " · 无任务";
        } else {
            text = UiUtils.monthDay(date) + " · " + stat.done() + "/" + stat.due()
                    + " 完成（" + UiUtils.percent(stat.ratio()) + "）";
        }
        if (date.equals(ctx.time().today())) {
            text += " · 今天";
        }
        tip.setText(text);
        tip.setVisible(true);
        tip.applyCss();
        tip.autosize();
        double tipX = Math.min(event.getX() + 12, Math.max(4, getWidth() - tip.getWidth() - 4));
        double tipY = Math.max(4, event.getY() - tip.getHeight() - 10);
        tip.setLayoutX(tipX);
        tip.setLayoutY(tipY);
        setCursor(date.isAfter(ctx.time().today()) ? javafx.scene.Cursor.DEFAULT : javafx.scene.Cursor.HAND);
        redraw();
    }

    private void hideTip() {
        if (hovered != null) {
            hovered = null;
            redraw();
        }
        tip.setVisible(false);
        setCursor(javafx.scene.Cursor.DEFAULT);
    }

    private void redraw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        canvas.setWidth(w);
        canvas.setHeight(h);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        if (year == 0 || gridStart == null) {
            return;
        }
        Palette p = ctx.theme().palette();
        int weeks = (int) ((gridEnd.toEpochDay() - gridStart.toEpochDay()) / 7) + 1;
        double availableW = w - LEFT_PAD - 6;
        double availableH = h - TOP_PAD - 6;
        double cellByWidth = (availableW - (weeks - 1) * GAP) / weeks;
        double cellByHeight = (availableH - 6 * GAP) / 7;
        cell = Math.max(7, Math.min(cellByWidth, cellByHeight));
        cell = Math.min(cell, 15);
        double step = cell + GAP;
        double gridWidth = weeks * step - GAP;
        double gridHeight = 7 * step - GAP;
        double offsetX = LEFT_PAD;
        double offsetY = TOP_PAD;

        g.setFont(Font.font("Microsoft YaHei UI", 10));
        g.setTextAlign(TextAlignment.LEFT);
        g.setTextBaseline(VPos.CENTER);
        g.setFill(p.subtext());
        String[] weekLabels = {"一", "", "三", "", "五", "", "日"};
        for (int row = 0; row < 7; row++) {
            if (!weekLabels[row].isEmpty()) {
                g.fillText(weekLabels[row], 10, offsetY + row * step + cell / 2);
            }
        }

        // 月份标签
        LocalDate today = ctx.time().today();
        double lastLabelX = -100;
        g.setTextAlign(TextAlignment.LEFT);
        for (LocalDate d = gridStart; !d.isAfter(gridEnd); d = d.plusDays(1)) {
            if (d.getDayOfMonth() == 1 && d.getYear() == year) {
                int colIndex = (int) ((d.toEpochDay() - gridStart.toEpochDay()) / 7);
                double labelX = offsetX + colIndex * step;
                if (labelX - lastLabelX >= 26) {
                    g.fillText(d.getMonthValue() + " 月", labelX, 12);
                    lastLabelX = labelX;
                }
            }
        }

        for (int col = 0; col < weeks; col++) {
            for (int row = 0; row < 7; row++) {
                LocalDate date = gridStart.plusDays((long) col * 7 + row);
                if (date.getYear() != year) {
                    continue;
                }
                double x = offsetX + col * step;
                double y = offsetY + row * step;
                DayStat stat = statMap.get(date);
                Color fill;
                if (date.isAfter(today)) {
                    fill = p.heat0().deriveColor(0, 1, 1, 0.35);
                } else if (stat == null || stat.due() == 0) {
                    fill = p.heat0();
                } else {
                    fill = p.heatColor(stat.ratio());
                }
                g.setFill(fill);
                g.fillRoundRect(x, y, cell, cell, 3, 3);
                if (date.equals(hovered)) {
                    g.setStroke(p.text());
                    g.setLineWidth(1.4);
                    g.strokeRoundRect(x, y, cell, cell, 3, 3);
                }
            }
        }

        // 图例在外部展示，这里只画网格范围辅助线
        g.setStroke(p.border());
        g.setLineWidth(0.5);
        g.strokeLine(offsetX, offsetY + gridHeight + 4, offsetX + gridWidth, offsetY + gridHeight + 4);
    }

    /** 当前年份，供外部标签同步。 */
    public int year() {
        return year;
    }

    /** 计算两个日期之间的周数，测试与布局辅助用。 */
    public int weeksBetween(LocalDate from, LocalDate to) {
        return (int) (ChronoUnit.DAYS.between(from, to) / 7) + 1;
    }
}
