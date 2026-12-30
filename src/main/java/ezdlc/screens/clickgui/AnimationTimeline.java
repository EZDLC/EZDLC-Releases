package ezdlc.screens.clickgui;

public class AnimationTimeline {

    private static final double EPSILON = 1.0E-6;
    private long startTime;
    private boolean running;
    private double durationMs;
    private double startValue;
    private double targetValue;
    private double currentValue;
    private double lastValue;
    private EasingFunction easing = EasingFunctions.linear;
    private boolean reversed = false;
    private Runnable onComplete;

    public AnimationTimeline animate(double target, double durationSec) {
        return animate(target, durationSec, EasingFunctions.linear, false);
    }

    public AnimationTimeline animate(double target, double durationSec, EasingFunction easingFunc) {
        return animate(target, durationSec, easingFunc, false);
    }

    public AnimationTimeline animate(double target, double durationSec, boolean ignoreSameTarget) {
        return animate(target, durationSec, EasingFunctions.linear, ignoreSameTarget);
    }

    public AnimationTimeline animate(double target, double durationSec, EasingFunction easingFunc, boolean ignoreSameTarget) {
        if (isAtTarget(target)) {
            return this;
        }

        if (!checkAlreadyTargeting(ignoreSameTarget, target)) {
            this.easing = easingFunc;
            this.durationMs = durationSec * 1000.0;
            this.startTime = System.currentTimeMillis();
            this.startValue = this.currentValue;
            this.targetValue = target;
            this.running = true;
        }

        return this;
    }

    public boolean update() {
        this.lastValue = this.currentValue;
        if (!this.running) {
            return false;
        }

        boolean active = !isFinished();
        if (active) {
            this.currentValue = interpolate(this.startValue, this.targetValue, this.easing.ease(getProgress()));
        } else {
            this.durationMs = 0;
            this.running = false;
            this.currentValue = this.targetValue;
            if (this.onComplete != null) {
                this.onComplete.run();
                this.onComplete = null;
            }
        }

        return active;
    }

    public boolean isRunning() {
        return this.running;
    }

    public boolean isFinished() {
        return !this.running || getProgress() >= 1.0;
    }

    public double getProgress() {
        if (this.running && this.durationMs > 0.0) {
            return (System.currentTimeMillis() - this.startTime) / this.durationMs;
        }
        return 1.0;
    }

    public boolean checkAlreadyTargeting(boolean ignoreSame, double target) {
        return ignoreSame && (equalsEpsilon(target, this.targetValue) || equalsEpsilon(target, this.currentValue));
    }

    public double interpolate(double start, double target, double factor) {
        return start + (target - start) * factor;
    }

    public float getValue() {
        return (float) this.currentValue;
    }

    public double getDoubleValue() {
        return this.currentValue;
    }

    public float getLastValue() {
        return (float) this.lastValue;
    }

    public void setValue(double value) {
        this.startValue = value;
        this.targetValue = value;
        this.currentValue = value;
        this.lastValue = value;
        this.running = false;
        this.durationMs = 0;
    }

    private boolean isAtTarget(double target) {
        return this.running ? equalsEpsilon(target, this.targetValue) : equalsEpsilon(target, this.currentValue);
    }

    private boolean equalsEpsilon(double a, double b) {
        return Math.abs(a - b) <= EPSILON;
    }

    public long getStartTime() {
        return startTime;
    }

    public double getDurationMs() {
        return durationMs;
    }

    public double getStartValue() {
        return startValue;
    }

    public double getTargetValue() {
        return targetValue;
    }

    public EasingFunction getEasing() {
        return easing;
    }

    public void setEasing(EasingFunction easing) {
        this.easing = easing;
    }

    public void setOnComplete(Runnable onComplete) {
        this.onComplete = onComplete;
    }
}
