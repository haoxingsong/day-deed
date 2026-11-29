package com.danghang.ui;

import com.danghang.model.Settings;
import javafx.scene.media.AudioClip;

import java.net.URL;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 完成音效。资源缺失或系统不支持时静默降级，不影响打勾流程。
 */
public final class SoundPlayer {

    private static final Logger LOG = Logger.getLogger(SoundPlayer.class.getName());

    private final Settings settings;
    private AudioClip clip;
    private AudioClip celebrationClip;

    public SoundPlayer(Settings settings) {
        this.settings = settings;
        try {
            URL url = SoundPlayer.class.getResource("/audio/chime.wav");
            if (url != null) {
                clip = new AudioClip(url.toExternalForm());
                clip.setVolume(0.55);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "音效加载失败，已静音", e);
        }
        try {
            URL url = SoundPlayer.class.getResource("/audio/celebration.wav");
            if (url != null) {
                celebrationClip = new AudioClip(url.toExternalForm());
                celebrationClip.setVolume(0.7);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "庆祝音效加载失败，将回退到完成音效", e);
        }
    }

    public void playCompletion() {
        play(true);
    }

    /** 今日全部完成时的庆祝音效；资源缺失时回退到普通完成音效。 */
    public void playCelebration() {
        if (!settings.isSoundEnabled()) {
            return;
        }
        AudioClip target = celebrationClip != null ? celebrationClip : clip;
        if (target == null) {
            return;
        }
        try {
            target.play();
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "播放庆祝音效失败", e);
        }
    }

    public void preview() {
        play(false);
    }

    private void play(boolean respectSetting) {
        if (respectSetting && !settings.isSoundEnabled()) {
            return;
        }
        if (clip == null) {
            return;
        }
        try {
            clip.play();
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "播放音效失败", e);
        }
    }
}
