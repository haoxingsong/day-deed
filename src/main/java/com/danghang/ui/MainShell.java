package com.danghang.ui;

import com.danghang.AppInfo;
import com.danghang.ui.view.HistoryView;
import com.danghang.ui.view.SettingsView;
import com.danghang.ui.view.StatsView;
import com.danghang.ui.view.TodayView;
import javafx.animation.FadeTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

/**
 * 主窗口外壳：左侧固定导航 + 右侧页面容器。页面实例常驻，切换与跨天都不重建。
 */
public final class MainShell {

    private final AppContext ctx;
    private final BorderPane root = new BorderPane();
    private final StackPane contentArea = new StackPane();
    private final Map<Page, AppPage> pages = new EnumMap<>(Page.class);
    private final Map<Page, Button> navButtons = new EnumMap<>(Page.class);
    private Page current = Page.TODAY;

    public MainShell(AppContext ctx) {
        this.ctx = ctx;
        root.getStyleClass().add("app-shell");
        root.setLeft(buildSidebar());
        contentArea.getStyleClass().add("content-area");
        root.setCenter(contentArea);
        navigate(Page.TODAY);
    }

    public javafx.scene.Parent root() {
        return root;
    }

    public void navigate(Page page) {
        AppPage target = pages.computeIfAbsent(page, this::createPage);
        current = page;
        contentArea.getChildren().setAll(target.node());
        target.refresh();
        updateNav();
        FadeTransition fade = new FadeTransition(Duration.millis(150), target.node());
        fade.setFromValue(0.55);
        fade.setToValue(1);
        fade.play();
    }

    public void refreshCurrent() {
        AppPage page = pages.get(current);
        if (page != null) {
            page.refresh();
        }
    }

    /** 跨天：刷新所有已创建页面，保留当前页签与滚动位置。 */
    public void onDayChanged() {
        pages.values().forEach(AppPage::onDayChanged);
    }

    public void openHistory(LocalDate date) {
        HistoryView view = (HistoryView) pages.computeIfAbsent(Page.HISTORY, this::createPage);
        navigate(Page.HISTORY);
        view.focusDate(date);
    }

    public HistoryView historyView() {
        return (HistoryView) pages.computeIfAbsent(Page.HISTORY, this::createPage);
    }

    private AppPage createPage(Page page) {
        return switch (page) {
            case TODAY -> new TodayView(ctx);
            case HISTORY -> new HistoryView(ctx);
            case STATS -> new StatsView(ctx);
            case SETTINGS -> new SettingsView(ctx);
        };
    }

    private Node buildSidebar() {
        StackPane mark = new StackPane(new Label("当"));
        mark.getStyleClass().add("brand-mark");
        mark.setMinSize(40, 40);
        mark.setPrefSize(40, 40);
        mark.setMaxSize(40, 40);

        Label name = UiUtils.label(AppInfo.NAME, "brand-name");
        Label tagline = UiUtils.label(AppInfo.TAGLINE, "brand-tagline");
        VBox brandText = new VBox(1, name, tagline);
        HBox brand = new HBox(11, mark, brandText);
        brand.setAlignment(Pos.CENTER_LEFT);

        VBox nav = new VBox(5);
        for (Page page : Page.values()) {
            Button button = new Button(page.label());
            button.getStyleClass().add("nav-button");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setAlignment(Pos.CENTER_LEFT);
            button.setOnAction(event -> navigate(page));
            navButtons.put(page, button);
            nav.getChildren().add(button);
        }

        Label local = UiUtils.label("数据只保存在本机", "sidebar-note");
        Label version = UiUtils.label("v" + AppInfo.VERSION, "sidebar-version");
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        VBox sidebar = new VBox(24, brand, nav, spacer, local, version);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPadding(new Insets(24, 16, 18, 16));
        sidebar.setPrefWidth(212);
        sidebar.setMinWidth(212);
        sidebar.setMaxWidth(212);
        return sidebar;
    }

    private void updateNav() {
        navButtons.forEach((page, button) -> {
            boolean active = page == current;
            if (active && !button.getStyleClass().contains("active")) {
                button.getStyleClass().add("active");
            } else if (!active) {
                button.getStyleClass().remove("active");
            }
        });
    }
}
