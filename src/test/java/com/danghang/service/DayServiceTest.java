package com.danghang.service;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import com.danghang.testutil.MutableTimeSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayServiceTest {

    private static final LocalDate DAY1 = LocalDate.of(2026, 11, 25);

    private MutableTimeSource time;
    private DayService service;
    private AppData data;

    @BeforeEach
    void setUp() throws Exception {
        time = new MutableTimeSource(DAY1);
        service = new DayService(time);
        data = new AppData();
        data.addTask(new TaskDef("t1", "任务一", "", "#2F6F5E", "", DAY1, null, 0));
        data.addTask(new TaskDef("t2", "任务二", "", "#C97B3C", "", DAY1, null, 1));
        data.addTask(new TaskDef("t3", "任务三", "", "#3D6E9E", "", DAY1, null, 2));
        service.settle(data);
    }

    @Test
    void firstLaunchCreatesTodayOnly() {
        assertEquals(DAY1, data.getLastActiveDate());
        DayRecord record = data.day(DAY1).orElseThrow();
        assertEquals(3, record.totalCount());
        assertEquals(0, record.completedCount());
    }

    @Test
    void toggleWritesCompletionAndTimestamp() {
        assertTrue(service.toggleToday(data, "t1"));
        DayRecord record = data.day(DAY1).orElseThrow();
        assertTrue(record.isCompleted("t1"));
        assertNotNull(record.find("t1").orElseThrow().completedAt());

        assertFalse(service.toggleToday(data, "t1"));
        assertNull(data.day(DAY1).orElseThrow().find("t1").orElseThrow().completedAt());
    }

    @Test
    void settlementFillsMissingDaysAsIncomplete() {
        service.toggleToday(data, "t1");
        service.toggleToday(data, "t2");

        // 关闭 4 天后重启
        time.moveTo(DAY1.plusDays(4));
        List<LocalDate> created = service.settle(data);

        assertEquals(4, created.size());
        assertEquals(List.of(DAY1.plusDays(1), DAY1.plusDays(2), DAY1.plusDays(3), DAY1.plusDays(4)), created);
        DayRecord yesterday = data.day(DAY1.plusDays(3)).orElseThrow();
        assertEquals(3, yesterday.totalCount());
        assertEquals(0, yesterday.completedCount());
        // 旧的一天仍保留原来的 2/3
        assertEquals(2, data.day(DAY1).orElseThrow().completedCount());
        // 今天的新记录是全新的
        assertEquals(0, data.day(DAY1.plusDays(4)).orElseThrow().completedCount());
    }

    @Test
    void settleIsIdempotent() {
        assertTrue(service.settle(data).isEmpty());
        assertEquals(1, data.getDays().size());
    }

    @Test
    void syncTodayKeepsCompletionWhileRenamingCurrentTask() {
        service.toggleToday(data, "t1");
        TaskDef renamed = data.findTask("t1").orElseThrow().withName("任务一（新）");
        data.replaceTask(renamed);

        service.syncToday(data);

        DayRecord today = data.day(DAY1).orElseThrow();
        assertEquals("任务一（新）", today.find("t1").orElseThrow().name());
        assertTrue(today.isCompleted("t1"));
        assertEquals(1, today.completedCount());
    }

    @Test
    void syncTodayDoesNotTouchHistory() {
        service.toggleToday(data, "t1");
        DayRecord before = data.day(DAY1).orElseThrow();

        time.moveTo(DAY1.plusDays(1));
        service.settle(data);
        data.replaceTask(data.findTask("t1").orElseThrow().withName("改名后"));
        service.syncToday(data);

        assertEquals(before.find("t1").orElseThrow().name(), data.day(DAY1).orElseThrow().find("t1").orElseThrow().name());
        assertEquals("改名后", data.day(DAY1.plusDays(1)).orElseThrow().find("t1").orElseThrow().name());
    }

    @Test
    void archivedTaskDisappearsFromTodayButStaysInHistory() {
        service.toggleToday(data, "t1");
        service.toggleToday(data, "t2");
        DayRecord yesterdayRecord = new DayRecord(DAY1.minusDays(1), List.of(
                new TaskSnapshot("t1", "任务一", "#2F6F5E", "", true, DAY1.minusDays(1).atTime(9, 0)),
                new TaskSnapshot("t2", "任务二", "#C97B3C", "", true, DAY1.minusDays(1).atTime(10, 0))));
        data.putDay(yesterdayRecord);

        data.replaceTask(data.findTask("t2").orElseThrow().withArchivedAt(DAY1));
        service.syncToday(data);

        DayRecord today = data.day(DAY1).orElseThrow();
        assertEquals(2, today.totalCount());
        assertFalse(today.find("t2").isPresent());
        assertEquals(1, today.completedCount());

        DayRecord history = data.day(DAY1.minusDays(1)).orElseThrow();
        assertEquals(2, history.totalCount());
        assertTrue(history.isCompleted("t2"));
    }

    @Test
    void restoredTaskReappearsToday() {
        data.replaceTask(data.findTask("t3").orElseThrow().withArchivedAt(DAY1));
        service.syncToday(data);
        assertFalse(data.day(DAY1).orElseThrow().find("t3").isPresent());

        data.replaceTask(data.findTask("t3").orElseThrow().withArchivedAt(null));
        service.syncToday(data);
        assertTrue(data.day(DAY1).orElseThrow().find("t3").isPresent());
    }

    @Test
    void clockMovedBackwardsDoesNotDeleteRecords() {
        time.moveTo(DAY1.plusDays(2));
        service.settle(data);
        int daysBefore = data.getDays().size();

        time.moveTo(DAY1);
        service.settle(data);

        assertEquals(daysBefore, data.getDays().size());
        assertEquals(DAY1, data.getLastActiveDate());
    }
}
