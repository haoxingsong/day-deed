package com.danghang.service;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 内置示例数据：全部为代码内的虚构内容，不读取任何用户数据，可一键清空。
 */
public final class SampleData {

    private static final String PREFIX = "sample-";
    private static final int HISTORY_DAYS = 24;

    private SampleData() {
    }

    /** 清空当前数据并载入示例：5 个任务 + 过去 24 天的完成记录。 */
    public static void install(AppData data, DayService dayService) {
        LocalDate today = dayService.timeSource().today();
        data.setTasks(new ArrayList<>());
        data.setDays(new TreeMap<>());
        data.setSampleData(true);

        String[][] defs = {
                {"01", "晨间阅读 30 分钟", "书", "#2F6F5E", "起床后先读几页，保持输入。"},
                {"02", "运动打卡", "跑", "#C97B3C", "跑步或力量训练，至少 20 分钟。"},
                {"03", "深度工作 2 小时", "码", "#3D6E9E", "关掉通知，专注一件最重要的事。"},
                {"04", "喝够 8 杯水", "水", "#4C9AA8", ""},
                {"05", "睡前复盘", "静", "#8A6BA8", "记下今天的一件小成就。"},
        };
        LocalDate createdAt = today.minusDays(HISTORY_DAYS);
        List<TaskDef> tasks = new ArrayList<>();
        for (int i = 0; i < defs.length; i++) {
            String[] d = defs[i];
            tasks.add(new TaskDef(PREFIX + d[0], d[1], d[4], d[3], d[2], createdAt, null, i));
        }
        data.setTasks(tasks);

        for (int offset = HISTORY_DAYS; offset >= 1; offset--) {
            LocalDate date = today.minusDays(offset);
            List<TaskSnapshot> items = new ArrayList<>();
            for (int j = 0; j < tasks.size(); j++) {
                TaskDef task = tasks.get(j);
                boolean done = ((offset * 3 + j * 5) % 7) != 0;
                LocalDateTime at = done
                        ? date.atTime(8 + (j * 2) % 12, 10 + (j * 7) % 50)
                        : null;
                items.add(new TaskSnapshot(task.id(), task.name(), task.color(), task.icon(), done, at));
            }
            data.putDay(new DayRecord(date, items));
        }
        data.setLastActiveDate(today);
        dayService.syncToday(data);
    }

    /** 仅移除示例数据，保留用户自己后来创建的任务与记录。 */
    public static void clear(AppData data) {
        data.setTasks(data.getTasks().stream().filter(t -> !t.id().startsWith(PREFIX)).toList());
        Map<String, DayRecord> days = data.getDays();
        List<String> toRemove = new ArrayList<>();
        for (Map.Entry<String, DayRecord> entry : days.entrySet()) {
            DayRecord record = entry.getValue();
            List<TaskSnapshot> remaining = record.items().stream()
                    .filter(s -> !s.taskId().startsWith(PREFIX))
                    .toList();
            if (remaining.isEmpty()) {
                toRemove.add(entry.getKey());
            } else if (remaining.size() != record.items().size()) {
                days.put(entry.getKey(), record.withItems(remaining));
            }
        }
        toRemove.forEach(days::remove);
        data.setSampleData(false);
    }

    public static boolean isSampleTaskId(String id) {
        return id != null && id.startsWith(PREFIX);
    }
}
