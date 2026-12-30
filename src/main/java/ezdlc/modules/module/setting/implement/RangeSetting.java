package ezdlc.modules.module.setting.implement;

import ezdlc.modules.module.setting.Setting;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Getter
@Setter
@Accessors(chain = true)
public class RangeSetting extends Setting {
    private float min, max;
    private float rangeMin, rangeMax;
    private boolean integer;
    private int key = GLFW.GLFW_KEY_UNKNOWN;
    private int type = 1;
    private boolean holdMode = false;
    private float bindMin, bindMax;
    private boolean bindActive = false;
    private boolean bindValuesInitialized = false;

    public RangeSetting(String name, String description) {
        super(name, description);
        this.min = 0;
        this.max = 10;
        this.rangeMin = 0;
        this.rangeMax = 10;
        this.bindMin = 0;
        this.bindMax = 10;
    }

    public RangeSetting range(float rangeMin, float rangeMax) {
        this.rangeMin = rangeMin;
        this.rangeMax = rangeMax;
        this.min = Math.max(rangeMin, Math.min(rangeMax, this.min));
        this.max = Math.max(rangeMin, Math.min(rangeMax, this.max));
        this.bindMin = Math.max(rangeMin, Math.min(rangeMax, this.bindMin));
        this.bindMax = Math.max(rangeMin, Math.min(rangeMax, this.bindMax));
        return this;
    }

    public RangeSetting range(int rangeMin, int rangeMax) {
        this.integer = true;
        return range((float) rangeMin, (float) rangeMax);
    }

    public RangeSetting rangeValues(float min, float max) {
        this.integer = false;
        this.min = Math.max(rangeMin, Math.min(rangeMax, min));
        this.max = Math.max(rangeMin, Math.min(rangeMax, max));
        if (this.min > this.max) {
            this.max = this.min;
        }
        if (!this.bindValuesInitialized) {
            this.bindMin = this.min;
            this.bindMax = this.max;
            this.bindValuesInitialized = true;
        }
        return this;
    }

    public RangeSetting rangeValues(int min, int max) {
        this.integer = true;
        this.min = Math.max(rangeMin, Math.min(rangeMax, min));
        this.max = Math.max(rangeMin, Math.min(rangeMax, max));
        if (this.min > this.max) {
            this.max = this.min;
        }
        if (!this.bindValuesInitialized) {
            this.bindMin = this.min;
            this.bindMax = this.max;
            this.bindValuesInitialized = true;
        }
        return this;
    }

    public RangeSetting setBindValues(float bindMin, float bindMax) {
        this.bindMin = Math.max(rangeMin, Math.min(rangeMax, bindMin));
        this.bindMax = Math.max(rangeMin, Math.min(rangeMax, bindMax));
        if (this.bindMin > this.bindMax) {
            this.bindMax = this.bindMin;
        }
        this.bindValuesInitialized = true;
        return this;
    }

    public RangeSetting setBindMin(float bindMin) {
        this.bindMin = Math.max(rangeMin, Math.min(rangeMax, bindMin));
        if (this.bindMin > this.bindMax) {
            this.bindMax = this.bindMin;
        }
        this.bindValuesInitialized = true;
        return this;
    }

    public RangeSetting setBindMax(float bindMax) {
        this.bindMax = Math.min(rangeMax, Math.max(rangeMin, bindMax));
        if (this.bindMax < this.bindMin) {
            this.bindMin = this.bindMax;
        }
        this.bindValuesInitialized = true;
        return this;
    }

    public float getBaseMin() {
        return min;
    }

    public float getBaseMax() {
        return max;
    }

    public float getMin() {
        if (key != GLFW.GLFW_KEY_UNKNOWN && bindActive) {
            return Math.max(rangeMin, Math.min(rangeMax, bindMin));
        }
        return min;
    }

    public float getMax() {
        if (key != GLFW.GLFW_KEY_UNKNOWN && bindActive) {
            return Math.max(rangeMin, Math.min(rangeMax, bindMax));
        }
        return max;
    }

    public RangeSetting clampValues(float min, float max) {
        this.min = Math.max(min, this.min);
        this.max = Math.min(max, this.max);
        if (this.min > this.max) {
            this.max = this.min;
        }
        return this;
    }

    public float getRandom() {
        float curMin = getMin();
        float curMax = getMax();
        if (curMax <= curMin) return curMin;
        return ThreadLocalRandom.current().nextFloat(curMin, curMax);
    }

    public int getRandomInt() {
        int curMin = getMinInt();
        int curMax = getMaxInt();
        if (curMax <= curMin) return curMin;
        return ThreadLocalRandom.current().nextInt(curMin, curMax);
    }

    public int getMinInt() {
        return (int) getMin();
    }

    public int getMaxInt() {
        return (int) getMax();
    }

    public RangeSetting setMin(float min) {
        this.min = Math.max(rangeMin, Math.min(rangeMax, min));
        if (this.min > this.max) {
            this.max = this.min;
        }
        if (!this.bindValuesInitialized) {
            this.bindMin = this.min;
        }
        return this;
    }

    public RangeSetting setMax(float max) {
        this.max = Math.min(rangeMax, Math.max(rangeMin, max));
        if (this.max < this.min) {
            this.min = this.max;
        }
        if (!this.bindValuesInitialized) {
            this.bindMax = this.max;
        }
        return this;
    }

    public RangeSetting visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }

    public static int pickKnob(float k1X, float k2X, float minVal, float maxVal, float minBound, float maxBound, double mouseX) {
        if (Math.abs(k2X - k1X) < 1.0f) {
            if (minVal <= minBound) return 2;
            if (maxVal >= maxBound) return 1;
            return mouseX >= k1X ? 2 : 1;
        }
        float d1 = (float) Math.abs(mouseX - k1X);
        float d2 = (float) Math.abs(mouseX - k2X);
        return d1 <= d2 ? 1 : 2;
    }
}
