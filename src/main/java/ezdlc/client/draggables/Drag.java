package ezdlc.client.draggables;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import ezdlc.Initialization;
import ezdlc.modules.impl.render.HUD;
import ezdlc.util.ColorUtil;
import ezdlc.util.animations.SweepAnim;
import ezdlc.util.config.impl.drag.DragConfig;
import ezdlc.util.render.Render2D;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class Drag {

    private static final float OUTLINE_OFFSET = 3.0f;
    private static final float OUTLINE_THICKNESS = 1.0f;
    private static final int OUTLINE_COLOR = ColorUtil.rgba(255, 255, 255, 255);
    private static final int SNAP_THRESHOLD = 4;
    private static final int GUIDE_COLOR = ColorUtil.rgba(120, 200, 255, 180);

    private static final Set<String> EXCLUDED_ELEMENTS = Set.of("Watermark");

    private static HudElement draggingElement;
    private static int startX, startY;
    private static Float snapGuideX;
    private static Float snapGuideY;
    private static Float lastGuideX;
    private static Float lastGuideY;
    private static float guideAlphaX;
    private static float guideAlphaY;
    private static long lastGuideTime = System.currentTimeMillis();
    private static final Map<HudElement, SweepAnim> sweepAnimations = new HashMap<>();
    private static final Map<HudElement, Boolean> wasHovered = new HashMap<>();

    public static void onDraw(DrawContext context, int mouseX, int mouseY, float delta, boolean isChatScreen) {
        HudManager hudManager = getHudManager();
        if (hudManager == null) return;

        if (!isChatScreen) {
            if (draggingElement != null) {
                DragConfig.getInstance().save();
                draggingElement = null;
            }
            sweepAnimations.clear();
            wasHovered.clear();
        }

        if (isChatScreen) {
            var window = MinecraftClient.getInstance().getWindow();
            float fixedW = Render2D.getFixedScaledWidth();
            float fixedH = Render2D.getFixedScaledHeight();
            if (window != null && window.getScaledWidth() > 0 && window.getScaledHeight() > 0 && fixedW > 0 && fixedH > 0) {
                mouseX = Math.round(mouseX * (fixedW / window.getScaledWidth()));
                mouseY = Math.round(mouseY * (fixedH / window.getScaledHeight()));
            }
        }

        snapGuideX = null;
        snapGuideY = null;

        if (isChatScreen && draggingElement != null) {
            int screenW = (int) Render2D.getFixedScaledWidth();
            int screenH = (int) Render2D.getFixedScaledHeight();
            int elW = draggingElement.getWidth();
            int elH = draggingElement.getHeight();
            int newY = Math.max(0, Math.min(mouseY - startY, Math.max(0, screenH - elH)));
            int newX;

            if (draggingElement.getName().equals("Notifications")) {
                newX = Math.max(0, (screenW - elW) / 2);
            } else {
                newX = Math.max(0, Math.min(mouseX - startX, Math.max(0, screenW - elW)));
                int bestDx = SNAP_THRESHOLD + 1;
                int snappedX = newX;
                float bestGuideX = 0f;

                float centerScreenX = screenW / 2.0f;
                int dxCenter = Math.round(centerScreenX - (newX + elW / 2.0f));
                if (Math.abs(dxCenter) < bestDx) {
                    bestDx = Math.abs(dxCenter);
                    snappedX = newX + dxCenter;
                    bestGuideX = centerScreenX;
                }

                for (HudElement other : hudManager.getEnabledElements()) {
                    if (other == draggingElement || !other.visible() || EXCLUDED_ELEMENTS.contains(other.getName())) {
                        continue;
                    }
                    float[] targets = {
                            other.getX(),
                            other.getX() + other.getWidth(),
                            other.getX() + other.getWidth() / 2.0f
                    };
                    float[] sources = {
                            newX,
                            newX + elW,
                            newX + elW / 2.0f
                    };
                    for (float target : targets) {
                        for (float source : sources) {
                            int d = Math.round(target - source);
                            if (Math.abs(d) < bestDx) {
                                bestDx = Math.abs(d);
                                snappedX = newX + d;
                                bestGuideX = target;
                            }
                        }
                    }
                }

                if (bestDx <= SNAP_THRESHOLD) {
                    newX = Math.max(0, Math.min(snappedX, Math.max(0, screenW - elW)));
                    snapGuideX = bestGuideX;
                }
            }

            int bestDy = SNAP_THRESHOLD + 1;
            int snappedY = newY;
            float bestGuideY = 0f;

            float centerScreenY = screenH / 2.0f;
            int dyCenter = Math.round(centerScreenY - (newY + elH / 2.0f));
            if (Math.abs(dyCenter) < bestDy) {
                bestDy = Math.abs(dyCenter);
                snappedY = newY + dyCenter;
                bestGuideY = centerScreenY;
            }

            for (HudElement other : hudManager.getEnabledElements()) {
                if (other == draggingElement || !other.visible() || EXCLUDED_ELEMENTS.contains(other.getName())) {
                    continue;
                }
                float[] targets = {
                        other.getY(),
                        other.getY() + other.getHeight(),
                        other.getY() + other.getHeight() / 2.0f
                };
                float[] sources = {
                        newY,
                        newY + elH,
                        newY + elH / 2.0f
                };
                for (float target : targets) {
                    for (float source : sources) {
                        int d = Math.round(target - source);
                        if (Math.abs(d) < bestDy) {
                            bestDy = Math.abs(d);
                            snappedY = newY + d;
                            bestGuideY = target;
                        }
                    }
                }
            }

            if (bestDy <= SNAP_THRESHOLD) {
                newY = Math.max(0, Math.min(snappedY, Math.max(0, screenH - elH)));
                snapGuideY = bestGuideY;
            }

            draggingElement.setX(newX);
            draggingElement.setY(newY);
        }

        hudManager.render(context, delta, mouseX, mouseY);

        if (isChatScreen) {
            long now = System.currentTimeMillis();
            float dt = Math.min(0.05F, Math.max(0.001F, (now - lastGuideTime) / 1000.0F));
            lastGuideTime = now;

            boolean hasX = draggingElement != null && snapGuideX != null;
            boolean hasY = draggingElement != null && snapGuideY != null;
            if (hasX) lastGuideX = snapGuideX;
            if (hasY) lastGuideY = snapGuideY;

            guideAlphaX += ((hasX ? 1.0F : 0.0F) - guideAlphaX) * Math.min(1.0F, 18.0F * dt);
            guideAlphaY += ((hasY ? 1.0F : 0.0F) - guideAlphaY) * Math.min(1.0F, 18.0F * dt);

            float screenW = Render2D.getFixedScaledWidth();
            float screenH = Render2D.getFixedScaledHeight();

            if (guideAlphaX > 0.01F && lastGuideX != null) {
                int edge = ColorUtil.rgba(140, 210, 255, 0);
                int mid = ColorUtil.rgba(140, 210, 255, Math.round(170.0F * guideAlphaX));
                Render2D.gradientRect9(lastGuideX - 0.3F, 0.0F, 0.6F, screenH,
                        edge, edge, edge,
                        mid, mid, mid,
                        edge, edge, edge,
                        0.0F);
                if (draggingElement != null) {
                    int dot = ColorUtil.rgba(210, 240, 255, Math.round(220.0F * guideAlphaX));
                    Render2D.rect(lastGuideX - 1.5F, draggingElement.getY() - 3.0F, 3.0F, 0.8F, dot, 0.4F);
                    Render2D.rect(lastGuideX - 1.5F, draggingElement.getY() + draggingElement.getHeight() + 2.2F, 3.0F, 0.8F, dot, 0.4F);
                }
            }
            if (guideAlphaY > 0.01F && lastGuideY != null) {
                int edge = ColorUtil.rgba(140, 210, 255, 0);
                int mid = ColorUtil.rgba(140, 210, 255, Math.round(170.0F * guideAlphaY));
                Render2D.gradientRect9(0.0F, lastGuideY - 0.3F, screenW, 0.6F,
                        edge, mid, edge,
                        edge, mid, edge,
                        edge, mid, edge,
                        0.0F);
                if (draggingElement != null) {
                    int dot = ColorUtil.rgba(210, 240, 255, Math.round(220.0F * guideAlphaY));
                    Render2D.rect(draggingElement.getX() - 3.0F, lastGuideY - 1.5F, 0.8F, 3.0F, dot, 0.4F);
                    Render2D.rect(draggingElement.getX() + draggingElement.getWidth() + 2.2F, lastGuideY - 1.5F, 0.8F, 3.0F, dot, 0.4F);
                }
            }

            for (HudElement element : hudManager.getEnabledElements()) {
                if (!element.visible()) {
                    sweepAnimations.remove(element);
                    wasHovered.remove(element);
                    continue;
                }

                if (EXCLUDED_ELEMENTS.contains(element.getName())) {
                    continue;
                }

                boolean isHovered = isHovered(element, mouseX, mouseY);
                boolean previouslyHovered = wasHovered.getOrDefault(element, false);

                float rounding = element.getRoundingRadius();
                float offset = OUTLINE_OFFSET;
                float outlineX = element.getX() - offset;
                float outlineY = element.getY() - offset;
                float outlineWidth = element.getWidth() + offset * 2;
                float outlineHeight = element.getHeight() + offset * 2;
                float outlineRounding = Math.max(0, rounding + offset);

                SweepAnim anim = sweepAnimations.computeIfAbsent(element, e -> new SweepAnim(0.05f));

                if (isHovered && !previouslyHovered) {
                    anim.start();
                } else if (!isHovered && previouslyHovered) {
                    anim.reset();
                }

                wasHovered.put(element, isHovered);

                anim.update();
                float progress = anim.getProgress();

                if (isHovered || anim.isActive()) {
                    float baseAlpha = 0.3f;
                    Render2D.glowOutline(outlineX, outlineY, outlineWidth, outlineHeight,
                            OUTLINE_THICKNESS, OUTLINE_COLOR, outlineRounding, progress, baseAlpha);
                }

                if (!isHovered && anim.isCompleted()) {
                    sweepAnimations.remove(element);
                    wasHovered.remove(element);
                }
            }
        }
    }

    public static void onMouseClick(Click click) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!(mc.currentScreen instanceof ChatScreen)) return;

        if (click.button() == 0) {
            HudManager hudManager = getHudManager();
            if (hudManager == null) return;

            double mouseX = click.x();
            double mouseY = click.y();
            var window = mc.getWindow();
            float fixedW = Render2D.getFixedScaledWidth();
            float fixedH = Render2D.getFixedScaledHeight();
            if (window != null && window.getScaledWidth() > 0 && window.getScaledHeight() > 0 && fixedW > 0 && fixedH > 0) {
                mouseX *= (fixedW / window.getScaledWidth());
                mouseY *= (fixedH / window.getScaledHeight());
            }

            HudElement element = hudManager.getElementAt(mouseX, mouseY);
            if (element != null && !EXCLUDED_ELEMENTS.contains(element.getName())) {
                if (element instanceof AbstractHudElement abstractElement && abstractElement.isDraggable()) {
                    draggingElement = element;
                    startX = (int) mouseX - element.getX();
                    startY = (int) mouseY - element.getY();
                }
            }
        }
    }

    public static void onMouseRelease(Click click) {
        if (click.button() == 0 && draggingElement != null) {
            DragConfig.getInstance().save();
            draggingElement = null;
        }
    }

    public static void resetDragging() {
        if (draggingElement != null) {
            DragConfig.getInstance().save();
            draggingElement = null;
        }
        sweepAnimations.clear();
        wasHovered.clear();
    }

    public static boolean isDragging() {
        return draggingElement != null;
    }

    private static boolean isHovered(HudElement element, double mouseX, double mouseY) {
        int x = element.getX();
        int y = element.getY();
        int width = element.getWidth();
        int height = element.getHeight();
        return mouseX >= x && mouseX <= x + width &&
                mouseY >= y && mouseY <= y + height;
    }

    private static HudManager getHudManager() {
        if (Initialization.getInstance() == null) return null;
        if (Initialization.getInstance().getManager() == null) return null;
        return Initialization.getInstance().getManager().getHudManager();
    }

    public static void tick() {
        HudManager hudManager = getHudManager();
        if (hudManager != null) {
            hudManager.tick();
        }
    }
}