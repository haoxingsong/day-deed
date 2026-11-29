package com.danghang.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 一天的记录：任务快照列表 + 完成状态。历史日期一经写入即不再修改。
 *
 * @param date  日期
 * @param items 当天的任务快照
 */
public record DayRecord(LocalDate date, List<TaskSnapshot> items) {

    public DayRecord {
        Objects.requireNonNull(date, "date");
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static DayRecord empty(LocalDate date) {
        return new DayRecord(date, List.of());
    }

    public int totalCount() {
        return items.size();
    }

    public int completedCount() {
        int n = 0;
        for (TaskSnapshot s : items) {
            if (s.completed()) {
                n++;
            }
        }
        return n;
    }

    /** 当天存在应做任务且全部完成。空记录不算完成。 */
    public boolean allDone() {
        return !items.isEmpty() && completedCount() == items.size();
    }

    public double completionRatio() {
        return items.isEmpty() ? 0d : (double) completedCount() / items.size();
    }

    public Optional<TaskSnapshot> find(String taskId) {
        return items.stream().filter(s -> s.taskId().equals(taskId)).findFirst();
    }

    public boolean isCompleted(String taskId) {
        return find(taskId).map(TaskSnapshot::completed).orElse(false);
    }

    public DayRecord withCompletion(String taskId, boolean completed, LocalDateTime at) {
        List<TaskSnapshot> updated = items.stream()
                .map(s -> s.taskId().equals(taskId) ? s.withCompleted(completed, at) : s)
                .toList();
        return new DayRecord(date, updated);
    }

    public DayRecord withItems(List<TaskSnapshot> newItems) {
        return new DayRecord(date, newItems);
    }
}
