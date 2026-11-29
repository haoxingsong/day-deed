package com.danghang.model;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 应用全量数据：任务定义 + 每日记录 + 设置 + 上次活跃日期。
 * 作为单个 JSON 文档持久化，schemaVersion 用于导入校验与未来迁移。
 */
public final class AppData {

    public static final int SCHEMA_VERSION = 1;
    public static final DateTimeFormatter DAY_KEY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private int schemaVersion = SCHEMA_VERSION;
    private List<TaskDef> tasks = new ArrayList<>();
    private Map<String, DayRecord> days = new TreeMap<>();
    private Settings settings = new Settings();
    private LocalDate lastActiveDate;
    private boolean sampleData;

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public List<TaskDef> getTasks() {
        return tasks == null ? new ArrayList<>() : tasks;
    }

    public void setTasks(List<TaskDef> tasks) {
        this.tasks = tasks == null ? new ArrayList<>() : new ArrayList<>(tasks);
    }

    public Map<String, DayRecord> getDays() {
        return days == null ? new TreeMap<>() : days;
    }

    public void setDays(Map<String, DayRecord> days) {
        this.days = days == null ? new TreeMap<>() : new TreeMap<>(days);
    }

    public Settings getSettings() {
        if (settings == null) {
            settings = new Settings();
        }
        return settings;
    }

    public void setSettings(Settings settings) {
        this.settings = settings == null ? new Settings() : settings;
    }

    public LocalDate getLastActiveDate() {
        return lastActiveDate;
    }

    public void setLastActiveDate(LocalDate lastActiveDate) {
        this.lastActiveDate = lastActiveDate;
    }

    public boolean isSampleData() {
        return sampleData;
    }

    public void setSampleData(boolean sampleData) {
        this.sampleData = sampleData;
    }

    /** 按 sortOrder 排序的任务定义（含已归档）。 */
    public List<TaskDef> sortedTasks() {
        List<TaskDef> copy = new ArrayList<>(getTasks());
        copy.sort(Comparator.comparingInt(TaskDef::sortOrder));
        return copy;
    }

    /** 未归档的任务，按 sortOrder 排序。 */
    public List<TaskDef> activeTasks() {
        return sortedTasks().stream().filter(t -> !t.isArchived()).toList();
    }

    /** 已归档的任务，最近归档的在前。 */
    public List<TaskDef> archivedTasks() {
        return sortedTasks().stream()
                .filter(TaskDef::isArchived)
                .sorted(Comparator.comparing(TaskDef::archivedAt).reversed())
                .toList();
    }

    public Optional<TaskDef> findTask(String taskId) {
        return getTasks().stream().filter(t -> t.id().equals(taskId)).findFirst();
    }

    /** 在任务定义列表中替换同 id 的任务；不存在则忽略。 */
    public void replaceTask(TaskDef task) {
        List<TaskDef> list = new ArrayList<>(getTasks());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(task.id())) {
                list.set(i, task);
                break;
            }
        }
        setTasks(list);
    }

    public void addTask(TaskDef task) {
        List<TaskDef> list = new ArrayList<>(getTasks());
        list.add(task);
        setTasks(list);
    }

    public Optional<DayRecord> day(LocalDate date) {
        return Optional.ofNullable(getDays().get(date.format(DAY_KEY)));
    }

    public void putDay(DayRecord record) {
        getDays().put(record.date().format(DAY_KEY), record);
    }

    public boolean hasDay(LocalDate date) {
        return getDays().containsKey(date.format(DAY_KEY));
    }

    /** 所有出现过的日期，升序。 */
    public List<LocalDate> recordedDates() {
        return getDays().values().stream()
                .map(DayRecord::date)
                .sorted()
                .toList();
    }

    /** 导入时整体覆盖内存数据，保留当前对象引用以便各视图继续使用。 */
    public void copyFrom(AppData other) {
        setSchemaVersion(other.getSchemaVersion());
        setTasks(other.getTasks());
        setDays(other.getDays());
        setSettings(other.getSettings());
        setLastActiveDate(other.getLastActiveDate());
        setSampleData(other.isSampleData());
    }

    /** 数据中最早涉及的日期：最早任务创建日与最早记录的较小值。 */
    public Optional<LocalDate> earliestDate() {
        Optional<LocalDate> earliestTask = getTasks().stream()
                .map(TaskDef::createdAt)
                .min(Comparator.naturalOrder());
        Optional<LocalDate> earliestDay = recordedDates().stream().findFirst();
        if (earliestTask.isPresent() && earliestDay.isPresent()) {
            return Optional.of(earliestTask.get().isBefore(earliestDay.get()) ? earliestTask.get() : earliestDay.get());
        }
        return earliestTask.isPresent() ? earliestTask : earliestDay;
    }
}
