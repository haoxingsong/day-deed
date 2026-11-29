package com.danghang.ui;

import javafx.scene.paint.Color;

/**
 * 主题调色板。Canvas 自绘与图表使用这里的颜色，与 CSS 变量保持一致。
 */
public record Palette(
        boolean dark,
        Color bg,
        Color surface,
        Color surfaceAlt,
        Color text,
        Color subtext,
        Color border,
        Color accent,
        Color accentSoft,
        Color amber,
        Color success,
        Color danger,
        Color heat0,
        Color heat1,
        Color heat2,
        Color heat3,
        Color heat4,
        Color chartGrid) {

    /** 浅色：宣纸暖白 + 墨绿，琥珀点缀。 */
    public static final Palette LIGHT = new Palette(
            false,
            Color.web("#F5F1E8"),
            Color.web("#FFFCF5"),
            Color.web("#EFE9DD"),
            Color.web("#24302B"),
            Color.web("#6F7A73"),
            Color.web("#DCD3C3"),
            Color.web("#2F6F5E"),
            Color.web("#DFEAE3"),
            Color.web("#C2852F"),
            Color.web("#3F8A6E"),
            Color.web("#B4513F"),
            Color.web("#EAE4D6"),
            Color.web("#CFE0D4"),
            Color.web("#A5C8B6"),
            Color.web("#6FA38B"),
            Color.web("#2F6F5E"),
            Color.web("#E0D9CA"));

    /** 深色：墨蓝夜航 + 青绿，暖琥珀点缀。 */
    public static final Palette DARK = new Palette(
            true,
            Color.web("#101A1D"),
            Color.web("#162427"),
            Color.web("#1D2F32"),
            Color.web("#E9E4D8"),
            Color.web("#92A29B"),
            Color.web("#2A3B3E"),
            Color.web("#5AA88F"),
            Color.web("#213B35"),
            Color.web("#E0B15F"),
            Color.web("#63B394"),
            Color.web("#D07A66"),
            Color.web("#1B2A2D"),
            Color.web("#234237"),
            Color.web("#2F6353"),
            Color.web("#4C9179"),
            Color.web("#7FD0AE"),
            Color.web("#2A3B3E"));

    /** 按完成比例返回热力图颜色。 */
    public Color heatColor(double ratio) {
        if (ratio <= 0) {
            return heat0;
        }
        if (ratio < 0.25) {
            return heat1;
        }
        if (ratio < 0.5) {
            return heat2;
        }
        if (ratio < 1.0) {
            return heat3;
        }
        return heat4;
    }
}
