package ezdlc.modules.impl.render;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.AutoShootEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.render.worldparticles.ParticleRenderer;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.render.CMModelCopyUtil;
import ezdlc.util.render.CMModelCopyUtil.SavedPart;
import ezdlc.util.render.Render3D;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class KillDissolve extends ModuleStructure {

    public static KillDissolve getInstance() {
        return Instance.get(KillDissolve.class);
    }

    private static final long SHOOT_WINDOW_MS = 700L;

    final ColorSetting color = new ColorSetting("Color", "Dissolve particle color")
            .value(0xFF55AAFF);
    final SliderSettings scatterForce = new SliderSettings("Scatter Force", "Particle dispersion strength")
            .range(0.1f, 2.5f).setValue(0.8f);
    final SliderSettings particleCount = new SliderSettings("Particle Count", "Number of dissolve particles")
            .range(50, 800).setValue(240);
    final SliderSettings particleSize = new SliderSettings("Particle Size", "Size of glow particles")
            .range(0.3f, 1.8f).setValue(0.8f);
    final SliderSettings dissolveTime = new SliderSettings("Dissolve Time", "Duration in seconds")
            .range(0.5f, 10.0f).setValue(1.3f);

    final Map<UUID, CachedShoot> recentShoots = new ConcurrentHashMap<>();
    final List<DissolveEffect> activeEffects = new CopyOnWriteArrayList<>();
    final Matrix4f rotMat = new Matrix4f();
    final Matrix4f workMat = new Matrix4f();
    long lastCaptureTime = 0L;

    private record CachedShoot(
            List<SavedPart> parts,
            Vec3d playerPos,
            Box headBox,
            Box bodyBox,
            long timestamp
    ) {
    }

    private static class DissolveParticle {
        double px, py, pz;
        double vx, vy, vz;
        final double tvx, tvy, tvz;
        final float sizeScale;
        final float phase;
        final float releaseDelayMs;
        final float fadeLifeMs;
        final int colorRgb;

        DissolveParticle(Vec3d pos, Vec3d targetVel, float sizeScale, float phase, float releaseDelayMs, float fadeLifeMs, int colorRgb) {
            this.px = pos.x;
            this.py = pos.y;
            this.pz = pos.z;
            this.tvx = targetVel.x;
            this.tvy = targetVel.y;
            this.tvz = targetVel.z;
            this.sizeScale = sizeScale;
            this.phase = phase;
            this.releaseDelayMs = releaseDelayMs;
            this.fadeLifeMs = fadeLifeMs;
            this.colorRgb = colorRgb;
        }
    }

    private static class DissolveEffect {
        final List<DissolveParticle> particles;
        final long startTime;
        final long durationMs;
        long lastUpdateTime;

        DissolveEffect(List<DissolveParticle> particles, long startTime, long durationMs) {
            this.particles = particles;
            this.startTime = startTime;
            this.lastUpdateTime = startTime;
            this.durationMs = durationMs;
        }
    }

    public KillDissolve() {
        super("KillDissolve", "Dissolves killed shoot models into glowing particles", ModuleCategory.RENDER);
        settings(color, scatterForce, particleCount, particleSize, dissolveTime);
    }

    @Override
    public void deactivate() {
        recentShoots.clear();
        activeEffects.clear();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        recentShoots.clear();
        activeEffects.clear();
    }

    @EventHandler
    public void on(AutoShootEvent event) {
        if (!isState() || mc.world == null || mc.player == null) return;
        CMPlayer target = event.getTarget();
        if (target == null) return;

        ESP esp = ESP.getInstance();
        if (esp != null && esp.isSaveShootEnabled()) return;

        captureShoot(target, event.getHeadBox(), event.getBodyBox());
    }

    @EventHandler
    public void on(ShootEvent event) {
        if (!isState() || mc.world == null || mc.player == null) return;

        ESP esp = ESP.getInstance();
        if (esp != null && esp.isSaveShootEnabled()) return;

        long now = System.currentTimeMillis();
        if (now - lastCaptureTime < 150L) return;

        if (esp == null) return;
        var pair = esp.getPotentialTarget();
        CMPlayer target = pair.getRight();
        if (target != null) {
            captureShoot(target, target.getRealHeadBox(), target.getLerpedBodyBox());
        }
    }

    private void captureShoot(CMPlayer target, Box headBox, Box bodyBox) {
        long now = System.currentTimeMillis();
        lastCaptureTime = now;
        List<SavedPart> parts = CMModelCopyUtil.captureParts(target);
        Vec3d playerPos = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        recentShoots.put(target.getUuid(), new CachedShoot(parts, playerPos, headBox, bodyBox, now));
    }

    @EventHandler
    public void on(KillEvent event) {
        if (!isState() || mc.world == null || mc.player == null || event.target() == null) return;

        UUID uuid = event.target().getUuid();
        long now = System.currentTimeMillis();
        recentShoots.entrySet().removeIf(entry -> now - entry.getValue().timestamp() > SHOOT_WINDOW_MS);

        List<SavedPart> parts = null;
        Vec3d playerPos = null;
        Box headBox = null;
        Box bodyBox = null;

        ESP esp = ESP.getInstance();
        if (esp != null) {
            ESP.SavedShootData espData = esp.consumeRecentShootForKill(uuid, SHOOT_WINDOW_MS);
            if (espData != null) {
                parts = espData.parts();
                playerPos = espData.playerPos();
                headBox = espData.headBox();
                bodyBox = espData.bodyBox();
            }
        }

        if (parts == null && playerPos == null) {
            CachedShoot cached = recentShoots.remove(uuid);
            if (cached != null && now - cached.timestamp() <= SHOOT_WINDOW_MS) {
                parts = cached.parts();
                playerPos = cached.playerPos();
                headBox = cached.headBox();
                bodyBox = cached.bodyBox();
            }
        }

        if ((parts == null || parts.isEmpty()) && playerPos == null) {
            return;
        }

        spawnDissolveEffect(parts, playerPos, headBox, bodyBox, now);
    }

    private void spawnDissolveEffect(List<SavedPart> parts, Vec3d playerPos, Box headBox, Box bodyBox, long now) {
        int baseRgb = color.getColorNoAlpha() & 0x00FFFFFF;
        int count = particleCount.getInt();
        float force = scatterForce.getValue();
        long durationMs = (long) (dissolveTime.getValue() * 1000.0f);

        Vec3d center = resolveModelCenter(parts, playerPos, headBox, bodyBox);
        List<Vec3d> samplePoints = sampleModelSurfacePoints(parts, playerPos, headBox, bodyBox, count);

        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (Vec3d pt : samplePoints) {
            if (pt.y < minY) minY = pt.y;
            if (pt.y > maxY) maxY = pt.y;
        }
        double heightSpan = Math.max(0.1, maxY - minY);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<DissolveParticle> particles = new ArrayList<>(samplePoints.size());

        float minReleaseMs = Math.min(90.0f, durationMs * 0.08f);
        float maxReleaseMs = Math.min(380.0f, durationMs * 0.34f);

        for (Vec3d pt : samplePoints) {
            Vec3d outward = pt.subtract(center);
            double len = outward.length();
            if (len > 1e-4) {
                outward = outward.multiply(1.0 / len);
            } else {
                outward = new Vec3d(rng.nextDouble(-1, 1), rng.nextDouble(0.1, 1), rng.nextDouble(-1, 1)).normalize();
            }

            Vec3d swirl = new Vec3d(-outward.z, 0.0, outward.x);
            double speed = (0.18 + rng.nextDouble() * 0.34) * force;
            double swirlAmount = rng.nextDouble(-0.14, 0.14) * force;
            double upward = (0.14 + rng.nextDouble() * 0.22) * (0.45 + 0.55 * force);

            Vec3d targetVel = new Vec3d(
                    outward.x * speed + swirl.x * swirlAmount + rng.nextDouble(-0.07, 0.07) * force,
                    outward.y * speed * 0.4 + upward,
                    outward.z * speed + swirl.z * swirlAmount + rng.nextDouble(-0.07, 0.07) * force
            );

            float normalizedHeight = (float) ((pt.y - minY) / heightSpan);
            float releaseFactor = MathHelper.clamp((1.0f - normalizedHeight) * 0.45f + rng.nextFloat() * 0.55f, 0.0f, 1.0f);
            float releaseDelayMs = MathHelper.lerp(releaseFactor, minReleaseMs, maxReleaseMs);
            float fadeLifeMs = Math.max(350.0f, durationMs - releaseDelayMs);

            int particleRgb = shiftBrightness(baseRgb, 0.88f + rng.nextFloat() * 0.3f);
            float sizeScale = 0.72f + rng.nextFloat() * 0.5f;
            float phase = rng.nextFloat() * 6.2831853f;

            particles.add(new DissolveParticle(pt, targetVel, sizeScale, phase, releaseDelayMs, fadeLifeMs, particleRgb));
        }

        activeEffects.add(new DissolveEffect(particles, now, durationMs));
    }

    private Vec3d resolveModelCenter(List<SavedPart> parts, Vec3d playerPos, Box headBox, Box bodyBox) {
        if (bodyBox != null) {
            return bodyBox.getCenter();
        }
        if (headBox != null) {
            return headBox.getCenter().add(0.0, -0.5, 0.0);
        }
        if (parts != null && !parts.isEmpty()) {
            double sx = 0, sy = 0, sz = 0;
            for (SavedPart part : parts) {
                sx += part.pos().x;
                sy += part.pos().y;
                sz += part.pos().z;
            }
            return new Vec3d(sx / parts.size(), sy / parts.size() + 0.8, sz / parts.size());
        }
        return playerPos != null ? playerPos.add(0.0, 0.9, 0.0) : Vec3d.ZERO;
    }

    private List<Vec3d> sampleModelSurfacePoints(List<SavedPart> parts, Vec3d playerPos, Box headBox, Box bodyBox, int count) {
        List<Vec3d> points = new ArrayList<>(count);
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        List<SavedPart> validParts = new ArrayList<>();
        if (parts != null) {
            for (SavedPart part : parts) {
                if (part != null && part.quads() != null && !part.quads().isEmpty()) {
                    validParts.add(part);
                }
            }
        }

        if (!validParts.isEmpty()) {
            List<BakedQuad> allQuads = new ArrayList<>();
            List<SavedPart> quadOwners = new ArrayList<>();
            List<Double> cumulativeAreas = new ArrayList<>();
            double totalArea = 0.0;

            Vector4f v0 = new Vector4f();
            Vector4f v1 = new Vector4f();
            Vector4f v3 = new Vector4f();

            for (SavedPart part : validParts) {
                for (BakedQuad quad : part.quads()) {
                    if (quad == null) continue;
                    Vector3fc p0 = quad.getPosition(0);
                    Vector3fc p1 = quad.getPosition(1);
                    Vector3fc p3 = quad.getPosition(3);
                    if (p0 == null || p1 == null || p3 == null) continue;

                    v0.set(p0.x(), p0.y(), p0.z(), 1.0f);
                    v1.set(p1.x(), p1.y(), p1.z(), 1.0f);
                    v3.set(p3.x(), p3.y(), p3.z(), 1.0f);
                    part.localMatrix().transform(v0);
                    part.localMatrix().transform(v1);
                    part.localMatrix().transform(v3);

                    double e1x = v1.x - v0.x, e1y = v1.y - v0.y, e1z = v1.z - v0.z;
                    double e2x = v3.x - v0.x, e2y = v3.y - v0.y, e2z = v3.z - v0.z;
                    double cx = e1y * e2z - e1z * e2y;
                    double cy = e1z * e2x - e1x * e2z;
                    double cz = e1x * e2y - e1y * e2x;
                    double area = Math.sqrt(cx * cx + cy * cy + cz * cz);
                    if (area <= 1e-6) continue;

                    totalArea += area;
                    allQuads.add(quad);
                    quadOwners.add(part);
                    cumulativeAreas.add(totalArea);
                }
            }

            if (!allQuads.isEmpty() && totalArea > 0.0) {
                Vector4f tmp = new Vector4f();
                int quadCount = allQuads.size();
                for (int i = 0; i < count; i++) {
                    double targetArea = ((i + rng.nextDouble()) / (double) count) * totalArea;
                    int idx = java.util.Collections.binarySearch(cumulativeAreas, targetArea);
                    if (idx < 0) idx = -idx - 1;
                    if (idx >= quadCount) idx = quadCount - 1;

                    BakedQuad quad = allQuads.get(idx);
                    SavedPart part = quadOwners.get(idx);

                    Vector3fc p0 = quad.getPosition(0);
                    Vector3fc p1 = quad.getPosition(1);
                    Vector3fc p2 = quad.getPosition(2);
                    Vector3fc p3 = quad.getPosition(3);

                    float u = rng.nextFloat();
                    float v = rng.nextFloat();
                    float w0 = (1.0f - u) * (1.0f - v);
                    float w1 = u * (1.0f - v);
                    float w2 = u * v;
                    float w3 = (1.0f - u) * v;

                    float lx = p0.x() * w0 + p1.x() * w1 + p2.x() * w2 + p3.x() * w3;
                    float ly = p0.y() * w0 + p1.y() * w1 + p2.y() * w2 + p3.y() * w3;
                    float lz = p0.z() * w0 + p1.z() * w1 + p2.z() * w2 + p3.z() * w3;

                    tmp.set(lx, ly, lz, 1.0f);
                    part.localMatrix().transform(tmp);

                    points.add(new Vec3d(
                            part.pos().x + tmp.x,
                            part.pos().y + tmp.y,
                            part.pos().z + tmp.z
                    ));
                }
                return points;
            }
        }

        Box fallbackBox = bodyBox != null ? bodyBox : (headBox != null ? headBox : null);
        if (fallbackBox != null) {
            for (int i = 0; i < count; i++) {
                points.add(new Vec3d(
                        MathHelper.lerp(rng.nextDouble(), fallbackBox.minX, fallbackBox.maxX),
                        MathHelper.lerp(rng.nextDouble(), fallbackBox.minY, fallbackBox.maxY),
                        MathHelper.lerp(rng.nextDouble(), fallbackBox.minZ, fallbackBox.maxZ)
                ));
            }
            return points;
        }

        if (playerPos != null) {
            for (int i = 0; i < count; i++) {
                points.add(new Vec3d(
                        playerPos.x + rng.nextDouble(-0.3, 0.3),
                        playerPos.y + rng.nextDouble(0.1, 1.75),
                        playerPos.z + rng.nextDouble(-0.3, 0.3)
                ));
            }
        }
        return points;
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (!isState() || mc.world == null || mc.player == null || activeEffects.isEmpty()) return;

        long now = System.currentTimeMillis();
        MatrixStack matrices = e.getStack();
        Vec3d camPos = Render3D.lastCameraPos;
        float camYaw = mc.gameRenderer.getCamera().getYaw();
        float camPitch = mc.gameRenderer.getCamera().getPitch();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();
        net.minecraft.client.render.VertexConsumer haloBuf = immediate.getBuffer(ParticleRenderer.getGlowLayerNoDepth());
        net.minecraft.client.render.VertexConsumer coreBuf = immediate.getBuffer(ParticleRenderer.getGlowLayerSecondaryNoDepth());
        Matrix4f worldMat = matrices.peek().getPositionMatrix();
        rotMat.identity()
                .rotateY((float) Math.toRadians(-camYaw))
                .rotateX((float) Math.toRadians(camPitch));

        Iterator<DissolveEffect> iterator = activeEffects.iterator();
        while (iterator.hasNext()) {
            DissolveEffect effect = iterator.next();
            long elapsed = now - effect.startTime;
            if (elapsed >= effect.durationMs) {
                activeEffects.remove(effect);
                continue;
            }

            float dt = Math.min(0.05f, Math.max(0.001f, (now - effect.lastUpdateTime) / 1000.0f));
            effect.lastUpdateTime = now;

            renderParticles(haloBuf, coreBuf, worldMat, rotMat, workMat, effect, now, dt, camPos);
        }

        immediate.draw();
    }

    private void renderParticles(net.minecraft.client.render.VertexConsumer haloBuf,
                                 net.minecraft.client.render.VertexConsumer coreBuf,
                                 Matrix4f worldMat, Matrix4f rotMat, Matrix4f workMat,
                                 DissolveEffect effect, long now, float dt, Vec3d camPos) {
        float elapsedMs = (float) (now - effect.startTime);
        double drag = Math.exp(-1.6 * dt);
        float sizeSetting = particleSize.getValue();
        float timeSec = now / 1000.0f;

        for (DissolveParticle p : effect.particles) {
            float fadeIn = MathHelper.clamp(elapsedMs / 80.0f, 0.0f, 1.0f);
            float moveElapsedMs = elapsedMs - p.releaseDelayMs;

            float fadeOut = 1.0f;
            float moveProgress = 0.0f;

            if (moveElapsedMs > 0.0f) {
                moveProgress = MathHelper.clamp(moveElapsedMs / p.fadeLifeMs, 0.0f, 1.0f);
                if (moveProgress >= 1.0f) continue;

                float ageSec = moveElapsedMs / 1000.0f;
                float ramp = MathHelper.clamp(ageSec / 0.25f, 0.0f, 1.0f);
                double easeRamp = ramp * ramp;

                if (ageSec < 0.26f) {
                    p.vx = p.tvx * easeRamp;
                    p.vy = p.tvy * easeRamp;
                    p.vz = p.tvz * easeRamp;
                } else {
                    p.vx *= drag;
                    p.vy = (p.vy + 0.03 * dt) * drag;
                    p.vz *= drag;
                }

                p.px += p.vx * dt;
                p.py += p.vy * dt;
                p.pz += p.vz * dt;
                float inv = 1.0f - moveProgress;
                fadeOut = inv * inv;
            }

            float twinkle = 0.85f + 0.15f * MathHelper.sin(timeSec * 7.0f + p.phase);
            float alpha = fadeIn * fadeOut * twinkle;
            if (alpha <= 0.01f) continue;

            float relX = (float) (p.px - camPos.x);
            float relY = (float) (p.py - camPos.y);
            float relZ = (float) (p.pz - camPos.z);
            if (relX * relX + relY * relY + relZ * relZ > 4096.0f) continue;

            float scaleShrink = (0.8f + 0.2f * fadeIn) * (1.0f - moveProgress * 0.45f);
            float coreSize = 0.055f * sizeSetting * p.sizeScale * scaleShrink;
            float haloSize = 0.155f * sizeSetting * p.sizeScale * scaleShrink;

            workMat.set(worldMat).translate(relX, relY, relZ).mul(rotMat);

            int haloAlpha = Math.min(255, Math.max(0, (int) (72.0f * alpha)));
            int coreAlpha = Math.min(255, Math.max(0, (int) (185.0f * alpha)));

            ParticleRenderer.drawGlow(haloBuf, workMat, p.colorRgb, haloAlpha, haloSize);
            ParticleRenderer.drawGlow(coreBuf, workMat, 0xFFFFFF, coreAlpha, coreSize);
        }
    }

    private static int shiftBrightness(int rgb, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }
}
