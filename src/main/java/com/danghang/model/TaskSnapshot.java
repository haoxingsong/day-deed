package com.danghang.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 某一天内某个任务的快照：保存当时的名称与颜色，保证历史不随任务定义变化而改变。
 *
 * @param taskId      对应的任务 id
 * @param name        当时的任务名称
 * @param color       当时的任务颜色
 * @param icon        当时的图标
 * @param completed   当天是否完成
 * @param completedAt 完成时间，未完成时为 null
 */
public record TaskSnapshot(
        String taskId,
        String name,
        String color,
        String icon,
        boolean completed,
        LocalDateTime completedAt) {

    public TaskSnapshot {
        Objects.requireNonNull(taskId, "taskId");
        name = name == null ? "" : name;
        color = (color == null || color.isBlank()) ? "#2F6F5E" : color;
        icon = icon == null ? "" : icon;
    }

    public static TaskSnapshot of(TaskDef task) {
        return new TaskSnapshot(task.id(), task.name(), task.color(), task.icon(), false, null);
    }

    public TaskSnapshot withCompleted(boolean done, LocalDateTime at) {
        return new TaskSnapshot(taskId, name, color, icon, done, done ? at : null);
    }
}
