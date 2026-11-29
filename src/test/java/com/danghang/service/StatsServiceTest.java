package com.danghang.service;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import com.danghang.testutil.MutableTimeSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatsServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

    private MutableTimeSource time;
    private StatsService stats;
    private AppData data;

    @BeforeEach
    void setUp() {
        time = new MutableTimeSource(TODAY);
        stats = new StatsService(time);
        data = new AppData();
    }

    private TaskDef addTask(String id, String name, LocalDate createdAt, LocalDate archivedAt, int order) {
        TaskDef task = new TaskDef(id, name, "", "#2F6F5E", "", createdAt, archivedAt, order);
        data.addTask(task);
        return task;
    }

    private void addDay(LocalDate date, Object... completions) {
        List<TaskSnapshot> items = new ArrayList<>();
        for (int i = 0; i < completions.length; i += 2) {
            String taskId = (String) completions[i];
            boolean done = (boolean) completions[i + 1];
            LocalDateTime at = done ? date.atTime(9, 0) : null;
            items.add(new TaskSnapshot(taskId, taskId, "#2F6F5E", "", done, at));
        }
        data.putDay(new DayRecord(date, items));
    }

    @Test
    void dueDaysStartAtCreationDate() {
        addTask("t1", "任务一", TODAY.minusDays(3), null, 0);
        addDay(TODAY.minusDays(3), "t1", true);
        addDay(TODAY.minusDays(2), "t1", true);
        addDay(TODAY.minusDays(1), "t1", false);
        addDay(TODAY, "t1", false);

        List<TaskStat> result = stats.taskStats(data, TODAY.minusDays(6), TODAY);
        assertEquals(1, result.size());
        // 创建日(26) 到 今天(29)：4 天，而不是区间内的 7 天
        assertEquals(4, result.get(0).dueDays());
        assertEquals(2, result.get(0).doneDays());
        assertEquals(0.5, result.get(0).rate(), 1e-9);
    }

    @Test
    void archivedTaskStopsCountingFromArchiveDate() {
        addTask("t1", "任务一", TODAY.minusDays(9), TODAY.minusDays(2), 0);
        for (int i = 9; i >= 2; i--) {
            addDay(TODAY.minusDays(i), "t1", true);
        }

        List<TaskStat> result = stats.taskStats(data, TODAY.minusDays(9), TODAY);
        assertEquals(1, result.size());
        // 创建日 20 到归档前一天 26，共 7 天
        assertEquals(7, result.get(0).dueDays());
        assertEquals(7, result.get(0).doneDays());
    }

    @Test
    void archivedTaskStillAppearsInStats() {
        addTask("t1", "已归档", TODAY.minusDays(5), TODAY.minusDays(1), 0);
        List<TaskStat> result = stats.taskStats(data, TODAY.minusDays(5), TODAY);
        assertEquals(1, result.size());
        assertEquals(4, result.get(0).dueDays());
        assertEquals(0, result.get(0).doneDays());
    }

    @Test
    void futureDaysAreNotCounted() {
        addTask("t1", "任务一", TODAY.minusDays(1), null, 0);
        List<TaskStat> result = stats.taskStats(data, TODAY.minusDays(1), TODAY.plusDays(10));
        assertEquals(2, result.get(0).dueDays());
    }

    @Test
    void zeroDueDaysShowsNoTaskStat() {
        addTask("t1", "未来任务", TODAY.plusDays(3), null, 0);
        List<TaskStat> result = stats.taskStats(data, TODAY.minusDays(7), TODAY);
        assertTrue(result.isEmpty());
        Overview overview = stats.overview(data, TODAY.minusDays(7), TODAY);
        assertEquals(0, overview.totalDue());
        assertTrue(Double.isNaN(overview.rate()));
    }

    @Test
    void missingRecordsCountAsNotDone() {
        addTask("t1", "任务一", TODAY.minusDays(2), null, 0);
        // 只有今天有记录，前两天没有落盘记录
        addDay(TODAY, "t1", true);
        TaskStat stat = stats.taskStats(data, TODAY.minusDays(2), TODAY).get(0);
        assertEquals(3, stat.dueDays());
        assertEquals(1, stat.doneDays());
    }

    @Test
    void currentStreakCountsTodayWhenFullyDone() {
        addTask("t1", "任务一", TODAY.minusDays(10), null, 0);
        addTask("t2", "任务二", TODAY.minusDays(10), null, 1);
        for (int i = 4; i >= 0; i--) {
            addDay(TODAY.minusDays(i), "t1", true, "t2", true);
        }
        assertEquals(5, stats.currentStreak(data));
        assertEquals(5, stats.longestStreak(data));
    }

    @Test
    void incompleteTodayDoesNotBreakStreak() {
        addTask("t1", "任务一", TODAY.minusDays(10), null, 0);
        for (int i = 4; i >= 1; i--) {
            addDay(TODAY.minusDays(i), "t1", true);
        }
        addDay(TODAY, "t1", false);
        assertEquals(4, stats.currentStreak(data));
        assertEquals(4, stats.longestStreak(data));
    }

    @Test
    void gapBreaksStreak() {
        addTask("t1", "任务一", TODAY.minusDays(10), null, 0);
        addDay(TODAY.minusDays(4), "t1", true);
        addDay(TODAY.minusDays(3), "t1", false);
        addDay(TODAY.minusDays(2), "t1", true);
        addDay(TODAY.minusDays(1), "t1", true);
        addDay(TODAY, "t1", true);
        assertEquals(3, stats.currentStreak(data));
        assertEquals(3, stats.longestStreak(data));
    }

    @Test
    void daysWithoutTasksAreSkipped() {
        // 任务从 27 号才开始，之前没有任何应做任务
        addTask("t1", "任务一", TODAY.minusDays(2), null, 0);
        addDay(TODAY.minusDays(1), "t1", true);
        addDay(TODAY, "t1", true);
        assertEquals(2, stats.currentStreak(data));
        assertEquals(2, stats.longestStreak(data));
    }

    @Test
    void emptyDataHasZeroStreak() {
        assertEquals(0, stats.currentStreak(data));
        assertEquals(0, stats.longestStreak(data));
        assertEquals(0, stats.overview(data, TODAY.minusDays(7), TODAY).totalDue());
    }

    @Test
    void overviewAggregatesTaskStats() {
        addTask("t1", "任务一", TODAY.minusDays(1), null, 0);
        addTask("t2", "任务二", TODAY.minusDays(1), null, 1);
        addDay(TODAY.minusDays(1), "t1", true, "t2", false);
        addDay(TODAY, "t1", true, "t2", false);

        Overview overview = stats.overview(data, TODAY.minusDays(1), TODAY);
        assertEquals(4, overview.totalDue());
        assertEquals(2, overview.totalDone());
        assertEquals(0.5, overview.rate(), 1e-9);
    }

    @Test
    void taskStreakWithoutTodayCompletionStartsYesterday() {
        addTask("t1", "任务一", TODAY.minusDays(4), null, 0);
        addDay(TODAY.minusDays(2), "t1", true);
        addDay(TODAY.minusDays(1), "t1", true);
        assertEquals(2, stats.taskStreak(data, "t1"));

        addDay(TODAY, "t1", true);
        assertEquals(3, stats.taskStreak(data, "t1"));
    }

    @Test
    void taskStreakStopsAtMissedDay() {
        addTask("t1", "任务一", TODAY.minusDays(5), null, 0);
        addDay(TODAY.minusDays(3), "t1", true);
        addDay(TODAY.minusDays(2), "t1", false);
        addDay(TODAY.minusDays(1), "t1", true);
        addDay(TODAY, "t1", true);
        assertEquals(2, stats.taskStreak(data, "t1"));
    }

    @Test
    void archivedTaskHasZeroStreak() {
        addTask("t1", "任务一", TODAY.minusDays(4), TODAY, 0);
        for (int i = 4; i >= 1; i--) {
            addDay(TODAY.minusDays(i), "t1", true);
        }
        assertEquals(0, stats.taskStreak(data, "t1"));
    }

    @Test
    void dailyStatsCappedAtToday() {
        addTask("t1", "任务一", TODAY.minusDays(2), null, 0);
        addDay(TODAY.minusDays(2), "t1", true);
        addDay(TODAY.minusDays(1), "t1", false);
        List<DayStat> daily = stats.dailyStats(data, TODAY.minusDays(2), TODAY.plusDays(5));
        assertEquals(3, daily.size());
        assertTrue(daily.get(0).complete());
        assertEquals(0, daily.get(1).done());
        assertEquals(0, daily.get(2).done());
    }
}
