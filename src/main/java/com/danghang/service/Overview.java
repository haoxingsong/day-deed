package com.danghang.service;

/**
 * 统计页总览卡片的数据。
 *
 * @param totalDue      区间内应完成总次
 * @param totalDone     区间内实际完成总次
 * @param currentStreak 当前连续打卡天数
 * @param longestStreak 历史最长连续打卡天数
 */
public record Overview(int totalDue, int totalDone, int currentStreak, int longestStreak) {

    /** 整体完成率；无应完成项时为 NaN，界面显示「—」。 */
    public double rate() {
        return totalDue == 0 ? Double.NaN : (double) totalDone / totalDue;
    }
}
