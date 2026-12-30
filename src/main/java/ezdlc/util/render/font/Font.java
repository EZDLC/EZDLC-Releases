package ezdlc.util.render.font;

import ezdlc.Initialization;

public class Font {
    private final String name;

    public Font(String name) {
        this.name = name;
    }

    public void draw(String text, float x, float y, float size, int color) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawText(name, text, x, y, size, color);
    }

    public void drawUnsnapped(String text, float x, float y, float size, int color) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawTextUnsnapped(name, text, x, y, size, color);
    }

    public float snap(float coord, float size) {
        return Initialization.getInstance().getManager().getRenderCore().getFontRenderer().snapCoord(name, coord, size);
    }

    public void draw(String text, float x, float y, float size, int color, float rotation) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawText(name, text, x, y, size, color, rotation);
    }

    public void drawRaw(String text, float x, float y, float size, int color) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawTextRaw(name, text, x, y, size, color);
    }

    public void drawRaw(String text, float x, float y, float size, int color, float rotation) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawTextRaw(name, text, x, y, size, color, rotation);
    }

    public void drawCentered(String text, float x, float y, float size, int color) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawCenteredText(name, text, x, y, size, color);
    }

    public void drawCenteredRaw(String text, float x, float y, float size, int color) {
        Initialization.getInstance().getManager().getRenderCore().getFontRenderer().drawCenteredTextRaw(name, text, x, y, size, color);
    }

    public float getWidth(String text, float size) {
        return Initialization.getInstance().getManager().getRenderCore().getFontRenderer().getTextWidth(name, text, size);
    }

    public float getWidthRaw(String text, float size) {
        return Initialization.getInstance().getManager().getRenderCore().getFontRenderer().getTextWidthRaw(name, text, size);
    }

    public float getHeight(float size) {
        return Initialization.getInstance().getManager().getRenderCore().getFontRenderer().getLineHeight(name, size);
    }

    public String getName() {
        return name;
    }
}