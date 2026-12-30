package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import ezdlc.util.render.shader.Scissor;
import net.minecraft.client.gui.DrawContext;

public final class ScissorStackUtils {

    private ScissorStackUtils() {}

    public static boolean push(DrawContext context, float x, float y, float width, float height) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(width) || !Float.isFinite(height)) {
            return false;
        }
        if (width <= 0.0F || height <= 0.0F) {
            return false;
        }
        Scissor.enable(x, y, width, height, Render2D.getFixedGuiScale());
        if (context != null) {
            float comp = Render2D.getScaleMultiplier();
            int x1 = (int) Math.floor(x * comp);
            int y1 = (int) Math.floor(y * comp);
            int x2 = (int) Math.ceil((x + width) * comp);
            int y2 = (int) Math.ceil((y + height) * comp);
            context.enableScissor(x1, y1, x2, y2);
        }
        return true;
    }

    public static void pop(DrawContext context) {
        Scissor.disable();
        if (context != null) {
            context.disableScissor();
        }
    }

    public static void clear(DrawContext context) {
        Scissor.reset();
    }
}
