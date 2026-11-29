package com.danghang.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 任务定义：只描述"这个任务是什么"，不含任何一天的完成状态。
 * 不可变对象，任何修改都通过 withXxx 生成新实例。
 *
 * @param id         唯一标识
 * @param name       任务名称
 * @param note       可选备注
 * @param color      主色（十六进制，形如 #2F6F5E）
 * @param icon       可选图标（emoji 或短字符）
 * @param createdAt  创建日期（含当天）
 * @param archivedAt 归档日期，当天起不再需要完成；null 表示未归档
 * @param sortOrder  排序序号，越小越靠前
 */
public record TaskDef(
        String id,
        String name,
        String note,
        String color,
        String icon,
        LocalDate createdAt,
        LocalDate archivedAt,
        int sortOrder) {

    public TaskDef {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        note = note == null ? "" : note;
        color = (color == null || color.isBlank()) ? "#2F6F5E" : color;
        icon = icon == null ? "" : icon;
        if (createdAt == null) {
            createdAt = LocalDate.now();
        }
        if (name.isBlank()) {
            throw new IllegalArgumentException("任务名称不能为空");
        }
    }

    /** 该任务在指定日期是否属于"应完成"。创建当天计入，归档当天起不计入。 */
    public boolean isActiveOn(LocalDate date) {
        return !date.isBefore(createdAt) && (archivedAt == null || date.isBefore(archivedAt));
    }

    @JsonIgnore
    public boolean isArchived() {
        return archivedAt != null;
    }

    public TaskDef withName(String newName) {
        return new TaskDef(id, newName, note, color, icon, createdAt, archivedAt, sortOrder);
    }

    public TaskDef withNote(String newNote) {
        return new TaskDef(id, name, newNote, color, icon, createdAt, archivedAt, sortOrder);
    }

    public TaskDef withColor(String newColor) {
        return new TaskDef(id, name, note, newColor, icon, createdAt, archivedAt, sortOrder);
    }

    public TaskDef withIcon(String newIcon) {
        return new TaskDef(id, name, note, color, newIcon, createdAt, archivedAt, sortOrder);
    }

    public TaskDef withSortOrder(int newOrder) {
        return new TaskDef(id, name, note, color, icon, createdAt, archivedAt, newOrder);
    }

    public TaskDef withArchivedAt(LocalDate date) {
        return new TaskDef(id, name, note, color, icon, createdAt, date, sortOrder);
    }
}
