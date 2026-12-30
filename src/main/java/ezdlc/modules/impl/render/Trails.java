package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.render.worldparticles.ParticleRenderer;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.screens.clickgui.newgui.Theme;
import ezdlc.util.ColorUtil;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.joml.Matrix4f;

import java.awt.Color;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class Trails extends ModuleStructure {

    private static class TrailPoint {
        double x, y, z;
        long time;

        TrailPoint(double x, double y, double z, long time) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }

        TrailPoint(Vec3d pos, long time) {
            this(pos.x, pos.y, pos.z, time);
        }

        void set(double x, double y, double z, long time) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }

        void set(Vec3d pos, long time) {
            set(pos.x, pos.y, pos.z, time);
        }
    }

    private final Deque<TrailPoint> trailPoints = new ArrayDeque<>();
    private Vec3d lastRecordedPos = null;
    private float[] sideX = new float[512];
    private float[] sideY = new float[512];
    private float[] sideZ = new float[512];
    private final List<TrailPoint> splinePool = new ArrayList<>(512);
    private final List<TrailPoint> splinePointsCache = new ArrayList<>(512);
    private final List<TrailPoint> basePointsCache = new ArrayList<>(512);
    private final TrailPoint currentPointHolder = new TrailPoint(0.0, 0.0, 0.0, 0L);

    private void ensureCapacity(int n) {
        if (sideX.length < n) {
            int newCap = Math.max(n * 2, 512);
            sideX = new float[newCap];
            sideY = new float[newCap];
            sideZ = new float[newCap];
        }
    }

    SelectSetting mode = new SelectSetting("Mode", "Visual style of the trail")
            .value("Glow", "Ribbon", "Vertical");

    SelectSetting colorMode = new SelectSetting("Color Mode", "Color style of the trail")
            .value("Custom", "Gradient", "Theme", "Rainbow");

    ColorSetting trailColor = new ColorSetting("Color", "Primary trail color")
            .value(0xFF00FFFF)
            .visible(() -> !colorMode.isSelected("Theme") && !colorMode.isSelected("Rainbow"));

    ColorSetting color2 = new ColorSetting("Color 2", "Secondary color for gradient")
            .value(0xFFFF00FF)
            .visible(() -> colorMode.isSelected("Gradient"));

    SliderSettings lifeTime = new SliderSettings("Lifetime", "How long trail points live (seconds)")
            .range(0.2f, 4.0f)
            .setValue(1.2f);

    SliderSettings lineWidth = new SliderSettings("Line Width", "Trail line thickness")
            .range(0.1f, 2.5f)
            .setValue(0.6f);

    SliderSettings glowIntensity = new SliderSettings("Glow Intensity", "Glow bloom strength")
            .range(0.2f, 3.0f)
            .setValue(1.0f)
            .visible(() -> mode.isSelected("Glow") || mode.isSelected("Vertical"));

    SliderSettings heightOffset = new SliderSettings("Height Offset", "Vertical offset from feet")
            .range(0.0f, 1.8f)
            .setValue(0.1f);

    BooleanSetting smoothCurves = new BooleanSetting("Smooth Curves", "Smooth out trail path with spline interpolation")
            .setValue(true);

    BooleanSetting taper = new BooleanSetting("Taper", "Taper trail width towards the tail")
            .setValue(true);

    BooleanSetting firstPerson = new BooleanSetting("First Person", "Show trail in first person view")
            .setValue(true);

    public Trails() {
        super("Trails", "Movement trail", ModuleCategory.RENDER);
        settings(mode, colorMode, trailColor, color2, lifeTime, lineWidth, glowIntensity, heightOffset, smoothCurves, taper, firstPerson);
    }

    @Override
    public void deactivate() {
        trailPoints.clear();
        splinePointsCache.clear();
        splinePool.clear();
        basePointsCache.clear();
        lastRecordedPos = null;
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || mc.player.getGameMode() == GameMode.SPECTATOR) {
            trailPoints.clear();
            lastRecordedPos = null;
            return;
        }

        if (!firstPerson.isValue() && mc.options.getPerspective().isFirstPerson()) {
            return;
        }

        float tickDelta = e.getPartialTicks();
        Vec3d playerPos = mc.player.getLerpedPos(tickDelta);
        Vec3d currentPos = playerPos.add(0.0, heightOffset.getValue(), 0.0);
        long now = System.currentTimeMillis();

        if (lastRecordedPos == null) {
            trailPoints.add(new TrailPoint(currentPos, now));
            lastRecordedPos = currentPos;
        } else {
            double distSq = currentPos.squaredDistanceTo(lastRecordedPos);
            if (distSq > 64.0) {
                trailPoints.clear();
                trailPoints.add(new TrailPoint(currentPos, now));
                lastRecordedPos = currentPos;
            } else if (distSq >= 0.0016) {
                trailPoints.add(new TrailPoint(currentPos, now));
                lastRecordedPos = currentPos;
            }
        }

        long maxAgeMs = (long) (lifeTime.getValue() * 1000f);
        while (!trailPoints.isEmpty() && (now - trailPoints.peekFirst().time) > maxAgeMs) {
            trailPoints.removeFirst();
        }

        while (trailPoints.size() > 400) {
            trailPoints.removeFirst();
        }

        basePointsCache.clear();
        basePointsCache.addAll(trailPoints);

        if (lastRecordedPos != null && currentPos.squaredDistanceTo(lastRecordedPos) > 0.0001) {
            currentPointHolder.set(currentPos, now);
            basePointsCache.add(currentPointHolder);
        }

        if (basePointsCache.size() < 2) return;

        List<TrailPoint> points = smoothCurves.isValue() && basePointsCache.size() >= 3
                ? interpolateSpline(basePointsCache)
                : basePointsCache;

        if (points.size() < 2) return;

        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        Matrix4f mat = e.getStack().peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

        if (mode.isSelected("Vertical")) {
            renderVertical(mat, immediate, points, cameraPos, now, maxAgeMs);
        } else {
            renderBillboard(mat, immediate, points, cameraPos, now, maxAgeMs);
        }
    }

    private void renderBillboard(Matrix4f mat, VertexConsumerProvider.Immediate immediate,
                                 List<TrailPoint> points, Vec3d cameraPos, long now, long maxAgeMs) {
        computeBillboardSides(points, cameraPos);

        if (mode.isSelected("Glow")) {
            float glow = glowIntensity.getValue();
            float outerScale = 3.4f + glow * 1.6f;
            float outerAlpha = 42f * glow;
            renderRibbonPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayer()), points, cameraPos, outerScale, outerAlpha, now, maxAgeMs);

            float midScale = 1.7f + glow * 0.8f;
            float midAlpha = 55f * glow;
            renderRibbonPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayer()), points, cameraPos, midScale, midAlpha, now, maxAgeMs);

            float coreScale = 0.85f + glow * 0.35f;
            float coreAlpha = 180f;
            renderRibbonPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), points, cameraPos, coreScale, coreAlpha, now, maxAgeMs);
        } else {
            float haloScale = 1.6f;
            float haloAlpha = 65f;
            renderRibbonPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayer()), points, cameraPos, haloScale, haloAlpha, now, maxAgeMs);

            float coreScale = 0.8f;
            float coreAlpha = 220f;
            renderRibbonPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), points, cameraPos, coreScale, coreAlpha, now, maxAgeMs);
        }

        immediate.draw();
    }

    private void renderVertical(Matrix4f mat, VertexConsumerProvider.Immediate immediate,
                                List<TrailPoint> points, Vec3d cameraPos, long now, long maxAgeMs) {
        float glow = glowIntensity.getValue();
        float outerScale = 1.6f + glow * 0.8f;
        float outerAlpha = 45f * glow;
        renderVerticalPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayer()), points, cameraPos, outerScale, outerAlpha, now, maxAgeMs);

        float coreScale = 1.0f;
        float coreAlpha = 180f;
        renderVerticalPass(mat, immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), points, cameraPos, coreScale, coreAlpha, now, maxAgeMs);

        immediate.draw();
    }

    private void renderRibbonPass(Matrix4f mat, VertexConsumer buffer, List<TrailPoint> points,
                                  Vec3d cameraPos, float scale, float maxAlpha, long now, long maxAgeMs) {
        int n = points.size();
        float baseW = Math.max(0.035f, lineWidth.getValue() * 0.12f) * scale;
        boolean isTaper = taper.isValue();
        double camX = cameraPos.x;
        double camY = cameraPos.y;
        double camZ = cameraPos.z;

        for (int i = 0; i < n - 1; i++) {
            TrailPoint p1 = points.get(i);
            TrailPoint p2 = points.get(i + 1);

            float prog1 = (float) i / (float) (n - 1);
            float prog2 = (float) (i + 1) / (float) (n - 1);

            float life1 = 1f - Math.min(1f, Math.max(0f, (now - p1.time) / (float) maxAgeMs));
            float life2 = 1f - Math.min(1f, Math.max(0f, (now - p2.time) / (float) maxAgeMs));

            float w1 = baseW * (isTaper ? (float) Math.pow(life1, 0.65) : 1f);
            float w2 = baseW * (isTaper ? (float) Math.pow(life2, 0.65) : 1f);

            int a1 = Math.max(0, Math.min(255, (int) (maxAlpha * Math.pow(life1, 1.1))));
            int a2 = Math.max(0, Math.min(255, (int) (maxAlpha * Math.pow(life2, 1.1))));

            if (a1 == 0 && a2 == 0) continue;

            int c1 = getColor(prog1, now);
            int c2 = getColor(prog2, now);

            int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
            int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;

            float halfW1 = w1 * 0.5f;
            float halfW2 = w2 * 0.5f;

            float off1x = sideX[i] * halfW1;
            float off1y = sideY[i] * halfW1;
            float off1z = sideZ[i] * halfW1;

            float off2x = sideX[i + 1] * halfW2;
            float off2y = sideY[i + 1] * halfW2;
            float off2z = sideZ[i + 1] * halfW2;

            float p1x = (float) (p1.x - camX);
            float p1y = (float) (p1.y - camY);
            float p1z = (float) (p1.z - camZ);

            float p2x = (float) (p2.x - camX);
            float p2y = (float) (p2.y - camY);
            float p2z = (float) (p2.z - camZ);

            buffer.vertex(mat, p1x + off1x, p1y + off1y, p1z + off1z).texture(0.5f, 0f).color(r1, g1, b1, a1);
            buffer.vertex(mat, p1x - off1x, p1y - off1y, p1z - off1z).texture(0.5f, 1f).color(r1, g1, b1, a1);
            buffer.vertex(mat, p2x - off2x, p2y - off2y, p2z - off2z).texture(0.5f, 1f).color(r2, g2, b2, a2);
            buffer.vertex(mat, p2x + off2x, p2y + off2y, p2z + off2z).texture(0.5f, 0f).color(r2, g2, b2, a2);
        }
    }

    private void renderVerticalPass(Matrix4f mat, VertexConsumer buffer, List<TrailPoint> points,
                                    Vec3d cameraPos, float heightScale, float maxAlpha, long now, long maxAgeMs) {
        int n = points.size();
        float baseH = Math.max(0.12f, lineWidth.getValue() * 0.5f) * heightScale;
        boolean isTaper = taper.isValue();
        double camX = cameraPos.x;
        double camY = cameraPos.y;
        double camZ = cameraPos.z;

        for (int i = 0; i < n - 1; i++) {
            TrailPoint p1 = points.get(i);
            TrailPoint p2 = points.get(i + 1);

            float prog1 = (float) i / (float) (n - 1);
            float prog2 = (float) (i + 1) / (float) (n - 1);

            float life1 = 1f - Math.min(1f, Math.max(0f, (now - p1.time) / (float) maxAgeMs));
            float life2 = 1f - Math.min(1f, Math.max(0f, (now - p2.time) / (float) maxAgeMs));

            float h1 = baseH * (isTaper ? (float) Math.pow(life1, 0.65) : 1f);
            float h2 = baseH * (isTaper ? (float) Math.pow(life2, 0.65) : 1f);

            int a1 = Math.max(0, Math.min(255, (int) (maxAlpha * Math.pow(life1, 1.1))));
            int a2 = Math.max(0, Math.min(255, (int) (maxAlpha * Math.pow(life2, 1.1))));

            if (a1 == 0 && a2 == 0) continue;

            int c1 = getColor(prog1, now);
            int c2 = getColor(prog2, now);

            int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
            int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;

            float p1x = (float) (p1.x - camX);
            float p1y = (float) (p1.y - camY);
            float p1z = (float) (p1.z - camZ);

            float p2x = (float) (p2.x - camX);
            float p2y = (float) (p2.y - camY);
            float p2z = (float) (p2.z - camZ);

            buffer.vertex(mat, p1x, p1y, p1z).texture(0.5f, 0f).color(r1, g1, b1, a1);
            buffer.vertex(mat, p1x, p1y + h1, p1z).texture(0.5f, 1f).color(r1, g1, b1, (int) (a1 * 0.35f));
            buffer.vertex(mat, p2x, p2y + h2, p2z).texture(0.5f, 1f).color(r2, g2, b2, (int) (a2 * 0.35f));
            buffer.vertex(mat, p2x, p2y, p2z).texture(0.5f, 0f).color(r2, g2, b2, a2);
        }
    }

    private void computeBillboardSides(List<TrailPoint> points, Vec3d cameraPos) {
        int n = points.size();
        ensureCapacity(n);

        float prevSx = 0, prevSy = 0, prevSz = 0;
        boolean hasPrev = false;

        double camX = cameraPos.x;
        double camY = cameraPos.y;
        double camZ = cameraPos.z;

        for (int i = 0; i < n; i++) {
            TrailPoint p = points.get(i);
            double tx, ty, tz;

            if (i == 0) {
                TrailPoint next = points.get(1);
                tx = next.x - p.x;
                ty = next.y - p.y;
                tz = next.z - p.z;
            } else if (i == n - 1) {
                TrailPoint prev = points.get(i - 1);
                tx = p.x - prev.x;
                ty = p.y - prev.y;
                tz = p.z - prev.z;
            } else {
                TrailPoint prev = points.get(i - 1);
                TrailPoint next = points.get(i + 1);
                tx = next.x - prev.x;
                ty = next.y - prev.y;
                tz = next.z - prev.z;
            }

            double tLenSq = tx * tx + ty * ty + tz * tz;
            if (tLenSq < 0.00001) {
                tx = 0.0; ty = 1.0; tz = 0.0;
            } else {
                double invLen = 1.0 / Math.sqrt(tLenSq);
                tx *= invLen; ty *= invLen; tz *= invLen;
            }

            double cx = camX - p.x;
            double cy = camY - p.y;
            double cz = camZ - p.z;
            double cLenSq = cx * cx + cy * cy + cz * cz;
            if (cLenSq < 0.00001) {
                cx = 0.0; cy = 1.0; cz = 0.0;
            } else {
                double invLen = 1.0 / Math.sqrt(cLenSq);
                cx *= invLen; cy *= invLen; cz *= invLen;
            }

            double sx = ty * cz - tz * cy;
            double sy = tz * cx - tx * cz;
            double sz = tx * cy - ty * cx;
            double sLenSq = sx * sx + sy * sy + sz * sz;
            if (sLenSq < 0.00001) {
                sx = -tz;
                sy = 0.0;
                sz = tx;
                sLenSq = sx * sx + sz * sz;
            }
            if (sLenSq < 0.00001) {
                sx = 1.0; sy = 0.0; sz = 0.0;
            } else {
                double invLen = 1.0 / Math.sqrt(sLenSq);
                sx *= invLen; sy *= invLen; sz *= invLen;
            }

            if (hasPrev && (sx * prevSx + sy * prevSy + sz * prevSz) < 0.0) {
                sx = -sx;
                sy = -sy;
                sz = -sz;
            }

            prevSx = (float) sx;
            prevSy = (float) sy;
            prevSz = (float) sz;
            hasPrev = true;

            sideX[i] = prevSx;
            sideY[i] = prevSy;
            sideZ[i] = prevSz;
        }
    }

    private List<TrailPoint> interpolateSpline(List<TrailPoint> input) {
        int n = input.size();
        splinePointsCache.clear();
        int poolIdx = 0;

        for (int i = 0; i < n - 1; i++) {
            TrailPoint p1 = input.get(i);
            TrailPoint p2 = input.get(i + 1);
            TrailPoint p0 = (i > 0) ? input.get(i - 1) : p1;
            TrailPoint p3 = (i + 2 < n) ? input.get(i + 2) : p2;

            double dx = p1.x - p2.x;
            double dy = p1.y - p2.y;
            double dz = p1.z - p2.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            int subdivisions = Math.min(5, Math.max(1, (int) Math.ceil(dist / 0.08)));

            for (int s = 0; s < subdivisions; s++) {
                float t = (float) s / (float) subdivisions;
                long interpTime = (long) (p1.time + (p2.time - p1.time) * t);
                TrailPoint pt;
                if (poolIdx < splinePool.size()) {
                    pt = splinePool.get(poolIdx);
                } else {
                    pt = new TrailPoint(0.0, 0.0, 0.0, 0L);
                    splinePool.add(pt);
                }
                poolIdx++;
                catmullRom(p0, p1, p2, p3, t, pt, interpTime);
                splinePointsCache.add(pt);
            }
        }
        splinePointsCache.add(input.getLast());
        return splinePointsCache;
    }

    private static void catmullRom(TrailPoint p0, TrailPoint p1, TrailPoint p2, TrailPoint p3, float t, TrailPoint out, long time) {
        float t2 = t * t;
        float t3 = t2 * t;
        double x = 0.5 * ((2.0 * p1.x) + (-p0.x + p2.x) * t + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2 + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
        double y = 0.5 * ((2.0 * p1.y) + (-p0.y + p2.y) * t + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2 + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
        double z = 0.5 * ((2.0 * p1.z) + (-p0.z + p2.z) * t + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * t2 + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * t3);
        out.set(x, y, z, time);
    }

    private int getColor(float progress, long now) {
        if (colorMode.isSelected("Theme")) {
            return Theme.ACCENT;
        } else if (colorMode.isSelected("Gradient")) {
            return ColorUtil.interpolateColor(color2.getColor(), trailColor.getColor(), progress);
        } else if (colorMode.isSelected("Rainbow")) {
            float hue = ((now * 0.0004f) + progress * 0.35f) % 1.0f;
            return Color.HSBtoRGB(hue, 0.85f, 1.0f);
        } else {
            return trailColor.getColorNoAlpha();
        }
    }
}