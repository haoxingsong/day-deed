package com.danghang.service;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 跨天结算与"今日记录"同步。
 *
 * <p>核心原则：某一天是否存在、是否完成，一律由日期推导，不依赖应用是否一直运行。
 * 应用启动、窗口获得焦点、定时检查时调用 {@link #settle(AppData)} 即可补齐缺失日期。</p>
 */
public final class DayService {

    private final TimeSource time;

    public DayService(TimeSource time) {
        this.time = Objects.requireNonNull(time, "time");
    }

    /**
     * 补齐从上次活跃日期（不含）到今天（含）之间所有缺失的日期记录。
     * 缺失日期按"当天应做任务全部未完成"结算入历史。
     *
     * @return 本次新建的日期
     */
    public List<LocalDate> settle(AppData data) {
        LocalDate today = time.today();
        LocalDate last = data.getLastActiveDate();
        List<LocalDate> created = new ArrayList<>();
        if (last == null) {
            // 首次启动：只从今天开始，不凭空编造过去
            data.setLastActiveDate(today);
            ensureToday(data, today);
            return created;
        }
        if (today.isBefore(last)) {
            // 系统时间被调回过去：不删除已有记录，只把活跃日期拉回今天
            data.setLastActiveDate(today);
            ensureToday(data, today);
            return created;
        }
        for (LocalDate d = last.plusDays(1); !d.isAfter(today); d = d.plusDays(1)) {
            if (!data.hasDay(d)) {
                data.putDay(buildRecord(d, data.getTasks()));
                created.add(d);
            }
        }
        data.setLastActiveDate(today);
        ensureToday(data, today);
        return created;
    }

    /**
     * 以当前任务定义重建"今天"的记录：保留已完成状态与完成时间，丢弃已归档任务，
     * 补上新任务，并按当前排序排列。只影响今天，历史记录绝不改写。
     */
    public void syncToday(AppData data) {
        LocalDate today = time.today();
        ensureToday(data, today);
    }

    private void ensureToday(AppData data, LocalDate today) {
        DayRecord existing = data.day(today).orElse(null);
        Map<String, TaskSnapshot> previous = new LinkedHashMap<>();
        if (existing != null) {
            for (TaskSnapshot snapshot : existing.items()) {
                previous.put(snapshot.taskId(), snapshot);
            }
        }
        List<TaskSnapshot> items = new ArrayList<>();
        for (TaskDef task : data.sortedTasks()) {
            if (!task.isActiveOn(today)) {
                continue;
            }
            TaskSnapshot old = previous.get(task.id());
            boolean done = old != null && old.completed();
            LocalDateTime completedAt = done ? old.completedAt() : null;
            items.add(new TaskSnapshot(task.id(), task.name(), task.color(), task.icon(), done, completedAt));
        }
        data.putDay(new DayRecord(today, items));
    }

    /** 构造某天的初始记录：当天所有应做任务，均未完成。 */
    public DayRecord buildRecord(LocalDate date, List<TaskDef> tasks) {
        List<TaskSnapshot> items = tasks.stream()
                .filter(t -> t.isActiveOn(date))
                .sorted((a, b) -> Integer.compare(a.sortOrder(), b.sortOrder()))
                .map(TaskSnapshot::of)
                .toList();
        return new DayRecord(date, items);
    }

    /**
     * 切换今天某任务的完成状态，返回切换后的状态。
     * 若该任务今天不在记录中（已归档），不做任何修改。
     */
    public boolean toggleToday(AppData data, String taskId) {
        LocalDate today = time.today();
        ensureToday(data, today);
        DayRecord record = data.day(today).orElseThrow();
        boolean nowCompleted = !record.isCompleted(taskId);
        data.putDay(record.withCompletion(taskId, nowCompleted, nowCompleted ? time.now() : null));
        return nowCompleted;
    }

    public TimeSource timeSource() {
        return time;
    }
}
