package com.danghang.ui;

import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;
import javafx.stage.Window;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * 界面通用格式与对话框工具。
 */
public final class UiUtils {

    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("M 月 d 日");
    private static final DateTimeFormatter FULL_DATE = DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private UiUtils() {
    }

    public static String weekday(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return switch (day) {
            case MONDAY -> "星期一";
            case TUESDAY -> "星期二";
            case WEDNESDAY -> "星期三";
            case THURSDAY -> "星期四";
            case FRIDAY -> "星期五";
            case SATURDAY -> "星期六";
            case SUNDAY -> "星期日";
        };
    }

    public static String monthDay(LocalDate date) {
        return date.format(MONTH_DAY);
    }

    public static String fullDate(LocalDate date) {
        return date.format(FULL_DATE) + " " + weekday(date);
    }

    public static String shortTime(java.time.LocalDateTime time) {
        return time == null ? "" : time.format(TIME);
    }

    /** 完成率文本；应完成天数为 0 时显示「—」。 */
    public static String percent(double rate) {
        if (Double.isNaN(rate)) {
            return "—";
        }
        return Math.round(rate * 100) + "%";
    }

    public static String ratioText(int done, int due) {
        return due == 0 ? "—" : done + " / " + due + " 天";
    }

    public static Color color(String hex, Color fallback) {
        try {
            return Color.web(hex);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static String hex(Color color) {
        return String.format("#%02X%02X%02X",
                (int) Math.round(color.getRed() * 255),
                (int) Math.round(color.getGreen() * 255),
                (int) Math.round(color.getBlue() * 255));
    }

    public static Label label(String text, String... styleClasses) {
        Label label = new Label(text);
        label.getStyleClass().addAll(styleClasses);
        return label;
    }

    public static void applyTheme(Dialog<?> dialog, ThemeManager theme) {
        dialog.getDialogPane().getStylesheets().setAll(theme.currentStylesheet());
        dialog.getDialogPane().getStyleClass().add("dh-dialog");
    }

    public static void applyTheme(Alert alert, ThemeManager theme) {
        alert.getDialogPane().getStylesheets().setAll(theme.currentStylesheet());
        alert.getDialogPane().getStyleClass().add("dh-dialog");
    }

    public static void info(Window owner, ThemeManager theme, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(owner);
        alert.setTitle("当行");
        alert.setHeaderText(header);
        alert.setContentText(content);
        applyTheme(alert, theme);
        alert.showAndWait();
    }

    public static void error(Window owner, ThemeManager theme, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(owner);
        alert.setTitle("当行 · 出错了");
        alert.setHeaderText(header);
        alert.setContentText(content);
        applyTheme(alert, theme);
        alert.showAndWait();
    }

    public static boolean confirm(Window owner, ThemeManager theme, String header, String content, String okText) {
        ButtonType ok = new ButtonType(okText, javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("取消", javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, content, cancel, ok);
        alert.initOwner(owner);
        alert.setTitle("当行");
        alert.setHeaderText(header);
        applyTheme(alert, theme);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ok;
    }

    /**
     * 加快滚轮滚动：把滚轮增量按内容可滚动高度换算成更大的步长，减少反复滚动。
     * 若鼠标位于内部另一个可滚动区域上，则交给内部区域处理。
     */
    public static void installFasterScrolling(javafx.scene.control.ScrollPane pane, double factor) {
        pane.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, event -> {
            if (event.getDeltaY() == 0 || pane.getContent() == null
                    || isInNestedScrollPane(event.getTarget(), pane)) {
                return;
            }
            double scrollable = pane.getContent().getBoundsInLocal().getHeight()
                    - pane.getViewportBounds().getHeight();
            if (scrollable <= 0) {
                return;
            }
            double fraction = -event.getDeltaY() / scrollable * factor;
            fraction = Math.max(-0.5, Math.min(0.5, fraction));
            double next = pane.getVvalue() + fraction;
            pane.setVvalue(Math.max(pane.getVmin(), Math.min(pane.getVmax(), next)));
            event.consume();
        });
    }

    private static boolean isInNestedScrollPane(Object target, javafx.scene.control.ScrollPane self) {
        if (!(target instanceof javafx.scene.Node node)) {
            return false;
        }
        javafx.scene.Node cursor = node;
        while (cursor != null) {
            if (cursor instanceof javafx.scene.control.ScrollPane nested && nested != self) {
                javafx.scene.Node nestedContent = nested.getContent();
                if (nestedContent != null && nestedContent.getBoundsInLocal().getHeight()
                        > nested.getViewportBounds().getHeight()) {
                    return true;
                }
            }
            cursor = cursor.getParent();
        }
        return false;
    }

    /** 将场景根节点包一层，便于统一设置字体等。 */
    public static void applyCommon(Scene scene) {
        scene.getRoot().getStyleClass().add("dh-root");
    }
}
