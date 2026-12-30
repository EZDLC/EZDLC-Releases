package ezdlc.screens.clickgui;

public final class EasingFunctions {

    public static final double BACK_S = 1.70158;
    public static final double BACK_S2 = 2.5949095;
    public static final double BACK_S3 = 2.70158;

    public static final EasingFunction linear = value -> value;
    public static final EasingFunction quadIn = powerIn(2);
    public static final EasingFunction quadOut = powerOut(2);
    public static final EasingFunction quadInOut = powerInOut(2.0);
    public static final EasingFunction cubicIn = powerIn(3);
    public static final EasingFunction cubicOut = powerOut(3);
    public static final EasingFunction cubicInOut = powerInOut(3.0);
    public static final EasingFunction quartIn = powerIn(4);
    public static final EasingFunction quartOut = powerOut(4);
    public static final EasingFunction quartInOut = powerInOut(4.0);
    public static final EasingFunction quintIn = powerIn(5);
    public static final EasingFunction quintOut = powerOut(5);
    public static final EasingFunction quintInOut = powerInOut(5.0);

    public static final EasingFunction sineIn = value -> 1.0 - Math.cos(value * Math.PI / 2.0);
    public static final EasingFunction sineOut = value -> Math.sin(value * Math.PI / 2.0);
    public static final EasingFunction sineInOut = value -> -(Math.cos(Math.PI * value) - 1.0) / 2.0;

    public static final EasingFunction circIn = value -> 1.0 - Math.sqrt(1.0 - Math.pow(value, 2.0));
    public static final EasingFunction circOut = value -> Math.sqrt(1.0 - Math.pow(value - 1.0, 2.0));
    public static final EasingFunction circInOut = value -> value < 0.5
            ? (1.0 - Math.sqrt(1.0 - Math.pow(2.0 * value, 2.0))) / 2.0
            : (Math.sqrt(1.0 - Math.pow(-2.0 * value + 2.0, 2.0)) + 1.0) / 2.0;

    public static final EasingFunction elasticIn = value -> value != 0.0 && value != 1.0
            ? Math.pow(-2.0, 10.0 * value - 10.0) * Math.sin((value * 10.0 - 10.75) * (Math.PI * 2.0 / 3.0))
            : value;
    public static final EasingFunction elasticOut = value -> value != 0.0 && value != 1.0
            ? Math.pow(2.0, -10.0 * value) * Math.sin((value * 10.0 - 0.75) * (Math.PI * 2.0 / 3.0)) + 1.0
            : value;
    public static final EasingFunction elasticInOut = value -> {
        if (value != 0.0 && value != 1.0) {
            return value < 0.5
                    ? -(Math.pow(2.0, 20.0 * value - 10.0) * Math.sin((20.0 * value - 11.125) * (Math.PI * 4.0 / 9.0))) / 2.0
                    : Math.pow(2.0, -20.0 * value + 10.0) * Math.sin((20.0 * value - 11.125) * (Math.PI * 4.0 / 9.0)) / 2.0 + 1.0;
        }
        return value;
    };

    public static final EasingFunction expoIn = value -> value != 0.0 ? Math.pow(2.0, 10.0 * value - 10.0) : value;
    public static final EasingFunction expoOut = value -> value != 1.0 ? 1.0 - Math.pow(2.0, -10.0 * value) : value;
    public static final EasingFunction expoInOut = value -> {
        if (value != 0.0 && value != 1.0) {
            return value < 0.5 ? Math.pow(2.0, 20.0 * value - 10.0) / 2.0 : (2.0 - Math.pow(2.0, -20.0 * value + 10.0)) / 2.0;
        }
        return value;
    };

    public static final EasingFunction backIn = value -> BACK_S3 * Math.pow(value, 3.0) - BACK_S * Math.pow(value, 2.0);
    public static final EasingFunction backOut = value -> 1.0 + BACK_S3 * Math.pow(value - 1.0, 3.0) + BACK_S * Math.pow(value - 1.0, 2.0);
    public static final EasingFunction backInOut = value -> value < 0.5
            ? Math.pow(2.0 * value, 2.0) * (7.189819 * value - BACK_S2) / 2.0
            : (Math.pow(2.0 * value - 2.0, 2.0) * (3.5949095 * (value * 2.0 - 2.0) + BACK_S2) + 2.0) / 2.0;

    public static final EasingFunction bounceOut = value -> {
        double n1 = 7.5625;
        double d1 = 2.75;
        if (value < 1.0 / d1) {
            return n1 * Math.pow(value, 2.0);
        } else if (value < 2.0 / d1) {
            return n1 * Math.pow(value - 1.5 / d1, 2.0) + 0.75;
        } else if (value < 2.5 / d1) {
            return n1 * Math.pow(value - 2.25 / d1, 2.0) + 0.9375;
        } else {
            return n1 * Math.pow(value - 2.625 / d1, 2.0) + 0.984375;
        }
    };
    public static final EasingFunction bounceIn = value -> 1.0 - bounceOut.ease(1.0 - value);
    public static final EasingFunction bounceInOut = value -> value < 0.5
            ? (1.0 - bounceOut.ease(1.0 - 2.0 * value)) / 2.0
            : (1.0 + bounceOut.ease(2.0 * value - 1.0)) / 2.0;

    public static EasingFunction powerIn(double power) {
        return value -> Math.pow(value, power);
    }

    public static EasingFunction powerIn(int power) {
        return powerIn((double) power);
    }

    public static EasingFunction powerOut(double power) {
        return value -> 1.0 - Math.pow(1.0 - value, power);
    }

    public static EasingFunction powerOut(int power) {
        return powerOut((double) power);
    }

    public static EasingFunction powerInOut(double power) {
        return value -> value < 0.5 ? Math.pow(2.0, power - 1.0) * Math.pow(value, power) : 1.0 - Math.pow(-2.0 * value + 2.0, power) / 2.0;
    }

    private EasingFunctions() {}
}
