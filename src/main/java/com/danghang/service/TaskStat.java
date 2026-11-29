package com.danghang.service;

import java.time.LocalDate;

/**
 * 单个任务在统计区间内的完成情况。
 *
 * @param taskId  任务 id
 * @param name    任务名称（取当前定义，仅用于展示）
 * @param color   任务颜色
 * @param icon    任务图标
 * @param dueDays 应完成天数
 * @param doneDays 实际完成天数
 */
public record TaskStat(String taskId, String name, String color, String icon, int dueDays, int doneDays) {

    public boolean hasDue() {
        return dueDays > 0;
    }

    /** 完成率；应完成天数为 0 时返回 NaN，由界面显示为「—」。 */
    public double rate() {
        return dueDays == 0 ? Double.NaN : (double) doneDays / dueDays;
    }
}
