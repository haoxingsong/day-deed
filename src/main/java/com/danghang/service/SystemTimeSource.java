package com.danghang.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 基于系统本地时区的默认时间源。
 */
public final class SystemTimeSource implements TimeSource {

    @Override
    public ZoneId zone() {
        return ZoneId.systemDefault();
    }

    @Override
    public LocalDate today() {
        return LocalDate.now(ZoneId.systemDefault());
    }

    @Override
    public LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }
}
