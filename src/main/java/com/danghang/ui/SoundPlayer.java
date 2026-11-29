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
    }

    public void playCompletion() {
        play(true);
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
