package com.danghang.service;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 统计口径的唯一实现。全部方法不依赖 JavaFX，可独立单测。
 *
 * <p>应完成天数：区间内任务已创建且未归档的日期数（创建当天计入，归档当天起不计入，未来日期不计入）。
 * 完成率 = 实际完成天数 / 应完成天数，应完成天数为 0 时由界面显示「—」。</p>
 */
public final class StatsService {

    private final TimeSource time;

    public StatsService(TimeSource time) {
        this.time = Objects.requireNonNull(time, "time");
    }

    /** 区间内每个任务的完成情况，只保留区间内有应完成天数的任务。 */
    public List<TaskStat> taskStats(AppData data, LocalDate from, LocalDate to) {
        LocalDate today = time.today();
        LocalDate end = to.isAfter(today) ? today : to;
        LocalDate start = from;
        if (end.isBefore(start)) {
            return List.of();
        }
        List<TaskStat> stats = new ArrayList<>();
        for (TaskDef task : data.sortedTasks()) {
            LocalDate taskStart = task.createdAt().isAfter(start) ? task.createdAt() : start;
            LocalDate taskEnd = end;
            if (task.archivedAt() != null) {
                LocalDate beforeArchive = task.archivedAt().minusDays(1);
                if (beforeArchive.isBefore(taskEnd)) {
                    taskEnd = beforeArchive;
                }
            }
            if (taskStart.isAfter(taskEnd)) {
                continue;
            }
            int due = 0;
            int done = 0;
            for (LocalDate d = taskStart; !d.isAfter(taskEnd); d = d.plusDays(1)) {
                due++;
                DayRecord record = data.getDays().get(d.format(AppData.DAY_KEY));
                if (record != null && record.isCompleted(task.id())) {
                    done++;
                }
            }
            if (due > 0) {
                stats.add(new TaskStat(task.id(), task.name(), task.color(), task.icon(), due, done));
            }
        }
        stats.sort(Comparator.comparingDouble(TaskStat::rate).reversed().thenComparing(TaskStat::name));
        return stats;
    }

    /** 区间内每一天的完成概况（截止今天）。 */
    public List<DayStat> dailyStats(AppData data, LocalDate from, LocalDate to) {
        LocalDate today = time.today();
        LocalDate end = to.isAfter(today) ? today : to;
        List<DayStat> result = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(end); d = d.plusDays(1)) {
            result.add(dayStat(data, d));
        }
        return result;
    }

    /** 某一天的完成概况。 */
    public DayStat dayStat(AppData data, LocalDate date) {
        List<TaskDef> dueTasks = dueTasksOn(data, date);
        if (dueTasks.isEmpty()) {
            return new DayStat(date, 0, 0, data.hasDay(date));
        }
        DayRecord record = data.getDays().get(date.format(AppData.DAY_KEY));
        int done = 0;
        if (record != null) {
            for (TaskDef task : dueTasks) {
                if (record.isCompleted(task.id())) {
                    done++;
                }
            }
        }
        return new DayStat(date, dueTasks.size(), done, record != null);
    }

    /** 某天应完成的任务定义（按创建/归档区间判断）。 */
    public List<TaskDef> dueTasksOn(AppData data, LocalDate date) {
        return data.getTasks().stream().filter(t -> t.isActiveOn(date)).toList();
    }

    /** 区间总览，连续打卡按今天计算。 */
    public Overview overview(AppData data, LocalDate from, LocalDate to) {
        List<TaskStat> stats = taskStats(data, from, to);
        int due = stats.stream().mapToInt(TaskStat::dueDays).sum();
        int done = stats.stream().mapToInt(TaskStat::doneDays).sum();
        return new Overview(due, done, currentStreak(data), longestStreak(data));
    }

    /**
     * 当前连续打卡天数：从今天（若今天应做任务已全部完成）或昨天起向前数，
     * 遇到"有应做任务但未全部完成"的日子即停止；今天未过完不算断签。
     */
    public int currentStreak(AppData data) {
        LocalDate today = time.today();
        int streak = 0;
        LocalDate cursor;
        if (dayStat(data, today).complete()) {
            streak = 1;
            cursor = today.minusDays(1);
        } else {
            cursor = today.minusDays(1);
        }
        Optional<LocalDate> earliest = data.earliestDate();
        if (earliest.isEmpty()) {
            return streak;
        }
        while (!cursor.isBefore(earliest.get())) {
            DayStat stat = dayStat(data, cursor);
            if (stat.due() == 0) {
                cursor = cursor.minusDays(1);
                continue;
            }
            if (!stat.complete()) {
                break;
            }
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    /** 历史最长连续打卡天数。没有应做任务的日子不计数也不打断。 */
    public int longestStreak(AppData data) {
        Optional<LocalDate> earliest = data.earliestDate();
        if (earliest.isEmpty()) {
            return 0;
        }
        LocalDate today = time.today();
        int best = 0;
        int run = 0;
        for (LocalDate d = earliest.get(); !d.isAfter(today); d = d.plusDays(1)) {
            DayStat stat = dayStat(data, d);
            if (stat.due() == 0) {
                continue;
            }
            if (stat.complete()) {
                run++;
                best = Math.max(best, run);
            } else {
                run = 0;
            }
        }
        return best;
    }

    /**
     * 单个任务当前连续完成天数，用于今日列表徽标。
     * 今天已完成则从今天起数，否则从昨天起数（今天未过完不算断签）。
     */
    public int taskStreak(AppData data, String taskId) {
        TaskDef task = data.findTask(taskId).orElse(null);
        LocalDate today = time.today();
        if (task == null || task.isArchived() || !task.isActiveOn(today)) {
            return 0;
        }
        int streak = 0;
        boolean doneToday = data.day(today).map(r -> r.isCompleted(taskId)).orElse(false);
        if (doneToday) {
            streak = 1;
        }
        LocalDate cursor = today.minusDays(1);
        while (!cursor.isBefore(task.createdAt())) {
            if (!task.isActiveOn(cursor)) {
                cursor = cursor.minusDays(1);
                continue;
            }
            boolean done = data.day(cursor).map(r -> r.isCompleted(taskId)).orElse(false);
            if (!done) {
                break;
            }
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    public TimeSource timeSource() {
        return time;
    }
}
