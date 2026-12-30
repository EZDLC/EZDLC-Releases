package ezdlc.events.impl;

import ezdlc.IMinecraft;
import ezdlc.events.api.events.callables.EventCancellable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FovEvent extends EventCancellable implements IMinecraft {
    private static float smoothRatio = 1.0f;
    private static long lastTime = 0;

    float fov;
    final float baseFov;

    public FovEvent() {
        this.baseFov = 0.0f;
    }

    public FovEvent(float fov) {
        this.fov = fov;
        this.baseFov = fov;
    }

    public static float getSmoothRatio() {
        return smoothRatio;
    }

    public static void reset() {
        smoothRatio = 1.0f;
        lastTime = 0;
    }

    public void updateSmooth() {
        long now = System.nanoTime();
        if (lastTime == 0 || mc.player == null || mc.world == null) {
            smoothRatio = 1.0f;
            lastTime = now;
        }

        float dt = (now - lastTime) / 1_000_000_000.0f;
        lastTime = now;
        if (dt > 0.1f) {
            dt = 0.1f;
        }

        float targetRatio = baseFov > 0.0f ? fov / baseFov : 1.0f;
        float speed = 14.0f;
        float factor = 1.0f - (float) Math.exp(-speed * dt);
        smoothRatio += (targetRatio - smoothRatio) * factor;

        if (Math.abs(smoothRatio - targetRatio) < 0.002f && Math.abs(targetRatio - 1.0f) < 0.002f) {
            smoothRatio = 1.0f;
        }

        if (Math.abs(smoothRatio - 1.0f) > 0.002f) {
            this.fov = baseFov * smoothRatio;
            cancel();
        } else {
            this.fov = baseFov;
        }
    }
}
