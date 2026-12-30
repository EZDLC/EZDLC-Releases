package ezdlc.screens.hud;

import ezdlc.Initialization;
import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.modules.impl.misc.Streamproof;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.screens.clickgui.ScissorStackUtils;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.util.animations.Direction;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class StreamproofStatusHud extends AbstractHudElement {

    private static final int COLOR_GREEN = 0xFF4ADE80;
    private static final int COLOR_YELLOW = 0xFFFACC15;
    private static final int COLOR_RED = 0xFFEF4444;

    private static final float PADDING_X = 6.0f;
    private static final float DOT_SIZE = 4.5f;
    private static final float DOT_GAP = 4.5f;
    private static final float HEADER_H = 15.0f;
    private static final float ROW_H = 11.0f;
    private static final float LIST_GAP = 2.0f;
    private static final float LIST_PAD_Y = 3.5f;

    private static final Set<String> RED_MODULES = Set.of(
            "firehands",
            "glowhands",
            "shaderhands",
            "wallthickness",
            "fullbright",
            "rain",
            "skyshader",
            "customfog",
            "saturation",
            "aspectratio",
            "freecam",
            "freelook"
    );

    private static final Set<String> YELLOW_MODULES = Set.of(
            "killinsults",
            "trashtalk",
            "deathexcuse",
            "toxicbot",
            "viewmodel",
            "particles",
            "ambience",
            "discordrpc"
    );

    private static final class AnimatedModuleRow {
        final String name;
        boolean critical;
        boolean active;
        float progress;

        AnimatedModuleRow(String name, boolean critical) {
            this.name = name;
            this.critical = critical;
            this.active = true;
            this.progress = 0.0f;
        }
    }

    private final Map<String, AnimatedModuleRow> moduleRows = new LinkedHashMap<>();
    private float animatedWidth = 72.0f;
    private float animatedListHeight = 0.0f;
    private float expandProgress = 0.0f;
    private float dotBlendR = 74.0f;
    private float dotBlendG = 222.0f;
    private float dotBlendB = 128.0f;
    private long lastFrameNs = 0L;

    public StreamproofStatusHud() {
        super("StreamProof", 12, 150, 72, (int) HEADER_H, true);
        scaleAnimation.setMs(260);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        Streamproof streamproof = Streamproof.getInstance();
        boolean active = streamproof != null && streamproof.isState();
        return active || !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        Streamproof streamproof = Streamproof.getInstance();
        boolean active = streamproof != null && streamproof.isState();
        if (active) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float scaleOut = scaleAnimation.getOutput().floatValue();
        float alpha = alphaInt / 255.0f;

        long nowNs = System.nanoTime();
        float dt = lastFrameNs > 0L
                ? (float) Math.min(0.05, Math.max(0.001, (nowNs - lastFrameNs) / 1_000_000_000.0))
                : 0.016f;
        lastFrameNs = nowNs;

        collectFlaggedModules();

        boolean hasRed = false;
        boolean hasYellow = false;
        int activeCount = 0;

        float animSpeed = 1.0f - (float) Math.exp(-11.0 * dt);
        float expandSpeed = 1.0f - (float) Math.exp(-10.0 * dt);
        Iterator<Map.Entry<String, AnimatedModuleRow>> it = moduleRows.entrySet().iterator();
        while (it.hasNext()) {
            AnimatedModuleRow row = it.next().getValue();
            float target = row.active ? 1.0f : 0.0f;
            row.progress += (target - row.progress) * animSpeed;
            if (Math.abs(target - row.progress) < 0.004f) {
                row.progress = target;
            }
            if (!row.active && row.progress <= 0.004f) {
                it.remove();
                continue;
            }
            if (row.active) {
                activeCount++;
                if (row.critical) {
                    hasRed = true;
                } else {
                    hasYellow = true;
                }
            }
        }

        int targetDotColor = hasRed ? COLOR_RED : (hasYellow ? COLOR_YELLOW : COLOR_GREEN);
        float colorBlend = 1.0f - (float) Math.exp(-10.0 * dt);
        dotBlendR += (((targetDotColor >> 16) & 0xFF) - dotBlendR) * colorBlend;
        dotBlendG += (((targetDotColor >> 8) & 0xFF) - dotBlendG) * colorBlend;
        dotBlendB += ((targetDotColor & 0xFF) - dotBlendB) * colorBlend;
        int dotColor = (0xFF << 24)
                | (Math.round(dotBlendR) << 16)
                | (Math.round(dotBlendG) << 8)
                | Math.round(dotBlendB);

        String headerText = activeCount == 0
                ? "StreamProof"
                : "StreamProof: Disable " + activeCount + (activeCount == 1 ? " module" : " modules");

        float textWidth = Fonts.INTER_SEMIBOLD.getWidth(headerText, HudStyle.TEXT_SIZE);
        float targetWidth = PADDING_X * 2.0f + DOT_SIZE + DOT_GAP + textWidth;

        boolean menuOpen = isChat(mc.currentScreen) || mc.currentScreen instanceof ClickGui;
        float targetExpand = (menuOpen && activeCount > 0) ? 1.0f : 0.0f;
        expandProgress += (targetExpand - expandProgress) * expandSpeed;
        if (Math.abs(targetExpand - expandProgress) < 0.003f) {
            expandProgress = targetExpand;
        }

        if (expandProgress > 0.01f) {
            for (AnimatedModuleRow row : moduleRows.values()) {
                if (!row.active && row.progress < 0.25f) {
                    continue;
                }
                float rowW = PADDING_X * 2.0f + 3.5f + 4.0f + Fonts.INTER_MEDIUM.getWidth(row.name, 5.6f);
                if (rowW > targetWidth) {
                    targetWidth = rowW;
                }
            }
        }

        float widthBlend = 1.0f - (float) Math.exp(-13.0 * dt);
        animatedWidth += (targetWidth - animatedWidth) * widthBlend;

        float rowsHeight = 0.0f;
        for (AnimatedModuleRow row : moduleRows.values()) {
            float slot = smoothstep(clamp01(row.progress / 0.85f));
            rowsHeight += ROW_H * slot;
        }
        float targetListHeight = (menuOpen && !moduleRows.isEmpty())
                ? (LIST_PAD_Y * 2.0f + rowsHeight) * expandProgress
                : 0.0f;
        animatedListHeight += (targetListHeight - animatedListHeight) * expandSpeed;
        if (Math.abs(targetListHeight - animatedListHeight) < 0.05f) {
            animatedListHeight = targetListHeight;
        }

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(HEADER_H + (animatedListHeight > 0.5f ? LIST_GAP + animatedListHeight : 0.0f)));

        float slideY = (1.0f - scaleOut) * -4.0f;
        float x = getX();
        float y = getY() + slideY;

        HudStyle.drawCapsule(context, x, y, animatedWidth, HEADER_H, alpha, HudStyle.CAPSULE_RADIUS, HudStyle.ROW_BG_ALPHA);

        float dotX = x + PADDING_X;
        float dotY = y + (HEADER_H - DOT_SIZE) * 0.5f;
        Render2D.rect(dotX - 1.0f, dotY - 1.0f, DOT_SIZE + 2.0f, DOT_SIZE + 2.0f,
                ColorMath.withAlpha(dotColor, (int) (75 * alpha)), (DOT_SIZE + 2.0f) * 0.5f);
        Render2D.rect(dotX, dotY, DOT_SIZE, DOT_SIZE,
                ColorMath.withAlpha(dotColor, (int) (255 * alpha)), DOT_SIZE * 0.5f);

        float textX = dotX + DOT_SIZE + DOT_GAP;
        float textY = y + (HEADER_H - HudStyle.TEXT_SIZE) * 0.5f - 0.5f;
        ScissorStackUtils.push(context, x, y, Math.max(0.0f, animatedWidth - PADDING_X * 0.5f), HEADER_H);
        Fonts.INTER_SEMIBOLD.draw(headerText, textX, textY, HudStyle.TEXT_SIZE,
                UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));
        ScissorStackUtils.pop(context);

        if (animatedListHeight > 1.0f && expandProgress > 0.01f) {
            float listY = y + HEADER_H + LIST_GAP;
            float listAlpha = alpha * smoothstep(expandProgress);
            HudStyle.drawPill(context, x, listY, animatedWidth, animatedListHeight, listAlpha, HudStyle.PILL_RADIUS, HudStyle.ROW_BG_ALPHA);

            ScissorStackUtils.push(context, x, listY, animatedWidth, animatedListHeight);
            float rowY = listY + LIST_PAD_Y;
            for (AnimatedModuleRow row : moduleRows.values()) {
                float p = row.progress;
                float slotH = ROW_H * smoothstep(clamp01(p / 0.85f));
                if (slotH <= 0.25f) {
                    continue;
                }
                float textFade = smoothstep(clamp01((p - 0.28f) / 0.72f));
                if (textFade > 0.01f) {
                    float rowAlpha = listAlpha * textFade;
                    float slideX = (1.0f - textFade) * -5.0f;
                    int rowDotColor = row.critical ? COLOR_RED : COLOR_YELLOW;
                    float rDotX = x + PADDING_X + 0.5f + slideX;
                    float rDotY = rowY + (ROW_H - 3.5f) * 0.5f;
                    ScissorStackUtils.push(context, x, rowY, animatedWidth, slotH);
                    Render2D.rect(rDotX, rDotY, 3.5f, 3.5f,
                            ColorMath.withAlpha(rowDotColor, (int) (255 * rowAlpha)), 1.75f);
                    Fonts.INTER_MEDIUM.draw(row.name, rDotX + 7.5f, rowY + (ROW_H - 5.6f) * 0.5f - 0.5f, 5.6f,
                            UiColorUtils.withAlpha(UiColorUtils.getText(), rowAlpha));
                    ScissorStackUtils.pop(context);
                }
                rowY += slotH;
            }
            ScissorStackUtils.pop(context);
        }
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    private static float smoothstep(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private void collectFlaggedModules() {
        for (AnimatedModuleRow row : moduleRows.values()) {
            row.active = false;
        }
        Initialization init = Initialization.getInstance();
        if (init == null || init.getManager() == null || init.getManager().getModuleProvider() == null) {
            return;
        }
        List<AnimatedModuleRow> ordered = new ArrayList<>();
        List<AnimatedModuleRow> yellow = new ArrayList<>();
        for (ModuleStructure module : init.getManager().getModuleProvider().getModuleStructures()) {
            if (module == null || !module.isState()) {
                continue;
            }
            String normalized = module.getName().toLowerCase(Locale.ROOT).replace(" ", "");
            boolean isRed;
            boolean isYellow;
            if (module instanceof NoRender noRender) {
                isRed = noRender.getRemoveSmoke().isValue()
                        || noRender.getAntiFlash().isValue()
                        || noRender.getRemoveScope().isValue()
                        || noRender.getRemoveArms().isValue()
                        || noRender.getNoF5().isValue()
                        || noRender.getRemoveDead().isValue()
                        || noRender.getRemoveFire().isValue();
                isYellow = !isRed && noRender.getRemoveBlood().isValue();
            } else {
                isRed = RED_MODULES.contains(normalized);
                isYellow = !isRed && YELLOW_MODULES.contains(normalized);
            }
            if (!isRed && !isYellow) {
                continue;
            }
            AnimatedModuleRow row = moduleRows.get(normalized);
            if (row == null) {
                row = new AnimatedModuleRow(module.getName(), isRed);
            } else {
                row.critical = isRed;
                row.active = true;
            }
            if (isRed) {
                ordered.add(row);
            } else {
                yellow.add(row);
            }
        }
        ordered.addAll(yellow);

        for (AnimatedModuleRow row : ordered) {
            String key = row.name.toLowerCase(Locale.ROOT).replace(" ", "");
            moduleRows.put(key, row);
        }
    }
}
