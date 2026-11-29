package com.danghang.ui.component;

import com.danghang.ui.Palette;
import com.danghang.ui.ThemeManager;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 打勾时的轻量彩带粒子层。完全鼠标穿透，不拦截任何交互。
 */
public final class ConfettiLayer extends Region {

    private final Canvas canvas = new Canvas();
    private final List<Particle> particles = new ArrayList<>();
    private final Random random = new Random();
    private final ThemeManager theme;
    private final AnimationTimer timer;
    private boolean running;

    private static final class Particle {
        double x;
        double y;
        double vx;
        double vy;
        double rotation;
        double rotationSpeed;
        double width;
        double height;
        double life;
        double maxLife;
        Color color;
    }

    public ConfettiLayer(ThemeManager theme) {
        this.theme = theme;
        getChildren().add(canvas);
        setMouseTransparent(true);
        setPickOnBounds(false);
        widthProperty().addListener((obs, old, w) -> {
            canvas.setWidth(w.doubleValue());
            redraw();
        });
        heightProperty().addListener((obs, old, h) -> {
            canvas.setHeight(h.doubleValue());
            redraw();
        });
        timer = new AnimationTimer() {
            private long last;

            @Override
            public void handle(long now) {
                if (last == 0) {
                    last = now;
                    return;
                }
                double dt = Math.min(0.05, (now - last) / 1_000_000_000.0);
                last = now;
                tick(dt);
            }
        };
        theme.addThemeListener(this::redraw);
    }

    /** 在 (x, y) 处喷发一簇彩带。 */
    public void burst(double x, double y, int count) {
        Palette p = theme.palette();
        Color[] palette = {p.accent(), p.amber(), p.success(), p.heat3(), p.danger(), p.accentSoft()};
        for (int i = 0; i < count; i++) {
            Particle particle = new Particle();
            double angle = -Math.PI / 2 + (random.nextDouble() - 0.5) * Math.PI * 1.15;
            double speed = 180 + random.nextDouble() * 340;
            particle.x = x + (random.nextDouble() - 0.5) * 24;
            particle.y = y + (random.nextDouble() - 0.5) * 8;
            particle.vx = Math.cos(angle) * speed;
            particle.vy = Math.sin(angle) * speed;
            particle.rotation = random.nextDouble() * 360;
            particle.rotationSpeed = (random.nextDouble() - 0.5) * 720;
            particle.width = 5 + random.nextDouble() * 7;
            particle.height = 3 + random.nextDouble() * 5;
            particle.maxLife = 0.9 + random.nextDouble() * 0.7;
            particle.life = particle.maxLife;
            particle.color = palette[random.nextInt(palette.length)];
            particles.add(particle);
        }
        if (!running) {
            running = true;
            timer.start();
        }
    }

    /** 更适合"全部完成"的满屏庆祝。 */
    public void celebrate() {
        double w = Math.max(1, getWidth());
        burst(w * 0.5, getHeight() * 0.35, 90);
        burst(w * 0.25, getHeight() * 0.3, 45);
        burst(w * 0.75, getHeight() * 0.3, 45);
    }

    public void clearParticles() {
        particles.clear();
        redraw();
    }

    private void tick(double dt) {
        for (Particle p : particles) {
            p.vy += 620 * dt;
            p.vx *= 0.992;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.rotation += p.rotationSpeed * dt;
            p.life -= dt;
        }
        particles.removeIf(p -> p.life <= 0 || p.y > getHeight() + 40);
        redraw();
        if (particles.isEmpty()) {
            running = false;
            timer.stop();
        }
    }

    private void redraw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        for (Particle p : particles) {
            double alpha = Math.max(0, Math.min(1, p.life / p.maxLife));
            g.save();
            g.setGlobalAlpha(alpha);
            g.translate(p.x, p.y);
            g.rotate(p.rotation);
            g.setFill(p.color);
            g.fillRoundRect(-p.width / 2, -p.height / 2, p.width, p.height, 2, 2);
            g.restore();
        }
    }
}
