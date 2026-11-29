package com.danghang.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 统一的时间来源。所有"今天""现在"都必须经由此接口，便于测试注入模拟日期。
 * 实现需保证每次调用都重新读取系统时区，以正确处理用户中途修改时区。
 */
public interface TimeSource {

    ZoneId zone();

    LocalDate today();

    LocalDateTime now();
}
