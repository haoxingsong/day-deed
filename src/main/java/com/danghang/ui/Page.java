package com.danghang.ui;

/**
 * 左侧导航的四个页面。
 */
public enum Page {
    TODAY("今日"),
    HISTORY("历史"),
    STATS("统计"),
    SETTINGS("设置");

    private final String label;

    Page(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
