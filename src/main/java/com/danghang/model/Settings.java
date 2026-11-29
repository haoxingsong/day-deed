package com.danghang.model;

/**
 * 用户偏好设置，随主数据一起持久化。
 */
public final class Settings {

    /** 主题：light / dark / system */
    private String theme = "system";
    private boolean soundEnabled = true;
    private boolean celebrationEnabled = true;

    public String getTheme() {
        return theme == null ? "system" : theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public boolean isSoundEnabled() {
        return soundEnabled;
    }

    public void setSoundEnabled(boolean soundEnabled) {
        this.soundEnabled = soundEnabled;
    }

    public boolean isCelebrationEnabled() {
        return celebrationEnabled;
    }

    public void setCelebrationEnabled(boolean celebrationEnabled) {
        this.celebrationEnabled = celebrationEnabled;
    }
}
