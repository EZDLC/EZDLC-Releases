package ezdlc.util.input;

public final class MouseCompat {

    private MouseCompat() {
    }

    public static int legacyButton(int sdlButton) {
        return switch (sdlButton) {
            case 1 -> 0;
            case 2 -> 2;
            case 3 -> 1;
            default -> sdlButton - 1;
        };
    }

    public static boolean isLeft(int sdlButton) {
        return sdlButton == 1;
    }

    public static boolean isRight(int sdlButton) {
        return sdlButton == 3;
    }

    public static boolean isMiddle(int sdlButton) {
        return sdlButton == 2;
    }
}
