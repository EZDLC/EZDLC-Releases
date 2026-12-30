package ezdlc.util.math;

import ezdlc.countermine.model.ModelUtil;
import ezdlc.IMinecraft;
import ezdlc.countermine.core.CMData;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.MathAngle;
import ezdlc.util.render.Render3D;
import lombok.experimental.UtilityClass;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.*;

import java.lang.Math;

@UtilityClass
public class Projection implements IMinecraft {

    private static final double NEAR_PLANE = 0.05;
    private static final int[][] BOX_EDGES = {
            {0, 1}, {0, 2}, {1, 3}, {2, 3},
            {4, 5}, {4, 6}, {5, 7}, {6, 7},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private static final Matrix4f SCRATCH_MAT4F = new Matrix4f();
    private static final Matrix4f SCRATCH_PROJ_MAT4F = new Matrix4f();
    private static final Matrix4f SCRATCH_VIEW_MAT4F = new Matrix4f();
    private static final Vector3f SCRATCH_VEC3F = new Vector3f();
    private static final Vector4f SCRATCH_VEC4F = new Vector4f();
    private static final int[] SCRATCH_VIEWPORT = new int[4];

    private static final Matrix4d SCRATCH_WORLD_SPACE = new Matrix4d();
    private static final Matrix4d SCRATCH_COMBINED = new Matrix4d();
    private static final Matrix4d SCRATCH_MODEL_D = new Matrix4d();

    private static final double[] CLIP_X = new double[8];
    private static final double[] CLIP_Y = new double[8];
    private static final double[] CLIP_Z = new double[8];
    private static final double[] CLIP_W = new double[8];
    private static final double[] VIEW_Z = new double[8];

    public Vec3d worldSpaceToScreenSpace(Vec3d pos) {
        Camera camera = mc.getEntityRenderDispatcher().camera;
        if (camera == null) return Vec3d.ZERO;

        int fbWidth = mc.getWindow().getFramebufferWidth();
        int fbHeight = mc.getWindow().getFramebufferHeight();
        SCRATCH_VIEWPORT[0] = 0;
        SCRATCH_VIEWPORT[1] = 0;
        SCRATCH_VIEWPORT[2] = fbWidth;
        SCRATCH_VIEWPORT[3] = fbHeight;

        double deltaX = pos.x - camera.getCameraPos().x;
        double deltaY = pos.y - camera.getCameraPos().y;
        double deltaZ = pos.z - camera.getCameraPos().z;

        SCRATCH_VEC4F.set((float) deltaX, (float) deltaY, (float) deltaZ, 1.0F);
        SCRATCH_VEC4F.mul(Render3D.lastWorldSpaceMatrix);

        SCRATCH_PROJ_MAT4F.set(Render3D.lastProjMat);
        SCRATCH_MAT4F.set(Render3D.lastModMat);

        SCRATCH_PROJ_MAT4F.mul(SCRATCH_MAT4F).project(
                SCRATCH_VEC4F.x(), SCRATCH_VEC4F.y(), SCRATCH_VEC4F.z(),
                SCRATCH_VIEWPORT, SCRATCH_VEC3F
        );

        double scale = mc.getWindow().getScaleFactor();
        return new Vec3d(
                SCRATCH_VEC3F.x / scale,
                (fbHeight - SCRATCH_VEC3F.y) / scale,
                SCRATCH_VEC3F.z
        );
    }

    private static void setMatrix4d(Matrix4d out, Matrix4f mat) {
        out.set(
                mat.m00(), mat.m01(), mat.m02(), mat.m03(),
                mat.m10(), mat.m11(), mat.m12(), mat.m13(),
                mat.m20(), mat.m21(), mat.m22(), mat.m23(),
                mat.m30(), mat.m31(), mat.m32(), mat.m33()
        );
    }

    private double getViewZ(Vec3d pos, Vec3d cameraPos) {
        double dx = pos.x - cameraPos.x;
        double dy = pos.y - cameraPos.y;
        double dz = pos.z - cameraPos.z;
        Matrix4f ws = Render3D.lastWorldSpaceMatrix;
        double vz = ws.m02() * dx + ws.m12() * dy + ws.m22() * dz + ws.m32();
        return -vz;
    }

    public static double getDistanceToGround() {
        if (mc.player == null || mc.world == null) return 256;
        for (double y = mc.player.getY(); y > 0; y -= 0.1) {
            if (!mc.world.getBlockState(mc.player.getBlockPos().down((int) ((mc.player.getY() - y) + 1))).isAir()) {
                return mc.player.getY() - y;
            }
        }
        return 256;
    }

    public Vec3d interpolate(Entity entity) {
        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        return entity.getLerpedPos(tickDelta);
    }

    public Vec3d interpolate(Entity entity, float tickDelta) {
        return entity.getLerpedPos(tickDelta);
    }

    public Vector4d getVector4D(Entity ent) {
        return getVector4D(ent, mc.getRenderTickCounter().getTickProgress(true));
    }

    public Vector4d getVector4D(Vec3d position, Box boundingBox) {
        if (position == null || boundingBox == null) return null;
        return projectBoxToScreen(boundingBox.offset(position));
    }

    public Vector4d getVector4D(Entity ent, float tickDelta) {
        if (ent == null) return null;
        Vec3d interp = ent.getLerpedPos(tickDelta);
        Vec3d entityPos = ent.getEntityPos();

        Box box = null;
        if (ent instanceof DisplayEntity.ItemDisplayEntity display) box = ModelUtil.getVisualBBox(display);
        if (box == null) box = ent.getBoundingBox().offset(interp.subtract(entityPos));

        return projectBoxToScreen(box);
    }

    private static Vector4d projectBoxToScreen(Box box) {
        Camera camera = mc.getEntityRenderDispatcher().camera;
        if (camera == null) return null;

        Vec3d cameraPos = camera.getCameraPos();
        double centerX = (box.minX + box.maxX) * 0.5 - cameraPos.x;
        double centerY = (box.minY + box.maxY) * 0.5 - cameraPos.y;
        double centerZ = (box.minZ + box.maxZ) * 0.5 - cameraPos.z;
        Matrix4f ws = Render3D.lastWorldSpaceMatrix;
        double centerViewZ = -(ws.m02() * centerX + ws.m12() * centerY + ws.m22() * centerZ + ws.m32());
        if (centerViewZ < -5.0) {
            return null;
        }

        int fbWidth = mc.getWindow().getFramebufferWidth();
        int fbHeight = mc.getWindow().getFramebufferHeight();
        double scale = mc.getWindow().getScaleFactor();
        double screenW = mc.getWindow().getScaledWidth();
        double screenH = mc.getWindow().getScaledHeight();

        setMatrix4d(SCRATCH_WORLD_SPACE, Render3D.lastWorldSpaceMatrix);
        setMatrix4d(SCRATCH_COMBINED, Render3D.lastProjMat);
        setMatrix4d(SCRATCH_MODEL_D, Render3D.lastModMat);
        SCRATCH_COMBINED.mul(SCRATCH_MODEL_D);

        double dx0 = box.minX - cameraPos.x;
        double dy0 = box.minY - cameraPos.y;
        double dz0 = box.minZ - cameraPos.z;
        double dx1 = box.maxX - cameraPos.x;
        double dy1 = box.maxY - cameraPos.y;
        double dz1 = box.maxZ - cameraPos.z;

        double m00 = SCRATCH_COMBINED.m00(), m10 = SCRATCH_COMBINED.m10(), m20 = SCRATCH_COMBINED.m20(), m30 = SCRATCH_COMBINED.m30();
        double m01 = SCRATCH_COMBINED.m01(), m11 = SCRATCH_COMBINED.m11(), m21 = SCRATCH_COMBINED.m21(), m31 = SCRATCH_COMBINED.m31();
        double m02 = SCRATCH_COMBINED.m02(), m12 = SCRATCH_COMBINED.m12(), m22 = SCRATCH_COMBINED.m22(), m32 = SCRATCH_COMBINED.m32();
        double m03 = SCRATCH_COMBINED.m03(), m13 = SCRATCH_COMBINED.m13(), m23 = SCRATCH_COMBINED.m23(), m33 = SCRATCH_COMBINED.m33();

        double w00 = SCRATCH_WORLD_SPACE.m00(), w10 = SCRATCH_WORLD_SPACE.m10(), w20 = SCRATCH_WORLD_SPACE.m20(), w30 = SCRATCH_WORLD_SPACE.m30();
        double w01 = SCRATCH_WORLD_SPACE.m01(), w11 = SCRATCH_WORLD_SPACE.m11(), w21 = SCRATCH_WORLD_SPACE.m21(), w31 = SCRATCH_WORLD_SPACE.m31();
        double w02 = SCRATCH_WORLD_SPACE.m02(), w12 = SCRATCH_WORLD_SPACE.m12(), w22 = SCRATCH_WORLD_SPACE.m22(), w32 = SCRATCH_WORLD_SPACE.m32();

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        int visibleCount = 0;

        for (int i = 0; i < 8; i++) {
            double x = (i & 2) == 0 ? dx0 : dx1;
            double y = (i & 4) == 0 ? dy0 : dy1;
            double z = (i & 1) == 0 ? dz0 : dz1;

            double vx = w00 * x + w10 * y + w20 * z + w30;
            double vy = w01 * x + w11 * y + w21 * z + w31;
            double vz = w02 * x + w12 * y + w22 * z + w32;

            double cx = m00 * vx + m10 * vy + m20 * vz + m30;
            double cy = m01 * vx + m11 * vy + m21 * vz + m31;
            double cz = m02 * vx + m12 * vy + m22 * vz + m32;
            double cw = m03 * vx + m13 * vy + m23 * vz + m33;
            double viewZ = -vz;

            CLIP_X[i] = cx;
            CLIP_Y[i] = cy;
            CLIP_Z[i] = cz;
            CLIP_W[i] = cw;
            VIEW_Z[i] = viewZ;

            if (viewZ > NEAR_PLANE) {
                visibleCount++;
                double sx, sy;
                if (Math.abs(cw) < 1e-14) {
                    sx = fbWidth / scale / 2.0;
                    sy = fbHeight / scale / 2.0;
                } else {
                    double invW = 1.0 / cw;
                    sx = (cx * invW * 0.5 + 0.5) * fbWidth / scale;
                    sy = (fbHeight - (cy * invW * 0.5 + 0.5) * fbHeight) / scale;
                }
                double px = clampScreenX(sx, screenW);
                double py = clampScreenY(sy, screenH);
                if (px < minX) minX = px;
                if (py < minY) minY = py;
                if (px > maxX) maxX = px;
                if (py > maxY) maxY = py;
            }
        }

        for (int[] edge : BOX_EDGES) {
            int i0 = edge[0];
            int i1 = edge[1];
            double vz0 = VIEW_Z[i0];
            double vz1 = VIEW_Z[i1];
            boolean v0 = vz0 > NEAR_PLANE;
            boolean v1 = vz1 > NEAR_PLANE;

            if (v0 != v1) {
                double denom = vz1 - vz0;
                if (Math.abs(denom) < 1e-14) continue;

                double t = (NEAR_PLANE - vz0) / denom;
                if (t < 0.0) t = 0.0;
                else if (t > 1.0) t = 1.0;

                double cx = CLIP_X[i0] + t * (CLIP_X[i1] - CLIP_X[i0]);
                double cy = CLIP_Y[i0] + t * (CLIP_Y[i1] - CLIP_Y[i0]);
                double cw = CLIP_W[i0] + t * (CLIP_W[i1] - CLIP_W[i0]);

                double sx, sy;
                if (Math.abs(cw) < 1e-14) {
                    sx = fbWidth / scale / 2.0;
                    sy = fbHeight / scale / 2.0;
                } else {
                    double invW = 1.0 / cw;
                    sx = (cx * invW * 0.5 + 0.5) * fbWidth / scale;
                    sy = (fbHeight - (cy * invW * 0.5 + 0.5) * fbHeight) / scale;
                }
                double px = clampScreenX(sx, screenW);
                double py = clampScreenY(sy, screenH);
                if (px < minX) minX = px;
                if (py < minY) minY = py;
                if (px > maxX) maxX = px;
                if (py > maxY) maxY = py;
            }
        }

        if (visibleCount == 0 && minX == Double.MAX_VALUE) {
            return null;
        }

        if (maxX <= minX || maxY <= minY) return null;

        minX = Math.max(-screenW, minX);
        minY = Math.max(-screenH, minY);
        maxX = Math.min(screenW * 2, maxX);
        maxY = Math.min(screenH * 2, maxY);

        return new Vector4d(minX, minY, maxX, maxY);
    }

    private double clampScreenX(double x, double screenW) {
        return Math.max(-screenW * 2, Math.min(screenW * 3, x));
    }

    private double clampScreenY(double y, double screenH) {
        return Math.max(-screenH * 2, Math.min(screenH * 3, y));
    }

    private boolean isPointInFrontDouble(Vec3d point, Vec3d cameraPos, Camera camera) {
        double toPointX = point.x - cameraPos.x;
        double toPointY = point.y - cameraPos.y;
        double toPointZ = point.z - cameraPos.z;

        double yaw = camera.getYaw();
        double pitch = camera.getPitch();

        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);

        double cosPitch = Math.cos(pitchRad);
        double lookX = -Math.sin(yawRad) * cosPitch;
        double lookY = -Math.sin(pitchRad);
        double lookZ = Math.cos(yawRad) * cosPitch;

        double dot = lookX * toPointX + lookY * toPointY + lookZ * toPointZ;

        return dot > -10.0;
    }

    public boolean canSee(Vec3d vec3d) {
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) return false;
        Angle angle = MathAngle.fromVec3d(vec3d.subtract(camera.getCameraPos()));
        return (Math.abs(MathHelper.wrapDegrees(angle.getYaw() - camera.getYaw())) < 90 &&
                Math.abs(MathHelper.wrapDegrees(angle.getPitch() - camera.getPitch())) < 60) ||
                canSee(new Box(BlockPos.ofFloored(vec3d)));
    }

    public boolean canSee(Box box) {
        if (box == null || mc.gameRenderer == null) return false;

        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null || !camera.isReady()) return false;

        Vec3d cameraPos = camera.getCameraPos();

        SCRATCH_VIEW_MAT4F.rotation(camera.getRotation());
        Matrix4f projectionMatrix = mc.gameRenderer.getBasicProjectionMatrix(mc.options.getFov().getValue().floatValue());

        Frustum frustum = new Frustum(SCRATCH_VIEW_MAT4F, projectionMatrix);
        frustum.setPosition(cameraPos.x, cameraPos.y, cameraPos.z);

        return frustum.isVisible(box);
    }

    public boolean cantSee(Vector4d vec) {
        if (vec == null) return true;

        double screenWidth = mc.getWindow().getScaledWidth();
        double screenHeight = mc.getWindow().getScaledHeight();

        if (Double.isNaN(vec.x) || Double.isNaN(vec.y) || Double.isNaN(vec.z) || Double.isNaN(vec.w)) return true;
        if (Double.isInfinite(vec.x) || Double.isInfinite(vec.y) || Double.isInfinite(vec.z) || Double.isInfinite(vec.w)) return true;

        if (vec.z < -screenWidth || vec.x > screenWidth * 2) return true;
        return vec.w < -screenHeight || vec.y > screenHeight * 2;
    }

    public double centerX(Vector4d vec) {
        return vec.x + (vec.z - vec.x) / 2;
    }

    public boolean isInFrontOfCamera(Vec3d worldPos) {
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null || !camera.isReady()) return false;

        return isPointInFrontDouble(worldPos, camera.getCameraPos(), camera);
    }
}