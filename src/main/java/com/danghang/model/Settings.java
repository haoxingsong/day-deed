package com.danghang.model;

/**
 * 用户偏好设置，随主数据一起持久化。
 */
public final class Settings {

    /** 主题：light / dark / system */
    private String theme = "system";
    private boolean soundEnabled = true;
    private boolean celebrationEnabled = true;
    private boolean updateCheckEnabled = true;
    /** 用户主动跳过的版本，不再自动提示。 */
    private String skippedVersion = "";
    /** 已自动提示过的版本，避免每次启动都弹窗。 */
    private String lastNotifiedVersion = "";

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

    public boolean isUpdateCheckEnabled() {
        return updateCheckEnabled;
    }

    public void setUpdateCheckEnabled(boolean updateCheckEnabled) {
        this.updateCheckEnabled = updateCheckEnabled;
    }

    public String getSkippedVersion() {
        return skippedVersion == null ? "" : skippedVersion;
    }

    public void setSkippedVersion(String skippedVersion) {
        this.skippedVersion = skippedVersion == null ? "" : skippedVersion;
    }

    public String getLastNotifiedVersion() {
        return lastNotifiedVersion == null ? "" : lastNotifiedVersion;
    }

    public void setLastNotifiedVersion(String lastNotifiedVersion) {
        this.lastNotifiedVersion = lastNotifiedVersion == null ? "" : lastNotifiedVersion;
    }
}
