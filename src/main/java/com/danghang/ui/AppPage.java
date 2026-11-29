package com.danghang.ui;

import javafx.scene.Node;

/**
 * 可刷新页面。切换页签或跨天时由外壳调用。
 */
public interface AppPage {

    Node node();

    void refresh();

    /** 跨天刷新：保留滚动位置与页签，只更新数据相关内容。 */
    default void onDayChanged() {
        refresh();
    }
}
