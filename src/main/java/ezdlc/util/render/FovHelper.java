package ezdlc.util.render;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.render.AspectRatio;
import ezdlc.util.ray.MathAngle;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

public class FovHelper implements IMinecraft {
    private float fovAnim = 0f;
    private long lastFovAnimTime = System.currentTimeMillis();
    private float fovSmoothOffsetX = 0f;
    private float fovSmoothOffsetY = 0f;
    private long lastFovRecoilFrameTime = 0;

    public void reset() {
        fovAnim = 0f;
        fovSmoothOffsetX = 0f;
        fovSmoothOffsetY = 0f;
        lastFovRecoilFrameTime = 0;
    }

    public void resetOffset() {
        fovSmoothOffsetX = 0f;
        fovSmoothOffsetY = 0f;
        lastFovRecoilFrameTime = 0;
    }

    public void render(boolean targetVisible, float fovValue, int fovColorValue) {
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFovAnimTime) / 1000f, 0.1f);
        lastFovAnimTime = now;

        float target = targetVisible ? 1.0f : 0.0f;
        float speed = target == 0f ? 14f : 10f;
        fovAnim += (target - fovAnim) * Math.min(1f, speed * dt);
        if (target == 0f && fovAnim < 0.001f) fovAnim = 0f;

        if (fovAnim <= 0.001f) {
            resetOffset();
            return;
        }

        float screenWidth = Render2D.getFixedScaledWidth();
        float screenHeight = Render2D.getFixedScaledHeight();
        float gameFov = Initialization.getInstance().getManager().getCmData().getGameFov();

        if (gameFov <= 0) {
            resetOffset();
            return;
        }

        double fovRadians = Math.toRadians(fovValue);
        double gameFovRadians = Math.toRadians(gameFov);

        int baseRadius = (int) ((screenHeight / 2.0) * Math.tan(fovRadians / 2.0) / Math.tan(gameFovRadians / 2.0));
        if (baseRadius <= 0) return;

        float eased = 1.0f - (float) Math.pow(1.0 - fovAnim, 3);
        float radius = baseRadius * (0.90f + 0.10f * eased);

        AspectRatio aspectRatio = AspectRatio.getInstance();
        double windowAspect = screenWidth / (double) screenHeight;
        double aspect = (aspectRatio != null && aspectRatio.isState())
                ? aspectRatio.getAspectRatio()
                : windowAspect;
        float scaleX = (float) (windowAspect / aspect);
        float radiusX = radius * scaleX;

        int baseAlpha = (fovColorValue >>> 24) & 0xFF;
        if (baseAlpha == 0) baseAlpha = 255;
        int alpha = Math.round(baseAlpha * eased);
        int finalColor = (alpha << 24) | (fovColorValue & 0x00FFFFFF);

        NoRecoil nr = NoRecoil.getInstance();
        boolean hasActiveRecoil = nr != null && !nr.getSilentAim().isValue() && nr.isControlling();

        float targetOffsetX = 0f;
        float targetOffsetY = 0f;

        if (hasActiveRecoil) {
            double verticalFovRad = Math.toRadians(gameFov);
            double horizontalFovRad = 2 * Math.atan(aspect * Math.tan(verticalFovRad / 2));

            targetOffsetX = (float) ((screenWidth / 2.0) * Math.tan(Math.toRadians(nr.getTotalRecoilYaw())) / Math.tan(horizontalFovRad / 2));
            targetOffsetY = (float) -((screenHeight / 2.0) * Math.tan(Math.toRadians(nr.getTotalRecoilPitch())) / Math.tan(verticalFovRad / 2));
        }

        long nowNano = System.nanoTime();
        float recoilDt = lastFovRecoilFrameTime > 0 ? (nowNano - lastFovRecoilFrameTime) / 1_000_000_000.0f : 1.0f / 60.0f;
        lastFovRecoilFrameTime = nowNano;
        if (recoilDt > 0.1f) recoilDt = 0.1f;

        float recoilSpeed = hasActiveRecoil ? 24.0f : 16.0f;
        float factor = 1.0f - (float) Math.exp(-recoilSpeed * recoilDt);
        fovSmoothOffsetX += (targetOffsetX - fovSmoothOffsetX) * factor;
        fovSmoothOffsetY += (targetOffsetY - fovSmoothOffsetY) * factor;

        if (!hasActiveRecoil && Math.abs(fovSmoothOffsetX) < 0.05f && Math.abs(fovSmoothOffsetY) < 0.05f) {
            resetOffset();
        }

        float drawCenterX = screenWidth / 2 + fovSmoothOffsetX;
        float drawCenterY = screenHeight / 2 - fovSmoothOffsetY;

        if (drawCenterX < -radiusX || drawCenterX > screenWidth + radiusX ||
                drawCenterY < -radius || drawCenterY > screenHeight + radius) {
            return;
        }

        if (Math.abs(scaleX - 1.0f) < 0.001f) {
            Render2D.outline(drawCenterX - radius, drawCenterY - radius, radius * 2, radius * 2, 0.7f, finalColor, radius);
        } else {
            Matrix4f matrix = Render2D.createProjection()
                    .translate(drawCenterX, drawCenterY, 0.0f)
                    .scale(scaleX, 1.0f, 1.0f)
                    .translate(-drawCenterX, -drawCenterY, 0.0f);
            Render2D.arc(matrix, drawCenterX - radius, drawCenterY - radius, radius * 2, 0.7f, 360.0f, 0.0f, finalColor, false);
        }
    }

    public static Vec3d getRecoilLookVec() {
        if (mc.player == null) return Vec3d.ZERO;

        NoRecoil nr = NoRecoil.getInstance();
        if (nr != null && nr.isState() && nr.isControlling() && !nr.getSilentAim().isValue()) {
            float recoilYaw = nr.getTotalRecoilYaw();
            float recoilPitch = nr.getTotalRecoilPitch();

            float yawRad = (float) Math.toRadians(mc.player.getYaw() - recoilYaw);
            float pitchRad = (float) Math.toRadians(mc.player.getPitch() - recoilPitch);
            return new Vec3d(
                    -MathHelper.sin(yawRad) * MathHelper.cos(pitchRad),
                    -MathHelper.sin(pitchRad),
                    MathHelper.cos(yawRad) * MathHelper.cos(pitchRad)
            ).normalize();
        }

        return mc.player.getRotationVector();
    }

    public static double getAngleToPlayer(CMPlayer player, Vec3d lookVec) {
        if (mc.player == null || player == null || lookVec == null) return Double.MAX_VALUE;
        double lookLenSq = lookVec.lengthSquared();
        if (lookLenSq < 1e-12) return Double.MAX_VALUE;
        Vec3d normLook = lookLenSq == 1.0 ? lookVec : lookVec.multiply(1.0 / Math.sqrt(lookLenSq));

        Vec3d eye = mc.player.getEyePos();
        double minAngle = Double.MAX_VALUE;

        Vec3d head = ShootExecutor.getEffectiveHeadCenter(player);
        if (head != null) {
            minAngle = Math.min(minAngle, angleToPoint(eye, normLook, head));
        }

        List<ModelHitbox> hitboxes = player.getHitboxes(true);
        if (hitboxes == null || hitboxes.isEmpty()) {
            hitboxes = ezdlc.countermine.model.ModelHitboxCalculator.calculateHitboxes(player, ezdlc.countermine.combat.PenetrationUtil.ALL_POINTS, true);
        }
        if (hitboxes != null) {
            for (ModelHitbox hb : hitboxes) {
                if (hb != null && hb.getAabb() != null) {
                    minAngle = Math.min(minAngle, angleToBox(eye, normLook, hb.getAabb()));
                }
            }
        }

        return minAngle;
    }

    private static double angleToBox(Vec3d eye, Vec3d normLook, Box box) {
        Vec3d center = box.getCenter();
        double t = Math.max(0.0, center.subtract(eye).dotProduct(normLook));
        Vec3d rayPoint = eye.add(normLook.multiply(t));
        Vec3d closest = new Vec3d(
                MathHelper.clamp(rayPoint.x, box.minX, box.maxX),
                MathHelper.clamp(rayPoint.y, box.minY, box.maxY),
                MathHelper.clamp(rayPoint.z, box.minZ, box.maxZ)
        );
        return angleToPoint(eye, normLook, closest);
    }

    private static double angleToPoint(Vec3d eye, Vec3d normLook, Vec3d point) {
        Vec3d diff = point.subtract(eye);
        double lenSq = diff.lengthSquared();
        if (lenSq < 1e-10) return 0.0;
        Vec3d dir = diff.multiply(1.0 / Math.sqrt(lenSq));
        return Math.toDegrees(Math.acos(MathHelper.clamp(dir.dotProduct(normLook), -1.0, 1.0)));
    }

    public static double getAngleToPlayer(CMPlayer player) {
        return getAngleToPlayer(player, MathAngle.cameraAngle().toVector());
    }

    public static boolean isPlayerInFov(CMPlayer player, float fovValue) {
        if (mc.player == null || player == null) return false;
        return getAngleToPlayer(player, getRecoilLookVec()) <= fovValue;
    }
}
