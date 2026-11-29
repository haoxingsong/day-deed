package com.danghang.ui.component;

import com.danghang.ui.Palette;
import com.danghang.ui.ThemeManager;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/**
 * Canvas 绘制的进度环，显示"已完成 / 应完成"。
 */
public final class ProgressRing extends Region {

    private final Canvas canvas;
    private final ThemeManager theme;
    private final double size;
    private int done;
    private int total;

    public ProgressRing(ThemeManager theme, double size) {
        this.theme = theme;
        this.size = size;
        this.canvas = new Canvas(size, size);
        getChildren().add(canvas);
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        theme.addThemeListener(this::redraw);
        redraw();
    }

    public void setProgress(int done, int total) {
        this.done = done;
        this.total = total;
        redraw();
    }

    @Override
    protected void layoutChildren() {
        canvas.relocate(0, 0);
        redraw();
    }

    private void redraw() {
        Palette p = theme.palette();
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, size, size);
        double stroke = 7;
        double pad = stroke / 2 + 2;
        double diameter = size - pad * 2;
        double ratio = total == 0 ? 0 : Math.min(1.0, (double) done / total);

        g.setLineWidth(stroke);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setStroke(p.border());
        g.strokeOval(pad, pad, diameter, diameter);

        if (ratio > 0) {
            g.setStroke(ratio >= 1 ? p.amber() : p.accent());
            g.strokeArc(pad, pad, diameter, diameter, 90, -360 * ratio, javafx.scene.shape.ArcType.OPEN);
        }

        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(javafx.geometry.VPos.CENTER);
        g.setFill(p.text());
        g.setFont(Font.font("Microsoft YaHei UI", FontWeight.BOLD, size * 0.23));
        String text = total == 0 ? "—" : done + "/" + total;
        g.fillText(text, size / 2, size / 2 - size * 0.075);

        g.setFill(total > 0 && done == total ? p.amber() : p.subtext());
        g.setFont(Font.font("Microsoft YaHei UI", FontWeight.NORMAL, size * 0.105));
        g.fillText("完成", size / 2, size / 2 + size * 0.155);
    }

    /** 当前配色，供调用方在需要时同步背景。 */
    public Color accentColor() {
        return theme.palette().accent();
    }
}
