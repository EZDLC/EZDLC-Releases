package ezdlc.countermine.model;

import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.server.impl.BigCraftServer;
import ezdlc.countermine.server.impl.CherryPizzaServer;
import ezdlc.modules.impl.misc.Settings;
import lombok.Getter;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Getter
public class ModelHitbox {
    private final String hitboxType;
    private final Box localBox;
    private final Matrix4f transformMatrix;
    private final Matrix4f inverseTransformMatrix;
    private final Vec3d partPos;
    private final Vec3d center;
    private final Vec3d[] corners;
    private final Box aabb;
    private final String pattern;

    public ModelHitbox(String hitboxType, Box localBox, Matrix4f transformMatrix, Vec3d partPos) {
        this(hitboxType, localBox, transformMatrix, partPos, null);
    }

    public ModelHitbox(Box localBox, Matrix4f transformMatrix, Vec3d partPos, String pattern) {
        this(resolveType(pattern), localBox, transformMatrix, partPos, pattern);
    }

    public ModelHitbox(String hitboxType, Box localBox, Matrix4f transformMatrix, Vec3d partPos, String pattern) {
        this.pattern = pattern;
        this.hitboxType = hitboxType != null ? hitboxType : (pattern != null ? resolveType(pattern) : "Body");
        this.localBox = localBox;
        this.transformMatrix = new Matrix4f(transformMatrix);
        Matrix4f inv = new Matrix4f(this.transformMatrix);
        try {
            inv.invert();
        } catch (Throwable ignored) {
            inv.identity();
        }
        this.inverseTransformMatrix = inv;
        this.partPos = partPos;

        Vec3d localCenter = localBox.getCenter();
        this.center = transformLocal(localCenter.x, localCenter.y, localCenter.z);

        this.corners = new Vec3d[]{
                transformLocal(localBox.minX, localBox.minY, localBox.minZ),
                transformLocal(localBox.maxX, localBox.minY, localBox.minZ),
                transformLocal(localBox.minX, localBox.maxY, localBox.minZ),
                transformLocal(localBox.maxX, localBox.maxY, localBox.minZ),
                transformLocal(localBox.minX, localBox.minY, localBox.maxZ),
                transformLocal(localBox.maxX, localBox.minY, localBox.maxZ),
                transformLocal(localBox.minX, localBox.maxY, localBox.maxZ),
                transformLocal(localBox.maxX, localBox.maxY, localBox.maxZ)
        };

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;

        for (Vec3d c : corners) {
            minX = Math.min(minX, c.x);
            minY = Math.min(minY, c.y);
            minZ = Math.min(minZ, c.z);
            maxX = Math.max(maxX, c.x);
            maxY = Math.max(maxY, c.y);
            maxZ = Math.max(maxZ, c.z);
        }

        this.aabb = new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public Vec3d transformLocal(double lx, double ly, double lz) {
        Vector4f vec = new Vector4f((float) lx, (float) ly, (float) lz, 1.0f);
        vec.mul(transformMatrix);
        return partPos.add(vec.x(), vec.y(), vec.z());
    }

    public List<PenetrationUtil.TargetPoint> generatePoints(int count) {
        List<PenetrationUtil.TargetPoint> result = new ArrayList<>();
        int targetCount = Math.max(1, count);

        double minX = localBox.minX;
        double maxX = localBox.maxX;
        double minY = localBox.minY;
        double maxY = localBox.maxY;
        double minZ = localBox.minZ;
        double maxZ = localBox.maxZ;

        double cx = (minX + maxX) * 0.5;
        double cy = (minY + maxY) * 0.5;
        double cz = (minZ + maxZ) * 0.5;

        boolean onEdge = Settings.getInstance() == null || Settings.getInstance().isOnEdge();
        double baseExtent = onEdge ? 0.80 : 0.55;
        double hx = (maxX - minX) * 0.5 * baseExtent;
        double hy = (maxY - minY) * 0.5 * baseExtent;
        double hz = (maxZ - minZ) * 0.5 * baseExtent;

        List<Vec3d> candidates = new ArrayList<>();
        candidates.add(new Vec3d(cx, cy, cz));

        candidates.add(new Vec3d(cx, cy + hy, cz));
        candidates.add(new Vec3d(cx, cy - hy, cz));
        candidates.add(new Vec3d(cx + hx, cy, cz));
        candidates.add(new Vec3d(cx - hx, cy, cz));
        candidates.add(new Vec3d(cx, cy, cz + hz));
        candidates.add(new Vec3d(cx, cy, cz - hz));

        candidates.add(new Vec3d(cx + hx, cy + hy, cz + hz));
        candidates.add(new Vec3d(cx - hx, cy - hy, cz - hz));
        candidates.add(new Vec3d(cx - hx, cy + hy, cz + hz));
        candidates.add(new Vec3d(cx + hx, cy - hy, cz - hz));
        candidates.add(new Vec3d(cx + hx, cy - hy, cz + hz));
        candidates.add(new Vec3d(cx - hx, cy + hy, cz - hz));
        candidates.add(new Vec3d(cx + hx, cy + hy, cz - hz));
        candidates.add(new Vec3d(cx - hx, cy - hy, cz + hz));

        candidates.add(new Vec3d(cx, cy + hy, cz + hz));
        candidates.add(new Vec3d(cx, cy - hy, cz - hz));
        candidates.add(new Vec3d(cx, cy + hy, cz - hz));
        candidates.add(new Vec3d(cx, cy - hy, cz + hz));

        candidates.add(new Vec3d(cx + hx, cy, cz + hz));
        candidates.add(new Vec3d(cx - hx, cy, cz - hz));
        candidates.add(new Vec3d(cx + hx, cy, cz - hz));
        candidates.add(new Vec3d(cx - hx, cy, cz + hz));

        candidates.add(new Vec3d(cx + hx, cy + hy, cz));
        candidates.add(new Vec3d(cx - hx, cy - hy, cz));
        candidates.add(new Vec3d(cx + hx, cy - hy, cz));
        candidates.add(new Vec3d(cx - hx, cy + hy, cz));

        double[] steps = {-1.0, -0.5, 0.0, 0.5, 1.0};
        List<Vec3d> intermediate = new ArrayList<>();
        for (double sx : steps) {
            for (double sy : steps) {
                for (double sz : steps) {
                    if (Math.abs(sx) != 0.5 && Math.abs(sy) != 0.5 && Math.abs(sz) != 0.5) {
                        continue;
                    }
                    intermediate.add(new Vec3d(cx + hx * sx, cy + hy * sy, cz + hz * sz));
                }
            }
        }
        intermediate.sort((a, b) -> {
            double d1 = Math.pow((a.x - cx) / (hx != 0 ? hx : 1.0), 2)
                    + Math.pow((a.y - cy) / (hy != 0 ? hy : 1.0), 2)
                    + Math.pow((a.z - cz) / (hz != 0 ? hz : 1.0), 2);
            double d2 = Math.pow((b.x - cx) / (hx != 0 ? hx : 1.0), 2)
                    + Math.pow((b.y - cy) / (hy != 0 ? hy : 1.0), 2)
                    + Math.pow((b.z - cz) / (hz != 0 ? hz : 1.0), 2);
            int cmp = Double.compare(d1, d2);
            if (cmp != 0) return cmp;
            int cmpY = Double.compare(b.y, a.y);
            if (cmpY != 0) return cmpY;
            int cmpX = Double.compare(a.x, b.x);
            if (cmpX != 0) return cmpX;
            return Double.compare(a.z, b.z);
        });
        candidates.addAll(intermediate);

        int actual = Math.min(targetCount, candidates.size());
        for (int i = 0; i < actual; i++) {
            Vec3d c = candidates.get(i);
            Vec3d world = transformLocal(c.x, c.y, c.z);
            result.add(new PenetrationUtil.TargetPoint(world, hitboxType, false, i == 0));
        }

        if (targetCount > candidates.size()) {
            int dim = (int) Math.ceil(Math.cbrt(targetCount));
            if (dim < 3) dim = 3;
            for (int ix = 0; ix < dim && result.size() < targetCount; ix++) {
                double fx = dim == 1 ? cx : cx + hx * (2.0 * ix / (dim - 1) - 1.0);
                for (int iy = 0; iy < dim && result.size() < targetCount; iy++) {
                    double fy = dim == 1 ? cy : cy + hy * (2.0 * iy / (dim - 1) - 1.0);
                    for (int iz = 0; iz < dim && result.size() < targetCount; iz++) {
                        double fz = dim == 1 ? cz : cz + hz * (2.0 * iz / (dim - 1) - 1.0);
                        Vec3d world = transformLocal(fx, fy, fz);
                        boolean exists = false;
                        for (PenetrationUtil.TargetPoint p : result) {
                            if (p.pos().squaredDistanceTo(world) < 0.0001) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            result.add(new PenetrationUtil.TargetPoint(world, hitboxType));
                        }
                        if (result.size() >= targetCount) break;
                    }
                }
            }
        }

        return result;
    }

    public boolean contains(Vec3d worldPos) {
        if (aabb == null || !aabb.contains(worldPos)) {
            return false;
        }
        float dx = (float) (worldPos.x - partPos.x);
        float dy = (float) (worldPos.y - partPos.y);
        float dz = (float) (worldPos.z - partPos.z);
        float lx = inverseTransformMatrix.m00() * dx + inverseTransformMatrix.m10() * dy + inverseTransformMatrix.m20() * dz + inverseTransformMatrix.m30();
        float ly = inverseTransformMatrix.m01() * dx + inverseTransformMatrix.m11() * dy + inverseTransformMatrix.m21() * dz + inverseTransformMatrix.m31();
        float lz = inverseTransformMatrix.m02() * dx + inverseTransformMatrix.m12() * dy + inverseTransformMatrix.m22() * dz + inverseTransformMatrix.m32();
        return lx >= localBox.minX && lx <= localBox.maxX
                && ly >= localBox.minY && ly <= localBox.maxY
                && lz >= localBox.minZ && lz <= localBox.maxZ;
    }

    public boolean intersectsRayBefore(Vec3d start, Vec3d end, double maxFraction) {
        if (aabb == null || aabb.raycast(start, end).isEmpty()) {
            return false;
        }

        float sx = (float) (start.x - partPos.x);
        float sy = (float) (start.y - partPos.y);
        float sz = (float) (start.z - partPos.z);
        float lsx = inverseTransformMatrix.m00() * sx + inverseTransformMatrix.m10() * sy + inverseTransformMatrix.m20() * sz + inverseTransformMatrix.m30();
        float lsy = inverseTransformMatrix.m01() * sx + inverseTransformMatrix.m11() * sy + inverseTransformMatrix.m21() * sz + inverseTransformMatrix.m31();
        float lsz = inverseTransformMatrix.m02() * sx + inverseTransformMatrix.m12() * sy + inverseTransformMatrix.m22() * sz + inverseTransformMatrix.m32();

        float ex = (float) (end.x - partPos.x);
        float ey = (float) (end.y - partPos.y);
        float ez = (float) (end.z - partPos.z);
        float lex = inverseTransformMatrix.m00() * ex + inverseTransformMatrix.m10() * ey + inverseTransformMatrix.m20() * ez + inverseTransformMatrix.m30();
        float ley = inverseTransformMatrix.m01() * ex + inverseTransformMatrix.m11() * ey + inverseTransformMatrix.m21() * ez + inverseTransformMatrix.m31();
        float lez = inverseTransformMatrix.m02() * ex + inverseTransformMatrix.m12() * ey + inverseTransformMatrix.m22() * ez + inverseTransformMatrix.m32();

        double dx = lex - lsx;
        double dy = ley - lsy;
        double dz = lez - lsz;

        double tMin = 0.0;
        double tMax = maxFraction;

        if (Math.abs(dx) < 1e-9) {
            if (lsx < localBox.minX || lsx > localBox.maxX) return false;
        } else {
            double invD = 1.0 / dx;
            double t1 = (localBox.minX - lsx) * invD;
            double t2 = (localBox.maxX - lsx) * invD;
            if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return false;
        }

        if (Math.abs(dy) < 1e-9) {
            if (lsy < localBox.minY || lsy > localBox.maxY) return false;
        } else {
            double invD = 1.0 / dy;
            double t1 = (localBox.minY - lsy) * invD;
            double t2 = (localBox.maxY - lsy) * invD;
            if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return false;
        }

        if (Math.abs(dz) < 1e-9) {
            if (lsz < localBox.minZ || lsz > localBox.maxZ) return false;
        } else {
            double invD = 1.0 / dz;
            double t1 = (localBox.minZ - lsz) * invD;
            double t2 = (localBox.maxZ - lsz) * invD;
            if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return false;
        }

        return tMin < maxFraction;
    }

    public Optional<Vec3d> raycast(Vec3d start, Vec3d end) {
        return raycast(start, end, 0.0);
    }

    public Optional<Vec3d> raycast(Vec3d start, Vec3d end, double expand) {
        if (aabb == null) {
            return Optional.empty();
        }
        Box broad = expand > 0.0 ? aabb.expand(expand) : aabb;
        if (broad.raycast(start, end).isEmpty()) {
            return Optional.empty();
        }
        float sx = (float) (start.x - partPos.x);
        float sy = (float) (start.y - partPos.y);
        float sz = (float) (start.z - partPos.z);
        float lsx = inverseTransformMatrix.m00() * sx + inverseTransformMatrix.m10() * sy + inverseTransformMatrix.m20() * sz + inverseTransformMatrix.m30();
        float lsy = inverseTransformMatrix.m01() * sx + inverseTransformMatrix.m11() * sy + inverseTransformMatrix.m21() * sz + inverseTransformMatrix.m31();
        float lsz = inverseTransformMatrix.m02() * sx + inverseTransformMatrix.m12() * sy + inverseTransformMatrix.m22() * sz + inverseTransformMatrix.m32();

        float ex = (float) (end.x - partPos.x);
        float ey = (float) (end.y - partPos.y);
        float ez = (float) (end.z - partPos.z);
        float lex = inverseTransformMatrix.m00() * ex + inverseTransformMatrix.m10() * ey + inverseTransformMatrix.m20() * ez + inverseTransformMatrix.m30();
        float ley = inverseTransformMatrix.m01() * ex + inverseTransformMatrix.m11() * ey + inverseTransformMatrix.m21() * ez + inverseTransformMatrix.m31();
        float lez = inverseTransformMatrix.m02() * ex + inverseTransformMatrix.m12() * ey + inverseTransformMatrix.m22() * ez + inverseTransformMatrix.m32();

        Vec3d localStart = new Vec3d(lsx, lsy, lsz);
        Vec3d localEnd = new Vec3d(lex, ley, lez);
        Box targetBox = localBox;
        if (expand > 0.0) {
            Vector3f scale = transformMatrix.getScale(new Vector3f());
            double exPad = scale.x() > 1e-6f ? expand / scale.x() : expand;
            double eyPad = scale.y() > 1e-6f ? expand / scale.y() : expand;
            double ezPad = scale.z() > 1e-6f ? expand / scale.z() : expand;
            targetBox = localBox.expand(exPad, eyPad, ezPad);
        }
        Optional<Vec3d> hit = targetBox.raycast(localStart, localEnd);
        if (hit.isPresent()) {
            Vec3d localHit = hit.get();
            return Optional.of(transformLocal(localHit.x, localHit.y, localHit.z));
        }
        return Optional.empty();
    }

    public static String resolveType(String pattern) {
        if (pattern == null) return null;
        String type = BigCraftServer.PATTERN_TYPES.get(pattern);
        if (type != null) return type;
        type = CherryPizzaServer.PATTERN_TYPES.get(pattern);
        if (type != null) return type;
        for (Map.Entry<String, String> entry : BigCraftServer.PATTERN_TYPES.entrySet()) {
            if (pattern.contains(entry.getKey()) || entry.getKey().contains(pattern)) {
                return entry.getValue();
            }
        }
        for (Map.Entry<String, String> entry : CherryPizzaServer.PATTERN_TYPES.entrySet()) {
            if (pattern.contains(entry.getKey()) || entry.getKey().contains(pattern)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
