package com.danghang.testutil;

import com.danghang.service.TimeSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 可手动推进的测试时间源。
 */
public final class MutableTimeSource implements TimeSource {

    private LocalDateTime current;

    public MutableTimeSource(LocalDate date) {
        this.current = date.atTime(10, 0);
    }

    public MutableTimeSource(LocalDateTime dateTime) {
        this.current = dateTime;
    }

    public void moveTo(LocalDate date) {
        this.current = date.atTime(10, 0);
    }

    public void moveTo(LocalDateTime dateTime) {
        this.current = dateTime;
    }

    public void advanceDays(long days) {
        this.current = this.current.plusDays(days);
    }

    @Override
    public ZoneId zone() {
        return ZoneId.of("Asia/Shanghai");
    }

    @Override
    public LocalDate today() {
        return current.toLocalDate();
    }

    @Override
    public LocalDateTime now() {
        return current;
    }
}
