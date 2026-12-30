package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.*;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.math.Projection;
import ezdlc.util.ray.AngleConnection;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.util.render.Render2D;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.awt.*;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

public class HitCross extends ModuleStructure {
    public static HitCross getInstance() {
        return Instance.get(HitCross.class);
    }

    private long lastHitTime = -1;
    private long lastKillTime = -1;
    private long lastShootTime = -1;
    private Vec3d lastShootStart = null;
    private Vec3d lastShootDir = null;
    private final List<WorldHit> worldHits = new CopyOnWriteArrayList<>();

    private static class WorldHit {
        final Vec3d pos;
        final CMPlayer target;
        long time;
        boolean isKill;

        WorldHit(Vec3d pos, CMPlayer target, long time, boolean isKill) {
            this.pos = pos;
            this.target = target;
            this.time = time;
            this.isKill = isKill;
        }
    }

    BooleanSetting worldMode = new BooleanSetting("World", "Render hitcross in world at hit position")
            .setValue(false);

    SliderSettings crosshairWidth = new SliderSettings("Crosshair Width", "Line thickness")
            .range(1, 5)
            .setValue(1);

    SliderSettings crosshairLength = new SliderSettings("Crosshair Length", "Beam length")
            .range(5, 50)
            .setValue(25);

    BooleanSetting glow = new BooleanSetting("Glow", "Add glow effect to hitcross")
            .setValue(true);

    SliderSettings glowSize = new SliderSettings("Glow Size", "Glow spread size")
            .range(2, 16)
            .setValue(6)
            .visible(glow::isValue);

    BooleanSetting rotation = new BooleanSetting("Rotation", "Rotate crosshair on hit")
            .setValue(false);

    SliderSettings rotationSpeed = new SliderSettings("Rotation Speed", "Rotation speed (1–10)")
            .range(1, 10)
            .setValue(5)
            .visible(() -> rotation.isValue());

    ColorSetting hitColor = new ColorSetting("Hit Color", "Crosshair color on hit")
            .setColor(Color.WHITE.getRGB());

    SliderSettings hitDuration = new SliderSettings("Hit Duration", "Hit effect duration (ms)")
            .range(100, 5000)
            .setValue(300);

    ColorSetting killColor = new ColorSetting("Kill Color", "Crosshair color on kill")
            .setColor(new Color(255, 60, 60).getRGB());

    SliderSettings killDuration = new SliderSettings("Kill Duration", "Kill effect duration (ms)")
            .range(100, 5000)
            .setValue(500);

    ButtonSetting preview = new ButtonSetting("Preview", "Show a preview of the hit cross")
            .setButtonName("Preview")
            .setRunnable(() -> {
                long now = System.currentTimeMillis();
                lastKillTime = now;
                if (worldMode.isValue() && mc.player != null) {
                    Vec3d previewPos = mc.player.getEyePos().add(mc.player.getRotationVector().multiply(3.0));
                    worldHits.add(new WorldHit(previewPos, null, now, true));
                }
            });

    public HitCross() {
        super("HitCross", "Crosshair on hit and kill", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("General Settings"),
                worldMode, crosshairWidth, crosshairLength, glow, glowSize,
                new SeparatorSetting("Animation"),
                rotation, rotationSpeed,
                new SeparatorSetting("Hit"),
                hitColor, hitDuration,
                new SeparatorSetting("Kill"),
                killColor, killDuration,
                preview
        );
    }

    @Override
    public void deactivate() {
        lastHitTime = -1;
        lastKillTime = -1;
        lastShootTime = -1;
        lastShootStart = null;
        lastShootDir = null;
        worldHits.clear();
    }

    @EventHandler
    public void onShoot(ShootEvent e) {
        if (!isState() || mc.player == null || e.isCancelled()) return;
        lastShootTime = System.currentTimeMillis();
        lastShootStart = mc.player.getEyePos();
        lastShootDir = AngleConnection.getVectorFromRotation(e.getYaw(), e.getPitch());
    }

    @EventHandler
    public void onHit(HitEvent e) {
        if (!isState() || mc.player == null) return;
        long now = System.currentTimeMillis();
        lastHitTime = now;

        if (worldMode.isValue()) {
            Vec3d hitPos = resolveHitPosition(e.target(), now);
            if (hitPos != null) {
                worldHits.add(new WorldHit(hitPos, e.target(), now, false));
            }
        }
    }

    @EventHandler
    public void onKill(KillEvent e) {
        if (!isState()) return;
        long now = System.currentTimeMillis();
        lastKillTime = now;

        if (worldMode.isValue()) {
            WorldHit matched = null;
            for (int i = worldHits.size() - 1; i >= 0; i--) {
                WorldHit hit = worldHits.get(i);
                if (now - hit.time <= 250 && (e.target() == null || hit.target == e.target())) {
                    matched = hit;
                    break;
                }
            }
            if (matched != null) {
                matched.isKill = true;
                matched.time = now;
            } else {
                Vec3d hitPos = resolveHitPosition(e.target(), now);
                if (hitPos != null) {
                    worldHits.add(new WorldHit(hitPos, e.target(), now, true));
                }
            }
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!isState()) return;

        if (worldMode.isValue()) {
            if (worldHits.isEmpty() || mc.player == null || mc.world == null) return;
            long now = System.currentTimeMillis();
            for (WorldHit hit : worldHits) {
                long duration = (long) (hit.isKill ? killDuration.getValue() : hitDuration.getValue());
                if (now - hit.time > duration) {
                    worldHits.remove(hit);
                    continue;
                }
                if (!isInFrontOfCamera(hit.pos)) continue;
                Vec3d screenPos = Projection.worldSpaceToScreenSpace(hit.pos);
                if (screenPos.z <= 0 || screenPos.z >= 1) continue;
                drawCross((float) screenPos.x, (float) screenPos.y, hit.time, hit.isKill);
            }
            return;
        }

        boolean hitActive = isHitActive();
        boolean killActive = isKillActive();

        if (!hitActive && !killActive) return;

        long startTime = killActive ? lastKillTime : lastHitTime;
        float progress = killActive ? getKillProgress() : getHitProgress();
        if (progress >= 1f) {
            if (killActive) lastKillTime = -1;
            else lastHitTime = -1;
            return;
        }

        float w = Render2D.getFixedScaledWidth();
        float h = Render2D.getFixedScaledHeight();
        float cx = w / 2f + 0.25f;
        float cy = h / 2f;
        drawCross(cx, cy, startTime, killActive);
    }

    private void drawCross(float cx, float cy, long startTime, boolean isKill) {
        long duration = (long) (isKill ? killDuration.getValue() : hitDuration.getValue());
        long elapsed = System.currentTimeMillis() - startTime;
        float progress = Math.min(1f, (float) elapsed / Math.max(1L, duration));
        if (progress >= 1f) return;

        int color = isKill ? killColor.getColor() : hitColor.getColor();
        float alpha = computeAlpha(progress);
        int alphaInt = (int) (alpha * 255);
        if (alphaInt <= 0) return;
        int finalColor = ColorUtil.setAlpha(color, alphaInt);

        float w = Render2D.getFixedScaledWidth();
        float h = Render2D.getFixedScaledHeight();
        int thickness = crosshairWidth.getInt();
        int innerGap = thickness + 2;
        float lenFactor = crosshairLength.getInt() / 25f;
        float minSide = Math.min(w, h);
        int armLength = Math.min((int) (22 * lenFactor), Math.max(innerGap + 1, (int) (minSide * 0.02f * lenFactor)));
        float halfT = thickness / 2f;

        float rotationAngle = 0f;
        if (rotation.isValue()) {
            rotationAngle = (elapsed * rotationSpeed.getValue() * 0.01f) % (float) (Math.PI * 2);
        }

        float cos = (float) Math.cos(rotationAngle);
        float sin = (float) Math.sin(rotationAngle);

        float d1x = cos - sin;
        float d1y = sin + cos;
        float d2x = cos + sin;
        float d2y = sin - cos;

        if (glow.isValue()) {
            int glowAlpha = Math.max(1, (int) (alphaInt * 0.35f));
            int glowColor = ColorUtil.setAlpha(color, glowAlpha);
            float spread = glowSize.getValue();
            float glowStep = Math.max(2.5f, (armLength - innerGap) / 3.0f);
            for (float t = innerGap; t <= armLength; t += glowStep) {
                drawArmShadows(cx, cy, t, thickness, halfT, d1x, d1y, d2x, d2y, spread, glowColor);
            }
        }

        float step = Math.max(0.65f, thickness * 0.65f);
        for (float t = innerGap; t <= armLength; t += step) {
            drawArmRects(cx, cy, t, thickness, halfT, d1x, d1y, d2x, d2y, finalColor);
        }
    }

    private void drawArmRects(float cx, float cy, float t, int thickness, float halfT,
                              float d1x, float d1y, float d2x, float d2y, int color) {
        float ox1 = t * d1x;
        float oy1 = t * d1y;
        Render2D.rect(cx + ox1 - halfT, cy + oy1 - halfT, thickness, thickness, color);
        Render2D.rect(cx - ox1 - halfT, cy - oy1 - halfT, thickness, thickness, color);

        float ox2 = t * d2x;
        float oy2 = t * d2y;
        Render2D.rect(cx + ox2 - halfT, cy + oy2 - halfT, thickness, thickness, color);
        Render2D.rect(cx - ox2 - halfT, cy - oy2 - halfT, thickness, thickness, color);
    }

    private void drawArmShadows(float cx, float cy, float t, int thickness, float halfT,
                                float d1x, float d1y, float d2x, float d2y, float spread, int color) {
        float radius = thickness * 0.5f;
        float ox1 = t * d1x;
        float oy1 = t * d1y;
        Render2D.shadow(cx + ox1 - halfT, cy + oy1 - halfT, thickness, thickness, radius, spread, color);
        Render2D.shadow(cx - ox1 - halfT, cy - oy1 - halfT, thickness, thickness, radius, spread, color);

        float ox2 = t * d2x;
        float oy2 = t * d2y;
        Render2D.shadow(cx + ox2 - halfT, cy + oy2 - halfT, thickness, thickness, radius, spread, color);
        Render2D.shadow(cx - ox2 - halfT, cy - oy2 - halfT, thickness, thickness, radius, spread, color);
    }

    private Vec3d resolveHitPosition(CMPlayer target, long now) {
        Vec3d rayStart = null;
        Vec3d rayDir = null;

        BulletTracer bulletTracer = BulletTracer.getInstance();
        if (bulletTracer != null && bulletTracer.hasTracerForShot(lastShootTime)) {
            Vec3d[] segment = bulletTracer.getLatestTracerSegment();
            if (segment != null && segment[0] != null && segment[1] != null) {
                Vec3d delta = segment[1].subtract(segment[0]);
                if (delta.lengthSquared() > 1e-6) {
                    rayStart = segment[0];
                    rayDir = delta.normalize();
                }
            }
        }

        if ((rayStart == null || rayDir == null)
                && lastShootStart != null && lastShootDir != null && now - lastShootTime <= 600) {
            rayStart = lastShootStart;
            rayDir = lastShootDir.normalize();
        }

        if (rayStart == null || rayDir == null) return null;

        Vec3d rayEnd = rayStart.add(rayDir.multiply(128.0));

        if (target != null) {
            Vec3d exact = raycastPlayer(target, rayStart, rayEnd);
            if (exact != null) return exact;

            Vec3d center = getPlayerCenter(target);
            if (center != null) {
                double t = Math.max(0.0, center.subtract(rayStart).dotProduct(rayDir));
                return rayStart.add(rayDir.multiply(t));
            }
            return null;
        }

        Vec3d bestHit = null;
        double bestDistSq = Double.MAX_VALUE;
        for (CMPlayer player : Initialization.getInstance().getManager().getCmData().getPlayers()) {
            if (!player.isAlive() || player.isTeammate()) continue;
            Vec3d hit = raycastPlayer(player, rayStart, rayEnd);
            if (hit != null) {
                double distSq = hit.squaredDistanceTo(rayStart);
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    bestHit = hit;
                }
            }
        }
        return bestHit;
    }

    private Vec3d raycastPlayer(CMPlayer player, Vec3d rayStart, Vec3d rayEnd) {
        Vec3d closest = null;
        double closestDistSq = Double.MAX_VALUE;

        List<ModelHitbox> hitboxes = player.getHitboxes(true);
        if (hitboxes != null) {
            for (ModelHitbox hitbox : hitboxes) {
                Optional<Vec3d> hit = hitbox.raycast(rayStart, rayEnd);
                if (hit.isPresent()) {
                    double distSq = hit.get().squaredDistanceTo(rayStart);
                    if (distSq < closestDistSq) {
                        closestDistSq = distSq;
                        closest = hit.get();
                    }
                }
            }
        }

        if (closest == null && player.getLerpedFullBodyBox() != null) {
            Optional<Vec3d> hit = player.getLerpedFullBodyBox().raycast(rayStart, rayEnd);
            if (hit.isPresent()) {
                closest = hit.get();
            }
        }

        return closest;
    }

    private Vec3d getPlayerCenter(CMPlayer player) {
        Box fullBox = player.getLerpedFullBodyBox();
        if (fullBox != null) return fullBox.getCenter();
        Vec3d pos = player.getLerpedPos() != null ? player.getLerpedPos() : player.getPos();
        return pos != null ? pos.add(0, 0.9, 0) : null;
    }

    private boolean isInFrontOfCamera(Vec3d pos) {
        if (mc.gameRenderer == null || mc.gameRenderer.getCamera() == null) return false;
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cameraPos = camera.getCameraPos();
        Vec3d lookVec = new Vec3d(camera.getHorizontalPlane());
        return pos.subtract(cameraPos).dotProduct(lookVec) > 0;
    }

    private boolean isHitActive() {
        return lastHitTime >= 0 && System.currentTimeMillis() - lastHitTime <= (long) hitDuration.getValue();
    }

    private boolean isKillActive() {
        return lastKillTime >= 0 && System.currentTimeMillis() - lastKillTime <= (long) killDuration.getValue();
    }

    private float getHitProgress() {
        if (lastHitTime < 0) return 1f;
        long elapsed = System.currentTimeMillis() - lastHitTime;
        return Math.min(1f, (float) elapsed / (long) hitDuration.getValue());
    }

    private float getKillProgress() {
        if (lastKillTime < 0) return 1f;
        long elapsed = System.currentTimeMillis() - lastKillTime;
        return Math.min(1f, (float) elapsed / (long) killDuration.getValue());
    }

    private float computeAlpha(float progress) {
        float alpha;
        if (progress < 0.2f) {
            alpha = progress / 0.2f;
        } else {
            alpha = 1.0f - ((progress - 0.2f) / 0.8f);
        }
        return Math.max(0f, Math.min(1f, alpha)) * 0.9f;
    }
}