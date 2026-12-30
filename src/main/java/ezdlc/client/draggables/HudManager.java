package ezdlc.client.draggables;

import ezdlc.Initialization;
import ezdlc.events.impl.PacketEvent;
import ezdlc.modules.impl.misc.Streamproof;
import ezdlc.modules.impl.render.FlashTimer;
import ezdlc.modules.impl.render.HUD;
import ezdlc.modules.impl.render.RadarHack;
import ezdlc.screens.hud.*;
import ezdlc.util.config.impl.drag.DragConfig;
import ezdlc.util.render.shader.HudGlassRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

public class HudManager {

    private final List<HudElement> elements = new ArrayList<>();
    private boolean initialized = false;
    @Getter
    @Setter
    private int lastScaledWidth = -1;
    @Getter
    @Setter
    private int lastScaledHeight = -1;

    public HudManager() {
    }

    public void initElements() {
        if (initialized) return;

        register(new BombInfo());
        register(new DebugInfo());
        register(new FlashTimerHud());
        register(new GunInfo());
        register(new HotKeys());
        register(new Info());
        register(new KillStreak());
        register(new MusicPlayer());
        register(new Notifications());
        register(new RadarHud());
        register(new StaffList());
        register(new StreamproofStatusHud());
        register(new TickBaseHud());
        register(new Watermark());

        initialized = true;

        DragConfig.getInstance().load();
    }

    public void register(HudElement element) {
        elements.add(element);
    }

    public void onPacket(PacketEvent e) {
        for (HudElement element : elements) {
            element.onPacket(e);
        }
    }

    public void render(DrawContext context, float tickDelta, int mouseX, int mouseY) {
        renderElements(context, tickDelta, mouseX, mouseY);
    }

    public void rescaleElements(int prevWidth, int prevHeight, int newWidth, int newHeight) {
        if (prevWidth <= 0 || prevHeight <= 0 || newWidth <= 0 || newHeight <= 0) {
            return;
        }
        float scaleX = (float) newWidth / (float) prevWidth;
        float scaleY = (float) newHeight / (float) prevHeight;
        for (HudElement element : elements) {
            if (element.getName().equals("Watermark") || element.getName().equals("Notifications")) continue;
            int newX = Math.round(element.getX() * scaleX);
            int newY = Math.round(element.getY() * scaleY);
            int maxX = Math.max(0, newWidth - element.getWidth());
            int maxY = Math.max(0, newHeight - element.getHeight());
            element.setX(Math.max(0, Math.min(newX, maxX)));
            element.setY(Math.max(0, Math.min(newY, maxY)));
        }
        lastScaledWidth = newWidth;
        lastScaledHeight = newHeight;
    }

    public void setLastFixedSize(int width, int height) {
        this.lastScaledWidth = width;
        this.lastScaledHeight = height;
    }

    public void renderElements(DrawContext context, float tickDelta, int mouseX, int mouseY) {
        int currentScaledWidth = ezdlc.util.render.Render2D.getFixedScaledWidth();
        int currentScaledHeight = ezdlc.util.render.Render2D.getFixedScaledHeight();
        if (currentScaledWidth > 0 && currentScaledHeight > 0) {
            if (lastScaledWidth > 0 && lastScaledHeight > 0) {
                if (currentScaledWidth != lastScaledWidth || currentScaledHeight != lastScaledHeight) {
                    rescaleElements(lastScaledWidth, lastScaledHeight, currentScaledWidth, currentScaledHeight);
                }
            } else {
                lastScaledWidth = currentScaledWidth;
                lastScaledHeight = currentScaledHeight;
            }
        }

        for (HudElement element : elements) {
            if (isElementEnabled(element)) {
                boolean hovered = mouseX >= element.getX() && mouseX <= element.getX() + element.getWidth() &&
                        mouseY >= element.getY() && mouseY <= element.getY() + element.getHeight();

                if (element instanceof AbstractHudElement) {
                    ((AbstractHudElement) element).setHovered(hovered);
                }

                element.render(context, tickDelta);
            }
        }
    }

    public void beginGlassCapture() {}

    public void endGlassCapture() {}

    public void tick() {
        for (HudElement element : elements) {
            if (isElementEnabled(element)) {
                element.tick();
            }
        }
    }

    private boolean isElementEnabled(HudElement element) {
        if (element instanceof RadarHud) {
            RadarHack radar = RadarHack.getInstance();
            return radar != null && radar.isState();
        }
        if (element instanceof FlashTimerHud) {
            FlashTimer flashTimer = FlashTimer.getInstance();
            return flashTimer != null && flashTimer.isState();
        }
        if (element instanceof StreamproofStatusHud) {
            Streamproof streamproof = Streamproof.getInstance();
            return (streamproof != null && streamproof.isState()) || element.visible();
        }

        HUD hud = HUD.getInstance();
        if (hud == null || !hud.isState()) return false;

        String name = element.getName();
        return hud.interfaceSettings.isSelected(name);
    }

    public HudElement getElementAt(double mouseX, double mouseY) {
        for (int i = elements.size() - 1; i >= 0; i--) {
            HudElement element = elements.get(i);
            if (isElementEnabled(element) && element.visible()) {
                if (mouseX >= element.getX() && mouseX <= element.getX() + element.getWidth() &&
                        mouseY >= element.getY() && mouseY <= element.getY() + element.getHeight()) {
                    return element;
                }
            }
        }
        return null;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (HudElement element : elements) {
            if (isElementEnabled(element)) {
                if (element.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void saveConfig() {
        DragConfig.getInstance().save();
    }

    public void loadConfig() {
        DragConfig.getInstance().load();
    }

    public List<HudElement> getElements() {
        return elements;
    }

    public List<HudElement> getEnabledElements() {
        List<HudElement> enabled = new ArrayList<>();
        for (HudElement element : elements) {
            if (isElementEnabled(element)) {
                enabled.add(element);
            }
        }
        return enabled;
    }

    public boolean isInitialized() {
        return initialized;
    }
}