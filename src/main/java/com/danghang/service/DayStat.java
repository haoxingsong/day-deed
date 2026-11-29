package com.danghang.service;

import java.time.LocalDate;

/**
 * 某一天的完成概况，用于趋势图与热力图。
 *
 * @param date     日期
 * @param due      当天应完成数
 * @param done     当天完成数
 * @param recorded 是否已有落盘记录
 */
public record DayStat(LocalDate date, int due, int done, boolean recorded) {

    public boolean complete() {
        return due > 0 && done == due;
    }

    public boolean empty() {
        return due == 0;
    }

    /** 当天完成比例，无任务时为 0。 */
    public double ratio() {
        return due == 0 ? 0d : (double) done / due;
    }
}
