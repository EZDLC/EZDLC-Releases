package ezdlc.screens.neuro;

import ezdlc.IMinecraft;
import ezdlc.countermine.combat.ml.AimDatasetStore;
import ezdlc.countermine.combat.ml.NeuralModel;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.CornerRadius;
import ezdlc.screens.clickgui.GuiRenderUtils;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class NeuroVisualizerScreen extends Screen implements IMinecraft {
    private static final float WINDOW_W = 532.0F;
    private static final float WINDOW_H = 336.0F;
    private static final float HEADER_H = 26.0F;
    private static final float PAD = 10.0F;
    private static final float CANVAS_W = 294.0F;
    private static final float CANVAS_H = 232.0F;
    private static final float RIGHT_W = WINDOW_W - PAD * 3.0F - CANVAS_W;

    private enum SimMode {
        FLICK,
        STRAFE,
        TURN
    }

    private static final float FLICK_YAW_RANGE = 42.0F;
    private static final float TURN_YAW_RANGE = 175.0F;
    private static final float VIEW_PITCH_RANGE = 26.0F;
    private static final long TICK_INTERVAL_MS = 50L;

    private record TrailPoint(float yaw, float pitch, float speed) {
    }

    private float winX;
    private float winY;
    private boolean posInit;
    private boolean draggingWin;
    private float dragOffX;
    private float dragOffY;

    private boolean draggingVariance;
    private boolean draggingSpeed;

    private float variance = 1.0F;
    private float speedScale = 1.0F;
    private SimMode simMode = SimMode.FLICK;
    private boolean autoPlay = true;

    private NeuralModel boundModel;
    private NeuralModel.State state;
    private NeuralModel.InspectResult lastInspect;

    private float aimYaw;
    private float aimPitch;
    private float prevAimYaw;
    private float prevAimPitch;
    private float startYaw;
    private float startPitch;
    private float targetYaw;
    private float targetPitch;
    private float prevTargetYaw;
    private float prevTargetPitch;
    private float targetDist = 13.0F;
    private float targetVelYaw;
    private int strafeTicksLeft;
    private int strafePauseTicks;
    private int strafeDir = 1;

    private float prevDYaw;
    private float prevDPitch;
    private float prevPrevDYaw;
    private float prevPrevDPitch;
    private int idleTicks = 2;
    private int simTicks;
    private int settleTicksLeft = -1;
    private int hitTick = -1;
    private float pathLength;
    private long lastStepMs;
    private long autoNextMs;

    private final List<TrailPoint> currentTrail = new ArrayList<>();
    private final Deque<List<TrailPoint>> ghostTrails = new ArrayDeque<>();
    private final Deque<Float> speedHistory = new ArrayDeque<>();

    public NeuroVisualizerScreen() {
        super(Text.literal("Neuro Visualizer"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    protected void init() {
        AimDatasetStore.getInstance().ensureLoaded();
        bindModelIfNeeded();
        if (!posInit) {
            float sw = Render2D.getFixedScaledWidth();
            float sh = Render2D.getFixedScaledHeight();
            winX = (sw - WINDOW_W) * 0.5F;
            winY = (sh - WINDOW_H) * 0.5F;
            posInit = true;
        }
        if (currentTrail.isEmpty()) {
            spawnTarget(true, 18.0F, -5.0F);
        }
    }

    private void bindModelIfNeeded() {
        NeuralModel latest = AimDatasetStore.getInstance().getNeuralModel();
        if (latest != boundModel) {
            boundModel = latest;
            state = boundModel != null ? boundModel.createState() : null;
            lastInspect = null;
        }
    }

    private void spawnTarget(boolean resetAimToCenter, float tYaw, float tPitch) {
        if (!currentTrail.isEmpty() && currentTrail.size() > 2) {
            ghostTrails.addLast(new ArrayList<>(currentTrail));
            while (ghostTrails.size() > 5) {
                ghostTrails.removeFirst();
            }
        }
        if (resetAimToCenter) {
            aimYaw = 0.0F;
            aimPitch = 0.0F;
        }
        prevAimYaw = aimYaw;
        prevAimPitch = aimPitch;
        startYaw = aimYaw;
        startPitch = aimPitch;
        float yawRange = activeYawRange();
        targetYaw = MathHelper.clamp(tYaw, -yawRange + 4.0F, yawRange - 4.0F);
        targetPitch = MathHelper.clamp(tPitch, -VIEW_PITCH_RANGE + 3.0F, VIEW_PITCH_RANGE - 3.0F);
        prevTargetYaw = targetYaw;
        prevTargetPitch = targetPitch;
        targetDist = ThreadLocalRandom.current().nextFloat(7.5F, 19.0F);
        strafeDir = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
        strafeTicksLeft = ThreadLocalRandom.current().nextInt(7, 16);
        strafePauseTicks = 0;
        targetVelYaw = 0.0F;

        prevDYaw = 0.0F;
        prevDPitch = 0.0F;
        prevPrevDYaw = 0.0F;
        prevPrevDPitch = 0.0F;
        idleTicks = 1;
        simTicks = 0;
        settleTicksLeft = -1;
        hitTick = -1;
        pathLength = 0.0F;
        autoNextMs = 0L;
        lastStepMs = System.currentTimeMillis();

        if (state != null) {
            state.reset();
        }
        currentTrail.clear();
        currentTrail.add(new TrailPoint(aimYaw, aimPitch, 0.0F));
    }

    private float activeYawRange() {
        return simMode == SimMode.TURN ? TURN_YAW_RANGE : FLICK_YAW_RANGE;
    }

    private void spawnRandomTarget() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        float yawRange = activeYawRange();
        float yawOff = simMode == SimMode.TURN
                ? (rng.nextBoolean() ? 1.0F : -1.0F) * rng.nextFloat(70.0F, 165.0F)
                : (rng.nextBoolean() ? 1.0F : -1.0F) * rng.nextFloat(12.0F, 34.0F);
        float pitchOff = rng.nextFloat(-14.0F, 14.0F);
        float nextYaw = aimYaw + yawOff;
        float edge = simMode == SimMode.TURN ? 6.0F : 5.0F;
        if (Math.abs(nextYaw) > yawRange - edge) {
            nextYaw = aimYaw - yawOff;
        }
        float nextPitch = MathHelper.clamp(aimPitch + pitchOff, -VIEW_PITCH_RANGE + 4.0F, VIEW_PITCH_RANGE - 4.0F);
        spawnTarget(false, nextYaw, nextPitch);
    }

    private void runSpreadPreview() {
        bindModelIfNeeded();
        if (boundModel == null) {
            return;
        }
        ghostTrails.clear();
        float sy = startYaw;
        float sp = startPitch;
        float ty = targetYaw;
        float tp = targetPitch;
        float dist = targetDist;
        float angSize = (float) Math.toDegrees(Math.atan2(0.28, dist));
        Random rng = ThreadLocalRandom.current();

        for (int run = 0; run < 5; run++) {
            NeuralModel.State tmpState = boundModel.createState();
            List<TrailPoint> path = new ArrayList<>();
            float cy = sy;
            float cp = sp;
            float pDY = 0.0F;
            float pDP = 0.0F;
            float ppDY = 0.0F;
            float ppDP = 0.0F;
            int idle = 1;
            path.add(new TrailPoint(cy, cp, 0.0F));
            int previewTicks = simMode == SimMode.TURN ? 36 : 28;
            float yawRange = activeYawRange();
            for (int t = 0; t < previewTicks; t++) {
                double[] x = NeuralModel.encodeFeatures(
                        ty - cy, tp - cp, 0.0F, 0.0F, dist, angSize,
                        pDY, pDP, pDY - ppDY, pDP - ppDP,
                        idle, 0.0F, 0.0F, 0.0F, 0.0F
                );
                NeuralModel.DrawResult res = boundModel.sampleStep(x, tmpState, variance, speedScale, rng);
                cy = MathHelper.clamp(cy + res.dYaw(), -yawRange, yawRange);
                cp = MathHelper.clamp(cp + res.dPitch(), -VIEW_PITCH_RANGE, VIEW_PITCH_RANGE);
                float spd = (float) Math.hypot(res.dYaw(), res.dPitch());
                path.add(new TrailPoint(cy, cp, spd));
                idle = spd < 0.01F ? Math.min(12, idle + 1) : 0;
                ppDY = pDY;
                ppDP = pDP;
                pDY = res.dYaw();
                pDP = res.dPitch();
                if (Math.hypot(ty - cy, tp - cp) <= Math.max(1.8F, angSize * 1.25F)) {
                    break;
                }
            }
            ghostTrails.addLast(path);
        }
        spawnTarget(false, ty, tp);
        aimYaw = sy;
        aimPitch = sp;
        prevAimYaw = sy;
        prevAimPitch = sp;
        startYaw = sy;
        startPitch = sp;
        currentTrail.clear();
        currentTrail.add(new TrailPoint(aimYaw, aimPitch, 0.0F));
    }

    private void stepSimulationIfDue() {
        bindModelIfNeeded();
        if (boundModel == null || state == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (autoNextMs > 0L) {
            if (autoPlay && now >= autoNextMs) {
                spawnRandomTarget();
            }
            return;
        }
        if (now - lastStepMs < TICK_INTERVAL_MS) {
            return;
        }
        lastStepMs = now;
        prevTargetYaw = targetYaw;
        prevTargetPitch = targetPitch;
        prevAimYaw = aimYaw;
        prevAimPitch = aimPitch;

        float yawRange = activeYawRange();
        boolean isStrafe = simMode == SimMode.STRAFE;
        if (isStrafe) {
            float desiredVel;
            if (strafePauseTicks > 0) {
                strafePauseTicks--;
                desiredVel = 0.0F;
                if (strafePauseTicks == 0) {
                    strafeDir = -strafeDir;
                    strafeTicksLeft = ThreadLocalRandom.current().nextInt(7, 16);
                }
            } else {
                desiredVel = strafeDir * 0.72F;
                strafeTicksLeft--;
                if (strafeTicksLeft <= 0 || Math.abs(targetYaw + desiredVel) > yawRange - 6.0F) {
                    strafePauseTicks = ThreadLocalRandom.current().nextInt(1, 3);
                }
            }
            targetVelYaw += (desiredVel - targetVelYaw) * 0.5F;
            targetYaw = MathHelper.clamp(targetYaw + targetVelYaw, -yawRange + 5.0F, yawRange - 5.0F);
        } else {
            targetVelYaw = 0.0F;
        }

        float angSize = (float) Math.toDegrees(Math.atan2(0.28, targetDist));
        float hitRadius = Math.max(1.85F, angSize * 1.25F);
        float yawDiff = targetYaw - aimYaw;
        float pitchDiff = targetPitch - aimPitch;
        float phase = settleTicksLeft >= 0 ? 1.0F : (Math.hypot(yawDiff, pitchDiff) <= hitRadius ? 0.5F : 0.0F);

        double[] x = NeuralModel.encodeFeatures(
                yawDiff, pitchDiff, targetVelYaw, 0.0F, targetDist, angSize,
                prevDYaw, prevDPitch, prevDYaw - prevPrevDYaw, prevDPitch - prevPrevDPitch,
                idleTicks, 0.0F, 0.0F, 0.0F, phase
        );
        NeuralModel.InspectResult res = boundModel.inspectStep(x, state, variance, speedScale, ThreadLocalRandom.current());
        lastInspect = res;

        float dY = MathHelper.clamp(res.dYaw(), -NeuralModel.MAX_YAW_STEP, NeuralModel.MAX_YAW_STEP);
        float dP = MathHelper.clamp(res.dPitch(), -NeuralModel.MAX_PITCH_STEP, NeuralModel.MAX_PITCH_STEP);
        aimYaw = MathHelper.clamp(aimYaw + dY, -yawRange, yawRange);
        aimPitch = MathHelper.clamp(aimPitch + dP, -VIEW_PITCH_RANGE, VIEW_PITCH_RANGE);

        float spd = (float) Math.hypot(dY, dP);
        pathLength += spd;
        simTicks++;

        currentTrail.add(new TrailPoint(aimYaw, aimPitch, spd));
        if (currentTrail.size() > 80) {
            currentTrail.remove(0);
        }
        speedHistory.addLast(spd);
        while (speedHistory.size() > 28) {
            speedHistory.removeFirst();
        }

        idleTicks = spd < 0.01F ? Math.min(12, idleTicks + 1) : 0;
        prevPrevDYaw = prevDYaw;
        prevPrevDPitch = prevDPitch;
        prevDYaw = dY;
        prevDPitch = dP;

        float errNow = (float) Math.hypot(targetYaw - aimYaw, targetPitch - aimPitch);
        if (hitTick < 0 && errNow <= hitRadius) {
            hitTick = simTicks;
            if (!isStrafe) {
                settleTicksLeft = 4;
            }
        }
        int maxTicks = isStrafe ? 70 : (simMode == SimMode.TURN ? 46 : 38);
        if (settleTicksLeft > 0) {
            settleTicksLeft--;
        } else if (settleTicksLeft == 0 || simTicks >= maxTicks) {
            autoNextMs = now + 550L;
        }
    }

    @Override
    public void render(DrawContext context, int rawMouseX, int rawMouseY, float delta) {
        stepSimulationIfDue();

        float sw = Render2D.getFixedScaledWidth();
        float sh = Render2D.getFixedScaledHeight();
        winX = MathHelper.clamp(winX, 4.0F, Math.max(4.0F, sw - WINDOW_W - 4.0F));
        winY = MathHelper.clamp(winY, 4.0F, Math.max(4.0F, sh - WINDOW_H - 4.0F));

        float mx = Render2D.toFixedCoord(rawMouseX);
        float my = Render2D.toFixedCoord(rawMouseY);

        Render2D.beginOverlay();
        try {
            Render2D.rect(0.0F, 0.0F, sw, sh, 0x55000000);
            GuiRenderUtils.drawWindow(context, winX, winY, WINDOW_W, WINDOW_H, 1.0F, CornerRadius.of(10.0F));
            renderHeader(mx, my);
            renderCanvasCard(mx, my);
            renderControlsBar(mx, my);
            renderRightPanels();
        } finally {
            Render2D.endOverlay();
        }
    }

    private void renderHeader(float mx, float my) {
        int sepCol = UiColorUtils.getSeparator();
        Render2D.rect(winX + 1.0F, winY + HEADER_H, WINDOW_W - 2.0F, 1.0F, sepCol);

        int accent = UiColorUtils.getAccent();
        Render2D.drawCircleFilled(winX + 13.0F, winY + HEADER_H * 0.5F, 3.0F, accent);
        Fonts.DEFAULT.draw("NEURO VISUALIZER", winX + 21.0F, winY + 9.0F, 6.5F, UiColorUtils.getText());

        String statusBadge;
        int badgeCol;
        if (boundModel != null) {
            NeuralModel.ModelData d = boundModel.getData();
            statusBadge = String.format(Locale.US, "GRU v%d  val %.4f / base %.4f", d.version, d.valLoss, d.baselineLoss);
            badgeCol = 0xFF4ADE80;
        } else {
            statusBadge = "Модель не загружена";
            badgeCol = 0xFFFFB020;
        }
        Fonts.DEFAULT.draw(statusBadge, winX + 124.0F, winY + 9.5F, 5.5F, badgeCol);

        float modeX = winX + WINDOW_W - 146.0F;
        float modeY = winY + 5.5F;
        renderChip(modeX, modeY, 38.0F, 15.0F, "FLICK", simMode == SimMode.FLICK, isOver(mx, my, modeX, modeY, 38.0F, 15.0F));
        renderChip(modeX + 41.0F, modeY, 44.0F, 15.0F, "STRAFE", simMode == SimMode.STRAFE, isOver(mx, my, modeX + 41.0F, modeY, 44.0F, 15.0F));
        renderChip(modeX + 88.0F, modeY, 34.0F, 15.0F, "180°", simMode == SimMode.TURN, isOver(mx, my, modeX + 88.0F, modeY, 34.0F, 15.0F));

        float closeX = winX + WINDOW_W - 20.0F;
        float closeY = winY + 5.5F;
        boolean closeHov = isOver(mx, my, closeX, closeY, 14.0F, 15.0F);
        Render2D.rect(closeX, closeY, 14.0F, 15.0F, closeHov ? 0x66FF5566 : UiColorUtils.getCardBackground(), 4.0F);
        Fonts.DEFAULT.draw("x", closeX + 4.8F, closeY + 3.5F, 6.0F, closeHov ? 0xFFFFFFFF : UiColorUtils.getTextMuted());
    }

    private void renderCanvasCard(float mx, float my) {
        float cx = winX + PAD;
        float cy = winY + HEADER_H + PAD;
        drawCard(cx, cy, CANVAS_W, CANVAS_H);

        float plotX = cx + 8.0F;
        float plotY = cy + 8.0F;
        float plotW = CANVAS_W - 16.0F;
        float plotH = CANVAS_H - 28.0F;
        Render2D.rect(plotX, plotY, plotW, plotH, 0x6606080D, 5.0F);
        Render2D.outline(plotX, plotY, plotW, plotH, 0.8F, UiColorUtils.getCardBorder(), 5.0F);

        float midX = plotX + plotW * 0.5F;
        float midY = plotY + plotH * 0.5F;
        Render2D.rect(plotX + 4.0F, midY, plotW - 8.0F, 0.7F, 0x1EFFFFFF);
        Render2D.rect(midX, plotY + 4.0F, 0.7F, plotH - 8.0F, 0x1EFFFFFF);

        float yawRange = activeYawRange();
        int[] gridTicks = simMode == SimMode.TURN ? new int[]{60, 120} : new int[]{15, 30};
        for (int deg : gridTicks) {
            float rx = (deg / yawRange) * (plotW * 0.5F);
            Render2D.rect(midX - rx, midY - 2.5F, 0.7F, 5.0F, 0x2AFFFFFF);
            Render2D.rect(midX + rx, midY - 2.5F, 0.7F, 5.0F, 0x2AFFFFFF);
        }

        if (boundModel == null) {
            String msg1 = "Модель ещё не обучена";
            String msg2 = "Запусти .neuro train и затем .neuro fit";
            float w1 = Fonts.DEFAULT.getWidth(msg1, 6.5F);
            float w2 = Fonts.DEFAULT.getWidth(msg2, 5.5F);
            Fonts.DEFAULT.draw(msg1, midX - w1 * 0.5F, midY - 8.0F, 6.5F, 0xFFFFB020);
            Fonts.DEFAULT.draw(msg2, midX - w2 * 0.5F, midY + 4.0F, 5.5F, UiColorUtils.getTextMuted());
            return;
        }

        float subT = autoNextMs > 0L
                ? 1.0F
                : MathHelper.clamp((System.currentTimeMillis() - lastStepMs) / (float) TICK_INTERVAL_MS, 0.0F, 1.0F);
        float renderAimYaw = MathHelper.lerp(subT, prevAimYaw, aimYaw);
        float renderAimPitch = MathHelper.lerp(subT, prevAimPitch, aimPitch);
        float renderTargetYaw = MathHelper.lerp(subT, prevTargetYaw, targetYaw);
        float renderTargetPitch = MathHelper.lerp(subT, prevTargetPitch, targetPitch);

        float sx = toCanvasX(startYaw, plotX, plotW);
        float sy = toCanvasY(startPitch, plotY, plotH);
        float tx = toCanvasX(renderTargetYaw, plotX, plotW);
        float ty = toCanvasY(renderTargetPitch, plotY, plotH);
        drawDottedSegment(sx, sy, tx, ty, 5.5F, 0x28FFFFFF);

        int ghostCol = ColorMath.withAlpha(UiColorUtils.getAccent2(), 0.24F);
        for (List<TrailPoint> ghost : ghostTrails) {
            for (int i = 1; i < ghost.size(); i++) {
                TrailPoint a = ghost.get(i - 1);
                TrailPoint b = ghost.get(i);
                drawSegment(
                        toCanvasX(a.yaw, plotX, plotW), toCanvasY(a.pitch, plotY, plotH),
                        toCanvasX(b.yaw, plotX, plotW), toCanvasY(b.pitch, plotY, plotH),
                        0.85F, ghostCol
                );
            }
        }

        int accent1 = UiColorUtils.getAccent();
        int accent2 = UiColorUtils.getAccent2();
        float speedNormDiv = simMode == SimMode.TURN ? 18.0F : 5.5F;
        for (int i = 1; i < currentTrail.size(); i++) {
            TrailPoint a = currentTrail.get(i - 1);
            TrailPoint b = currentTrail.get(i);
            boolean isLast = (i == currentTrail.size() - 1);
            float endYaw = isLast ? renderAimYaw : b.yaw;
            float endPitch = isLast ? renderAimPitch : b.pitch;
            float speedNorm = MathHelper.clamp(b.speed / speedNormDiv, 0.0F, 1.0F);
            int segCol = speedNorm < 0.5F
                    ? ColorMath.interpolate(accent2, accent1, speedNorm * 2.0F)
                    : ColorMath.interpolate(accent1, 0xFFFF5E99, (speedNorm - 0.5F) * 2.0F);
            drawSegment(
                    toCanvasX(a.yaw, plotX, plotW), toCanvasY(a.pitch, plotY, plotH),
                    toCanvasX(endYaw, plotX, plotW), toCanvasY(endPitch, plotY, plotH),
                    1.35F, segCol
            );
        }

        float angSize = (float) Math.toDegrees(Math.atan2(0.28, targetDist));
        float hitRadiusDeg = Math.max(1.85F, angSize * 1.25F);
        float targetRadiusPx = Math.max(4.5F, (hitRadiusDeg / yawRange) * (plotW * 0.5F));
        float errNow = (float) Math.hypot(renderTargetYaw - renderAimYaw, renderTargetPitch - renderAimPitch);
        boolean onHitbox = errNow <= hitRadiusDeg;
        int targetCol = onHitbox ? 0xFF4ADE80 : 0xFFFF6B6B;
        Render2D.drawCircleFilled(tx, ty, targetRadiusPx, ColorMath.withAlpha(targetCol, 0.22F));
        Render2D.drawCircle(tx, ty, targetRadiusPx, 1.2F, targetCol);
        Render2D.drawCircleFilled(tx, ty, 1.8F, targetCol);

        float ax = toCanvasX(renderAimYaw, plotX, plotW);
        float ay = toCanvasY(renderAimPitch, plotY, plotH);
        Render2D.drawCircleFilled(ax, ay, 2.8F, 0xFFFFFFFF);
        Render2D.drawCircle(ax, ay, 4.6F, 1.0F, accent1);

        double straight = Math.max(0.5, Math.hypot(targetYaw - startYaw, targetPitch - startPitch));
        double curv = pathLength / straight;
        String footer = String.format(
                Locale.US,
                "Клик по полю: цель | Err %.1f° | Тик %d | Дуга %.2f | %s",
                errNow, simTicks, curv, hitTick > 0 ? ("Hit @" + hitTick + "т") : "наводка"
        );
        Fonts.DEFAULT.draw(footer, cx + 9.0F, cy + CANVAS_H - 13.5F, 5.2F, UiColorUtils.getTextMuted());
    }

    private void renderControlsBar(float mx, float my) {
        float bx = winX + PAD;
        float by = winY + HEADER_H + PAD + CANVAS_H + 8.0F;
        float bw = CANVAS_W;
        float bh = WINDOW_H - (HEADER_H + PAD * 2.0F + CANVAS_H + 8.0F);
        drawCard(bx, by, bw, bh);

        float btnY = by + 6.0F;
        float btnH = 15.0F;
        float gap = 5.0F;
        float w1 = 66.0F;
        float w2 = 66.0F;
        float w3 = 66.0F;
        float w4 = bw - 16.0F - w1 - w2 - w3 - gap * 3.0F;
        float x1 = bx + 8.0F;
        float x2 = x1 + w1 + gap;
        float x3 = x2 + w2 + gap;
        float x4 = x3 + w3 + gap;

        renderChip(x1, btnY, w1, btnH, "New Target", false, isOver(mx, my, x1, btnY, w1, btnH));
        renderChip(x2, btnY, w2, btnH, autoPlay ? "Auto: ON" : "Auto: OFF", autoPlay, isOver(mx, my, x2, btnY, w2, btnH));
        renderChip(x3, btnY, w3, btnH, "x5 Spread", false, isOver(mx, my, x3, btnY, w3, btnH));
        renderChip(x4, btnY, w4, btnH, "Clear", false, isOver(mx, my, x4, btnY, w4, btnH));

        float slY = by + 28.0F;
        float slW = (bw - 24.0F) * 0.5F;
        renderMiniSlider(bx + 8.0F, slY, slW, "Variance", variance, 0.35F, 1.40F);
        renderMiniSlider(bx + 16.0F + slW, slY, slW, "Speed", speedScale, 0.50F, 1.50F);
    }

    private void renderRightPanels() {
        float rx = winX + PAD * 2.0F + CANVAS_W;
        float ry = winY + HEADER_H + PAD;

        float h1 = 68.0F;
        drawCard(rx, ry, RIGHT_W, h1);
        String yawTitle = lastInspect != null
                ? String.format(Locale.US, "Yaw %d-bin  dY=%.2f°  Nov=%.2f", NeuralModel.BINS, lastInspect.dYaw(), lastInspect.noveltyRatio())
                : ("Yaw " + NeuralModel.BINS + "-bin");
        Fonts.DEFAULT.draw(yawTitle, rx + 7.0F, ry + 5.5F, 5.2F, UiColorUtils.getTextSoft());
        renderBinHistogram(
                rx + 7.0F, ry + 16.0F, RIGHT_W - 14.0F, h1 - 22.0F,
                lastInspect != null ? lastInspect.yawProbs() : null,
                lastInspect != null ? lastInspect.yawBin() : -1
        );

        float y2 = ry + h1 + 6.0F;
        float h2 = 62.0F;
        drawCard(rx, y2, RIGHT_W, h2);
        String pitchTitle = lastInspect != null
                ? String.format(Locale.US, "Pitch|Yaw %d-bin  dP=%.2f°  Ent=%.2f", NeuralModel.BINS, lastInspect.dPitch(), lastInspect.entropy())
                : ("Pitch|Yaw " + NeuralModel.BINS + "-bin");
        Fonts.DEFAULT.draw(pitchTitle, rx + 7.0F, y2 + 5.5F, 5.2F, UiColorUtils.getTextSoft());
        renderBinHistogram(
                rx + 7.0F, y2 + 16.0F, RIGHT_W - 14.0F, h2 - 22.0F,
                lastInspect != null ? lastInspect.pitchProbs() : null,
                lastInspect != null ? lastInspect.pitchBin() : -1
        );

        float y3 = y2 + h2 + 6.0F;
        float h3 = 56.0F;
        drawCard(rx, y3, RIGHT_W, h3);
        Fonts.DEFAULT.draw("Скорость (deg/tick)", rx + 7.0F, y3 + 5.5F, 5.2F, UiColorUtils.getTextSoft());
        renderVelocityChart(rx + 7.0F, y3 + 16.0F, RIGHT_W - 14.0F, h3 - 22.0F);

        float y4 = y3 + h3 + 6.0F;
        float h4 = winY + WINDOW_H - PAD - y4;
        drawCard(rx, y4, RIGHT_W, h4);
        Fonts.DEFAULT.draw("GRU Hidden [48] и профиль", rx + 7.0F, y4 + 5.5F, 5.2F, UiColorUtils.getTextSoft());
        renderHiddenHeatmap(rx + 7.0F, y4 + 16.0F, RIGHT_W - 14.0F, 34.0F);

        float infoY = y4 + 54.0F;
        if (boundModel != null) {
            NeuralModel.ModelData d = boundModel.getData();
            String dsText = (d.trainedDatasets != null && d.trainedDatasets.length > 0)
                    ? String.join(", ", d.trainedDatasets)
                    : AimDatasetStore.getInstance().getActiveDatasetName();
            if (dsText.length() > 26) {
                dsText = dsText.substring(0, 24) + "..";
            }
            Fonts.DEFAULT.draw("База: " + dsText + " (" + d.episodesTrained + " эп.)", rx + 7.0F, infoY, 5.0F, UiColorUtils.getTextMuted());
            String reactLine = d.reactionProfile != null
                    ? String.format(Locale.US, "Реакция %dмс | Клик %dмс",
                    d.reactionProfile.medianMs, d.reactionProfile.shotConfirmMedianMs)
                    : "Профиль реакции: нет данных";
            Fonts.DEFAULT.draw(reactLine, rx + 7.0F, infoY + 10.5F, 5.0F, UiColorUtils.getTextMuted());
        } else {
            Fonts.DEFAULT.draw("Нет активной модели", rx + 7.0F, infoY, 5.0F, UiColorUtils.getTextMuted());
        }
    }

    private void renderBinHistogram(float x, float y, float w, float h, double[] probs, int activeBin) {
        Render2D.rect(x, y, w, h, 0x5506080D, 4.0F);
        if (probs == null || probs.length == 0) {
            return;
        }
        int bins = probs.length;
        int half = (bins - 1) / 2;
        int[] order = new int[bins];
        int k = 0;
        for (int b = 1; b <= half; b++) {
            order[k++] = b;
        }
        order[k++] = 0;
        for (int b = half + 1; b < bins; b++) {
            order[k++] = b;
        }

        double maxP = 0.05;
        for (double p : probs) {
            if (p > maxP) maxP = p;
        }

        float stepW = (w - 6.0F) / bins;
        float barW = Math.max(1.6F, stepW - 1.0F);
        int accent = UiColorUtils.getAccent();
        int accentSoft = ColorMath.withAlpha(UiColorUtils.getAccent2(), 0.72F);

        for (int i = 0; i < bins; i++) {
            int b = order[i];
            float norm = (float) Math.min(1.0, probs[b] / maxP);
            float bh = Math.max(1.2F, norm * (h - 4.0F));
            float bx = x + 3.0F + i * stepW;
            float by = y + h - 2.0F - bh;
            int col = b == activeBin ? 0xFFFFFFFF : (b == 0 ? 0xFFFFB020 : (norm > 0.45F ? accent : accentSoft));
            Render2D.rect(bx, by, barW, bh, col, 0.8F);
        }
    }

    private void renderVelocityChart(float x, float y, float w, float h) {
        Render2D.rect(x, y, w, h, 0x5506080D, 4.0F);
        if (speedHistory.isEmpty()) {
            return;
        }
        float maxV = 3.0F;
        for (float v : speedHistory) {
            if (v > maxV) maxV = v;
        }
        int n = 28;
        float stepW = (w - 6.0F) / n;
        float barW = Math.max(2.0F, stepW - 1.2F);
        int idx = n - speedHistory.size();
        int cLow = UiColorUtils.getAccent2();
        int cHigh = UiColorUtils.getAccent();
        for (float v : speedHistory) {
            float norm = MathHelper.clamp(v / maxV, 0.0F, 1.0F);
            float bh = Math.max(1.2F, norm * (h - 4.0F));
            float bx = x + 3.0F + idx * stepW;
            float by = y + h - 2.0F - bh;
            Render2D.rect(bx, by, barW, bh, ColorMath.interpolate(cLow, cHigh, norm), 0.9F);
            idx++;
        }
    }

    private void renderHiddenHeatmap(float x, float y, float w, float h) {
        Render2D.rect(x, y, w, h, 0x5506080D, 4.0F);
        double[] hidden = lastInspect != null ? lastInspect.hidden() : null;
        if (hidden == null || hidden.length == 0) {
            return;
        }
        int cols = 12;
        int rows = Math.max(1, (int) Math.ceil(hidden.length / (double) cols));
        float cellW = (w - 6.0F) / cols;
        float cellH = (h - 6.0F) / rows;
        int negCol = 0xFF38BDF8;
        int posCol = UiColorUtils.getAccent();
        int neutral = 0xFF141822;

        for (int i = 0; i < hidden.length; i++) {
            int c = i % cols;
            int r = i / cols;
            float v = (float) MathHelper.clamp(hidden[i], -1.0, 1.0);
            int col = v >= 0.0F
                    ? ColorMath.interpolate(neutral, posCol, v)
                    : ColorMath.interpolate(neutral, negCol, -v);
            Render2D.rect(x + 3.0F + c * cellW, y + 3.0F + r * cellH, cellW - 1.5F, cellH - 1.5F, col, 1.2F);
        }
    }

    private void renderMiniSlider(float x, float y, float w, String label, float value, float min, float max) {
        Fonts.DEFAULT.draw(label, x, y - 1.0F, 5.0F, UiColorUtils.getTextMuted());
        String valText = String.format(Locale.US, "%.2f", value);
        float vw = Fonts.DEFAULT.getWidth(valText, 5.0F);
        Fonts.DEFAULT.draw(valText, x + w - vw, y - 1.0F, 5.0F, UiColorUtils.getTextSoft());

        float barY = y + 8.5F;
        float barH = 3.5F;
        float norm = MathHelper.clamp((value - min) / (max - min), 0.0F, 1.0F);
        Render2D.rect(x, barY, w, barH, 0x66161C28, 1.75F);
        Render2D.rect(x, barY, w * norm, barH, UiColorUtils.getAccent(), 1.75F);
        Render2D.drawCircleFilled(x + w * norm, barY + barH * 0.5F, 3.2F, 0xFFFFFFFF);
    }

    private void renderChip(float x, float y, float w, float h, String text, boolean active, boolean hovered) {
        int bg = active
                ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.85F)
                : (hovered ? UiColorUtils.getCardHover() : UiColorUtils.getCardBackground());
        Render2D.rect(x, y, w, h, bg, 4.0F);
        Render2D.outline(x, y, w, h, 0.8F, active ? UiColorUtils.getAccent2() : UiColorUtils.getCardBorder(), 4.0F);
        float tw = Fonts.DEFAULT.getWidth(text, 5.2F);
        Fonts.DEFAULT.draw(text, x + (w - tw) * 0.5F, y + 4.3F, 5.2F, active ? 0xFFFFFFFF : UiColorUtils.getTextSoft());
    }

    private void drawCard(float x, float y, float w, float h) {
        Render2D.rect(x, y, w, h, UiColorUtils.getCardBackground(), 7.0F);
        Render2D.outline(x, y, w, h, 0.9F, UiColorUtils.getCardBorder(), 7.0F);
    }

    private static void drawSegment(float x1, float y1, float x2, float y2, float radius, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        int steps = Math.max(1, Math.min(42, (int) Math.ceil(len)));
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            Render2D.drawCircleFilled(x1 + dx * t, y1 + dy * t, radius, color);
        }
    }

    private static void drawDottedSegment(float x1, float y1, float x2, float y2, float spacing, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        int steps = Math.max(1, Math.min(40, (int) (len / spacing)));
        for (int i = 1; i < steps; i++) {
            float t = i / (float) steps;
            Render2D.drawCircleFilled(x1 + dx * t, y1 + dy * t, 0.9F, color);
        }
    }

    private float toCanvasX(float yawDeg, float plotX, float plotW) {
        float norm = MathHelper.clamp((yawDeg / activeYawRange()) * 0.5F + 0.5F, 0.02F, 0.98F);
        return plotX + norm * plotW;
    }

    private static float toCanvasY(float pitchDeg, float plotY, float plotH) {
        float norm = MathHelper.clamp((pitchDeg / VIEW_PITCH_RANGE) * 0.5F + 0.5F, 0.03F, 0.97F);
        return plotY + norm * plotH;
    }

    private static boolean isOver(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) {
            return super.mouseClicked(click, doubled);
        }
        float mx = Render2D.toFixedCoord(click.x());
        float my = Render2D.toFixedCoord(click.y());

        float modeX = winX + WINDOW_W - 146.0F;
        float modeY = winY + 5.5F;
        if (isOver(mx, my, modeX, modeY, 38.0F, 15.0F)) {
            simMode = SimMode.FLICK;
            ghostTrails.clear();
            spawnTarget(true, 18.0F, -5.0F);
            return true;
        }
        if (isOver(mx, my, modeX + 41.0F, modeY, 44.0F, 15.0F)) {
            simMode = SimMode.STRAFE;
            ghostTrails.clear();
            spawnTarget(true, 18.0F, -5.0F);
            return true;
        }
        if (isOver(mx, my, modeX + 88.0F, modeY, 34.0F, 15.0F)) {
            simMode = SimMode.TURN;
            ghostTrails.clear();
            spawnTarget(true, 145.0F, -4.0F);
            return true;
        }

        float closeX = winX + WINDOW_W - 20.0F;
        if (isOver(mx, my, closeX, modeY, 14.0F, 15.0F)) {
            close();
            return true;
        }

        if (isOver(mx, my, winX, winY, WINDOW_W, HEADER_H)) {
            draggingWin = true;
            dragOffX = mx - winX;
            dragOffY = my - winY;
            return true;
        }

        float plotX = winX + PAD + 8.0F;
        float plotY = winY + HEADER_H + PAD + 8.0F;
        float plotW = CANVAS_W - 16.0F;
        float plotH = CANVAS_H - 28.0F;
        if (isOver(mx, my, plotX, plotY, plotW, plotH)) {
            float clickedYaw = ((mx - plotX) / plotW - 0.5F) * 2.0F * activeYawRange();
            float clickedPitch = ((my - plotY) / plotH - 0.5F) * 2.0F * VIEW_PITCH_RANGE;
            spawnTarget(false, clickedYaw, clickedPitch);
            return true;
        }

        float bx = winX + PAD;
        float by = winY + HEADER_H + PAD + CANVAS_H + 8.0F;
        float btnY = by + 6.0F;
        float btnH = 15.0F;
        float gap = 5.0F;
        float w1 = 66.0F;
        float w2 = 66.0F;
        float w3 = 66.0F;
        float w4 = CANVAS_W - 16.0F - w1 - w2 - w3 - gap * 3.0F;
        float x1 = bx + 8.0F;
        float x2 = x1 + w1 + gap;
        float x3 = x2 + w2 + gap;
        float x4 = x3 + w3 + gap;

        if (isOver(mx, my, x1, btnY, w1, btnH)) {
            spawnRandomTarget();
            return true;
        }
        if (isOver(mx, my, x2, btnY, w2, btnH)) {
            autoPlay = !autoPlay;
            return true;
        }
        if (isOver(mx, my, x3, btnY, w3, btnH)) {
            runSpreadPreview();
            return true;
        }
        if (isOver(mx, my, x4, btnY, w4, btnH)) {
            ghostTrails.clear();
            speedHistory.clear();
            spawnTarget(true, simMode == SimMode.TURN ? 145.0F : 18.0F, -5.0F);
            return true;
        }

        float slY = by + 28.0F;
        float slW = (CANVAS_W - 24.0F) * 0.5F;
        if (isOver(mx, my, bx + 8.0F, slY - 2.0F, slW, 16.0F)) {
            draggingVariance = true;
            updateSlider(mx, bx + 8.0F, slW, true);
            return true;
        }
        if (isOver(mx, my, bx + 16.0F + slW, slY - 2.0F, slW, 16.0F)) {
            draggingSpeed = true;
            updateSlider(mx, bx + 16.0F + slW, slW, false);
            return true;
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        float mx = Render2D.toFixedCoord(click.x());
        float my = Render2D.toFixedCoord(click.y());
        if (draggingWin) {
            winX = mx - dragOffX;
            winY = my - dragOffY;
            return true;
        }
        float bx = winX + PAD;
        float slW = (CANVAS_W - 24.0F) * 0.5F;
        if (draggingVariance) {
            updateSlider(mx, bx + 8.0F, slW, true);
            return true;
        }
        if (draggingSpeed) {
            updateSlider(mx, bx + 16.0F + slW, slW, false);
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        draggingWin = false;
        draggingVariance = false;
        draggingSpeed = false;
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE) {
            spawnRandomTarget();
            return true;
        }
        if (key == GLFW.GLFW_KEY_R) {
            runSpreadPreview();
            return true;
        }
        return super.keyPressed(input);
    }

    private void updateSlider(float mx, float x, float w, boolean isVariance) {
        float t = MathHelper.clamp((mx - x) / Math.max(1.0F, w), 0.0F, 1.0F);
        if (isVariance) {
            variance = 0.35F + t * (1.40F - 0.35F);
        } else {
            speedScale = 0.50F + t * (1.50F - 0.50F);
        }
    }
}
