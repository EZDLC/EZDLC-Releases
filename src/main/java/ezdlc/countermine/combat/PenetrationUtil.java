package ezdlc.countermine.combat;

import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import ezdlc.countermine.model.ModelUtil;
import ezdlc.IMinecraft;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.model.ModelHitboxCalculator;
import ezdlc.countermine.server.CMServer;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.util.ray.AngleConnection;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CobwebBlock;
import net.minecraft.block.FenceBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.GrateBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PaneBlock;
import net.minecraft.block.TintedGlassBlock;
import net.minecraft.block.TransparentBlock;
import net.minecraft.block.VineBlock;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import org.joml.Quaternionfc;

import java.util.*;

public class PenetrationUtil implements IMinecraft {

    public static final Set<String> ALL_POINTS = Set.of(
            "Head",
            "Body",
            "Arms",
            "Legs"
    );

    public static final Set<String> HEAD_POINT = Set.of(
            "Head"
    );

    public static final Set<String> BODY_POINT = Set.of(
            "Body"
    );

    public static final Set<String> ARMS_POINT = Set.of(
            "Arms"
    );

    public static final Set<String> LEGS_POINT = Set.of(
            "Legs"
    );

    public static final double DEFAULT_STEP = 0.02;

    public static double getHitboxPenalty(String hitboxType) {
        int priority = Settings.getInstance() != null
                ? Settings.getInstance().getHitboxPriority(hitboxType)
                : switch (hitboxType) {
            case "Head" -> 0;
            case "Body" -> 1;
            default -> 2;
        };
        return switch (priority) {
            case 0 -> "Legs".equals(hitboxType) ? -0.09 : -0.1;
            case 1 -> 0.00;
            default -> "Legs".equals(hitboxType) ? 0.05 : 0.04;
        };
    }

    public static TargetPoint getBestTargetPoint(CMPlayer target, Set<String> enabledPoints) {
        return getBestTargetPoint(target, enabledPoints, DEFAULT_STEP);
    }

    public static TargetPoint getBestTargetPoint(CMPlayer target, Set<String> enabledPoints, double step) {
        if (mc.player == null || mc.world == null || target == null) return null;

        Vec3d eyePos = mc.player.getEyePos();
        List<TargetPoint> points = generateTargetPoints(target, enabledPoints);
        if (points.isEmpty()) return null;

        double baseY = target.getPos() != null ? target.getPos().y : 0.0;
        Double midBodyY = getMidBodyY(target, 0.0);
        double bestScore = Double.MAX_VALUE;
        int bestIndex = -1;

        for (int i = 0; i < points.size(); i++) {
            TargetPoint p = points.get(i);

            double thickness = getThicknessFast(eyePos, p.pos(), step);
            double effective = scorePoint(p, thickness, baseY, midBodyY);

            if (effective < bestScore) {
                bestScore = effective;
                bestIndex = i;
            } else if (effective == bestScore && bestIndex != -1) {
                if (Settings.getInstance().getHitboxPriority(p.hitboxType()) <
                        Settings.getInstance().getHitboxPriority(points.get(bestIndex).hitboxType())) {
                    bestScore = effective;
                    bestIndex = i;
                } else if (p.isCenter() && !points.get(bestIndex).isCenter()) {
                    bestScore = effective;
                    bestIndex = i;
                }
            }
        }

        return bestIndex == -1 ? null : points.get(bestIndex);
    }

    public static TargetPoint getBestTargetPointWithinMaxThickness(CMPlayer target, Set<String> enabledPoints, double maxThickness) {
        return getBestTargetPointWithinMaxThickness(target, enabledPoints, maxThickness, DEFAULT_STEP, false);
    }

    public static TargetPoint getBestTargetPointWithinMaxThickness(CMPlayer target, Set<String> enabledPoints, double maxThickness, boolean avoidEdgePeek) {
        return getBestTargetPointWithinMaxThickness(target, enabledPoints, maxThickness, DEFAULT_STEP, avoidEdgePeek);
    }

    public static TargetPoint getBestTargetPointWithinMaxThickness(CMPlayer target, Set<String> enabledPoints, double maxThickness, double step) {
        return getBestTargetPointWithinMaxThickness(target, enabledPoints, maxThickness, step, false);
    }

    public static TargetPoint getBestTargetPointWithinMaxThickness(CMPlayer target, Set<String> enabledPoints, double maxThickness, double step, boolean avoidEdgePeek) {
        if (mc.player == null || mc.world == null || target == null) return null;

        Vec3d eyePos = mc.player.getEyePos();
        List<TargetPoint> points = generateTargetPoints(target, enabledPoints);
        if (points.isEmpty()) return null;

        double baseY = target.getPos() != null ? target.getPos().y : 0.0;
        Double midBodyY = getMidBodyY(target, 0.0);
        return selectBestScoredPoint(eyePos, points, maxThickness, baseY, midBodyY, avoidEdgePeek);
    }

    public static TargetPoint getBestTargetPointWithinMaxThickness(CMPlayer target, Vec3d predictedPos, Set<String> enabledPoints, double maxThickness, double step) {
        return getBestTargetPointWithinMaxThickness(target, predictedPos, enabledPoints, maxThickness, step, false);
    }

    public static TargetPoint getBestTargetPointWithinMaxThickness(CMPlayer target, Vec3d predictedPos, Set<String> enabledPoints, double maxThickness, double step, boolean avoidEdgePeek) {
        if (mc.player == null || mc.world == null || target == null) return null;

        Vec3d eyePos = mc.player.getEyePos();
        List<TargetPoint> points = generateTargetPoints(target, enabledPoints);
        if (points.isEmpty()) return null;

        Vec3d currentBase = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        Vec3d delta = (predictedPos != null && currentBase != null) ? predictedPos.subtract(currentBase) : Vec3d.ZERO;
        double baseY = target.getPos() != null ? target.getPos().y : 0.0;
        Double midBodyY = getMidBodyY(target, delta.y);

        List<TargetPoint> shifted = new ArrayList<>(points.size());
        for (TargetPoint raw : points) {
            shifted.add(delta.lengthSquared() > 0.0001
                    ? new TargetPoint(raw.pos().add(delta), raw.hitboxType(), raw.occluded(), raw.isCenter())
                    : raw);
        }
        return selectBestScoredPoint(eyePos, shifted, maxThickness, baseY, midBodyY, avoidEdgePeek);
    }

    private static TargetPoint selectBestScoredPoint(Vec3d eyePos, List<TargetPoint> points, double maxThickness, double baseY, Double midBodyY, boolean avoidEdgePeek) {
        List<TargetPoint> validPoints = new ArrayList<>(points.size());
        double[] validThickness = new double[points.size()];
        Map<String, Integer> visibleCount = avoidEdgePeek ? new HashMap<>() : null;
        Map<String, Boolean> centerVisible = avoidEdgePeek ? new HashMap<>() : null;

        for (TargetPoint p : points) {
            double thickness = getThicknessFast(eyePos, p.pos(), maxThickness);
            if (thickness > maxThickness) continue;
            int idx = validPoints.size();
            validPoints.add(p);
            validThickness[idx] = thickness;
            if (avoidEdgePeek) {
                visibleCount.merge(p.hitboxType(), 1, Integer::sum);
                if (p.isCenter()) {
                    centerVisible.put(p.hitboxType(), true);
                }
            }
        }
        if (validPoints.isEmpty()) return null;

        double bestScore = Double.MAX_VALUE;
        TargetPoint bestPoint = null;

        for (int i = 0; i < validPoints.size(); i++) {
            TargetPoint p = validPoints.get(i);
            if (avoidEdgePeek) {
                String type = p.hitboxType();
                int cnt = visibleCount.getOrDefault(type, 0);
                boolean hasCenter = centerVisible.getOrDefault(type, false);
                if (!hasCenter && cnt < 2) {
                    continue;
                }
            }
            double effective = scorePoint(p, validThickness[i], baseY, midBodyY);

            if (effective < bestScore) {
                bestScore = effective;
                bestPoint = p;
            } else if (effective == bestScore && bestPoint != null) {
                if (Settings.getInstance().getHitboxPriority(p.hitboxType()) <
                        Settings.getInstance().getHitboxPriority(bestPoint.hitboxType())) {
                    bestScore = effective;
                    bestPoint = p;
                } else if (p.isCenter() && !bestPoint.isCenter()) {
                    bestScore = effective;
                    bestPoint = p;
                }
            }
        }
        return bestPoint;
    }

    public static TargetPoint getBestTargetPointFromHitboxes(List<ModelHitbox> allParts, Set<String> enabledPoints, double maxThickness) {
        return getBestTargetPointFromHitboxes(allParts, Vec3d.ZERO, enabledPoints, maxThickness);
    }

    public static TargetPoint getBestTargetPointFromHitboxes(List<ModelHitbox> allParts, Vec3d offset, Set<String> enabledPoints, double maxThickness) {
        if (mc.player == null || mc.world == null || allParts == null || allParts.isEmpty() || enabledPoints == null || enabledPoints.isEmpty()) {
            return null;
        }

        int multiplier = Settings.getInstance() != null ? Settings.getInstance().getMultipointMultiplier() : 7;
        Vec3d eyePos = mc.player.getEyePos();
        boolean hasOffset = offset != null && offset.lengthSquared() > 1e-8;
        Vec3d localEyePos = hasOffset ? eyePos.subtract(offset) : eyePos;
        Double midBodyY = getMidBodyY(allParts, hasOffset ? offset.y : 0.0);

        double bestScore = Double.MAX_VALUE;
        TargetPoint bestPoint = null;

        for (ModelHitbox hitbox : allParts) {
            if (hitbox == null || !enabledPoints.contains(hitbox.getHitboxType())) continue;

            List<TargetPoint> rawPoints = hitbox.generatePoints(multiplier);
            for (TargetPoint raw : rawPoints) {
                Vec3d worldPos = hasOffset ? raw.pos().add(offset) : raw.pos();
                double thickness = getThicknessFast(eyePos, worldPos, maxThickness);
                if (thickness > maxThickness) continue;

                boolean occluded = isPointOccluded(allParts, raw.hitboxType(), raw.pos(), localEyePos);
                TargetPoint p = new TargetPoint(worldPos, raw.hitboxType(), occluded, raw.isCenter());
                double effective = scorePoint(p, thickness, 0.0, midBodyY);

                if (effective < bestScore) {
                    bestScore = effective;
                    bestPoint = p;
                } else if (effective == bestScore && bestPoint != null) {
                    if (Settings.getInstance().getHitboxPriority(p.hitboxType()) <
                            Settings.getInstance().getHitboxPriority(bestPoint.hitboxType())) {
                        bestScore = effective;
                        bestPoint = p;
                    } else if (p.isCenter() && !bestPoint.isCenter()) {
                        bestScore = effective;
                        bestPoint = p;
                    }
                }
            }
        }

        return bestPoint;
    }

    private static Double getMidBodyY(CMPlayer target, double deltaY) {
        if (target == null) return null;
        Box bodyBox = target.getLerpedBodyBox();
        if (bodyBox != null) return bodyBox.getCenter().y + deltaY;
        return getMidBodyY(target.getHitboxes("Body"), deltaY);
    }

    private static Double getMidBodyY(List<ModelHitbox> parts, double deltaY) {
        if (parts == null || parts.isEmpty()) return null;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (ModelHitbox h : parts) {
            if (h != null && "Body".equals(h.getHitboxType())) {
                Box box = h.getAabb();
                minY = Math.min(minY, box.minY);
                maxY = Math.max(maxY, box.maxY);
            }
        }
        return minY <= maxY ? ((minY + maxY) * 0.5 + deltaY) : null;
    }

    private static double scorePoint(TargetPoint p, double thickness, double baseY, Double midBodyY) {
        double yScore = ("Body".equals(p.hitboxType()) && midBodyY != null)
                ? -Math.abs(p.pos().y - midBodyY) * 0.6
                : (p.pos().y - baseY) * 0.001;
        return thickness + getHitboxPenalty(p.hitboxType()) + (p.occluded() ? 0.20 : 0.0) - (p.isCenter() ? 0.05 : 0.0) - yScore;
    }

    public static double getBlocksThickness(CMPlayer target, Set<String> enabledPoints) {
        return getBlocksThickness(target, enabledPoints, DEFAULT_STEP);
    }

    public static double getBlocksThickness(CMPlayer target, Set<String> enabledPoints, double step) {
        if (mc.player == null || mc.world == null || target == null) return -1;

        Vec3d eyePos = mc.player.getEyePos();
        List<TargetPoint> points = generateTargetPoints(target, enabledPoints);

        double minThickness = Double.MAX_VALUE;
        for (TargetPoint point : points) {
            if (point.occluded()) continue;

            double thickness = getThicknessFast(eyePos, point.pos());
            if (thickness < minThickness) {
                minThickness = thickness;
            }
        }
        return minThickness == Double.MAX_VALUE ? -1 : minThickness;
    }

    public static boolean canShootThrough(CMPlayer target, double maxThickness) {
        return canShootThrough(target, maxThickness, ALL_POINTS, DEFAULT_STEP);
    }

    public static boolean canShootThrough(CMPlayer target, double maxThickness, Set<String> enabledPoints) {
        return canShootThrough(target, maxThickness, enabledPoints, DEFAULT_STEP);
    }

    public static boolean canShootThrough(CMPlayer target, double maxThickness, Set<String> enabledPoints, double step) {
        if (mc.player == null || mc.world == null || target == null) return false;

        Vec3d eyePos = mc.player.getEyePos();
        List<TargetPoint> points = generateTargetPoints(target, enabledPoints);

        boolean hasAny = false;
        for (TargetPoint point : points) {
            double thickness = getThicknessFast(eyePos, point.pos(), maxThickness);
            if (thickness <= maxThickness) {
                if (!point.occluded()) return true;
                hasAny = true;
            }
        }

        return hasAny;
    }

    public static boolean canShootThrough(CMPlayer target, Vec3d predictedPos, double maxThickness, Set<String> enabledPoints) {
        return canShootThrough(target, predictedPos, maxThickness, enabledPoints, DEFAULT_STEP);
    }

    public static boolean canShootThrough(CMPlayer target, Vec3d predictedPos, double maxThickness, Set<String> enabledPoints, double step) {
        if (mc.player == null || mc.world == null || target == null) return false;

        Vec3d eyePos = mc.player.getEyePos();
        List<TargetPoint> points = generateTargetPoints(target, enabledPoints);
        if (points.isEmpty()) return false;

        Vec3d currentBase = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        Vec3d delta = (predictedPos != null && currentBase != null) ? predictedPos.subtract(currentBase) : Vec3d.ZERO;

        boolean hasAny = false;
        for (TargetPoint point : points) {
            Vec3d pos = delta.lengthSquared() > 0.0001 ? point.pos().add(delta) : point.pos();
            double thickness = getThicknessFast(eyePos, pos, maxThickness);
            if (thickness <= maxThickness) {
                if (!point.occluded()) return true;
                hasAny = true;
            }
        }

        return hasAny;
    }

    public static boolean canShootThrough(CMPlayer target, Set<String> enabledPoints) {
        return canShootThrough(target, 0, enabledPoints, DEFAULT_STEP);
    }

    public static boolean canSee(CMPlayer target, Set<String> enabledPoints, double step) {
        return canShootThrough(target, 0, enabledPoints, step);
    }

    public static boolean canSeeFast(CMPlayer target) {
        return canSeeFast(target, DEFAULT_STEP);
    }

    public static boolean canSeeFast(CMPlayer target, double step) {
        if (mc.player == null || mc.world == null || target == null) return false;

        Vec3d eyePos = mc.player.getEyePos();
        Vec3d headCenter = ShootExecutor.getEffectiveHeadCenter(target);
        Vec3d bodyCenter = target.getLerpedBodyBox() != null ? target.getLerpedBodyBox().getCenter() : null;

        if (headCenter != null && getThicknessFast(eyePos, headCenter, 0.0) <= 0) return true;
        return bodyCenter != null && getThicknessFast(eyePos, bodyCenter, 0.0) <= 0;
    }

    public static boolean isLookingAt(CMPlayer target, float maxAngleDegrees) {
        if (mc.player == null || target == null) return false;

        Vec3d eyePos = mc.player.getEyePos();
        Vec3d lookVec = AngleConnection.INSTANCE.getRotation().toVector();

        List<TargetPoint> points = generateTargetPoints(target, ALL_POINTS);

        for (TargetPoint point : points) {
            if (point.occluded()) continue;

            Vec3d toTarget = point.pos().subtract(eyePos).normalize();

            double dot = toTarget.x * lookVec.x + toTarget.y * lookVec.y + toTarget.z * lookVec.z;
            dot = Math.max(-1, Math.min(1, dot));
            double angle = Math.toDegrees(Math.acos(dot));

            if (angle <= maxAngleDegrees) {
                return true;
            }
        }

        return false;
    }

    public static double getThicknessFast(Vec3d eyePos, Vec3d targetPos) {
        return getThicknessFast(eyePos, targetPos, Double.MAX_VALUE);
    }

    public static double getThicknessFast(Vec3d eyePos, Vec3d targetPos, double maxThickness) {
        if (mc.world == null || eyePos == null || targetPos == null) return Double.MAX_VALUE;
        if (eyePos.squaredDistanceTo(targetPos) < 1e-10) return 0;

        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                eyePos,
                targetPos,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));

        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return 0;
        }

        return getThickness(eyePos, targetPos, maxThickness);
    }

    public static double getThicknessFast(Vec3d eyePos, Vec3d targetPos, double maxThickness, double step) {
        return getThicknessFast(eyePos, targetPos, maxThickness);
    }

    public static double getThickness(Vec3d eyePos, Vec3d targetPos) {
        return getThickness(eyePos, targetPos, Double.MAX_VALUE);
    }

    public static double getThickness(Vec3d eyePos, Vec3d targetPos, double maxThickness, double step) {
        return getThickness(eyePos, targetPos, maxThickness);
    }

    public static double getThickness(Vec3d eyePos, Vec3d targetPos, double maxThickness) {
        if (mc.world == null || eyePos == null || targetPos == null) return Double.MAX_VALUE;

        double dx = targetPos.x - eyePos.x;
        double dy = targetPos.y - eyePos.y;
        double dz = targetPos.z - eyePos.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < 1e-9) return 0;

        Vec3d direction = new Vec3d(dx / distance, dy / distance, dz / distance);

        int x = MathHelper.floor(eyePos.x);
        int y = MathHelper.floor(eyePos.y);
        int z = MathHelper.floor(eyePos.z);

        int endX = MathHelper.floor(targetPos.x);
        int endY = MathHelper.floor(targetPos.y);
        int endZ = MathHelper.floor(targetPos.z);

        int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
        int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
        int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);

        double invDx = dx != 0 ? 1.0 / Math.abs(dx) : Double.MAX_VALUE;
        double invDy = dy != 0 ? 1.0 / Math.abs(dy) : Double.MAX_VALUE;
        double invDz = dz != 0 ? 1.0 / Math.abs(dz) : Double.MAX_VALUE;

        double tMaxX = dx > 0 ? (x + 1.0 - eyePos.x) * invDx : (dx < 0 ? (eyePos.x - x) * invDx : Double.MAX_VALUE);
        double tMaxY = dy > 0 ? (y + 1.0 - eyePos.y) * invDy : (dy < 0 ? (eyePos.y - y) * invDy : Double.MAX_VALUE);
        double tMaxZ = dz > 0 ? (z + 1.0 - eyePos.z) * invDz : (dz < 0 ? (eyePos.z - z) * invDz : Double.MAX_VALUE);

        double tDeltaX = invDx;
        double tDeltaY = invDy;
        double tDeltaZ = invDz;

        BlockPos.Mutable mutablePos = new BlockPos.Mutable();
        double totalThickness = 0;

        while (true) {
            mutablePos.set(x, y, z);
            BlockState blockState = mc.world.getBlockState(mutablePos);

            if (isSolidBlockSimple(blockState)) {
                double blockThickness = calculateBlockThickness(eyePos, direction, distance, mutablePos, blockState);
                if (blockThickness > 0) {
                    totalThickness += blockThickness;
                    if (totalThickness > maxThickness) {
                        return totalThickness;
                    }
                }
            }

            if (x == endX && y == endY && z == endZ) {
                break;
            }

            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    if (tMaxX > 1.0) break;
                    x += stepX;
                    tMaxX += tDeltaX;
                } else {
                    if (tMaxZ > 1.0) break;
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    if (tMaxY > 1.0) break;
                    y += stepY;
                    tMaxY += tDeltaY;
                } else {
                    if (tMaxZ > 1.0) break;
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            }
        }

        return totalThickness;
    }

    public static boolean isSolidBlockSimple(BlockState blockState) {
        if (blockState == null) return false;
        if (blockState.isAir()) return false;
        if (!blockState.getFluidState().isEmpty()) return false;

        Block block = blockState.getBlock();
        if (block instanceof TransparentBlock
                || block instanceof TintedGlassBlock
                || block instanceof PaneBlock
                || block instanceof LeavesBlock
                || block instanceof FenceBlock
                || block instanceof FenceGateBlock
                || block instanceof GrateBlock
                || block instanceof CobwebBlock
                || block instanceof LadderBlock
                || block instanceof VineBlock) {
            return false;
        }
        return block != Blocks.GLOW_LICHEN
                && block != Blocks.SHORT_GRASS
                && block != Blocks.TALL_GRASS
                && block != Blocks.IRON_CHAIN
                && block != Blocks.GLASS_PANE
                && block != Blocks.GLASS
                && block != Blocks.BARRIER
                && block != Blocks.LIGHT;
    }

    private static double calculateBlockThickness(Vec3d eyePos, Vec3d direction, double maxDistance, BlockPos blockPos, BlockState blockState) {
        VoxelShape collisionShape = blockState.getCollisionShape(mc.world, blockPos);
        if (collisionShape.isEmpty()) return 0;

        double localEyeX = eyePos.x - blockPos.getX();
        double localEyeY = eyePos.y - blockPos.getY();
        double localEyeZ = eyePos.z - blockPos.getZ();

        double minT = Double.MAX_VALUE;
        double maxT = -Double.MAX_VALUE;
        boolean intersects = false;

        List<Box> boxes = collisionShape.getBoundingBoxes();
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            double t0 = Double.NEGATIVE_INFINITY;
            double t1 = Double.POSITIVE_INFINITY;

            if (Math.abs(direction.x) < 1e-10) {
                if (localEyeX < box.minX || localEyeX > box.maxX) continue;
            } else {
                double inv = 1.0 / direction.x;
                double a = (box.minX - localEyeX) * inv;
                double b = (box.maxX - localEyeX) * inv;
                t0 = Math.max(t0, Math.min(a, b));
                t1 = Math.min(t1, Math.max(a, b));
            }

            if (Math.abs(direction.y) < 1e-10) {
                if (localEyeY < box.minY || localEyeY > box.maxY) continue;
            } else {
                double inv = 1.0 / direction.y;
                double a = (box.minY - localEyeY) * inv;
                double b = (box.maxY - localEyeY) * inv;
                t0 = Math.max(t0, Math.min(a, b));
                t1 = Math.min(t1, Math.max(a, b));
            }

            if (Math.abs(direction.z) < 1e-10) {
                if (localEyeZ < box.minZ || localEyeZ > box.maxZ) continue;
            } else {
                double inv = 1.0 / direction.z;
                double a = (box.minZ - localEyeZ) * inv;
                double b = (box.maxZ - localEyeZ) * inv;
                t0 = Math.max(t0, Math.min(a, b));
                t1 = Math.min(t1, Math.max(a, b));
            }

            if (t1 >= Math.max(0, t0)) {
                intersects = true;
                minT = Math.min(minT, Math.max(0, t0));
                maxT = Math.max(maxT, t1);
            }
        }

        if (!intersects) return 0;

        minT = Math.max(minT, 0);
        maxT = Math.min(maxT, maxDistance);

        return Math.max(0, maxT - minT);
    }

    // ==================== LEGACY COUNT METHODS ====================

    @Deprecated
    public static int countBlocks(Vec3d eyePos, Vec3d targetPos) {
        return countBlocks(eyePos, targetPos, DEFAULT_STEP);
    }

    @Deprecated
    public static int countBlocks(Vec3d eyePos, Vec3d targetPos, double step) {
        return (int) Math.ceil(getThickness(eyePos, targetPos, step));
    }

    private static boolean countBlocksLimited(Vec3d eyePos, Vec3d targetPos, int maxBlocks, double step) {
        return getThickness(eyePos, targetPos, step) <= maxBlocks;
    }

    private static boolean isSolidBlock(BlockState blockState, BlockPos pos, Vec3d rayStart, Vec3d rayEnd) {
        if (blockState == null) return false;
        if (blockState.isAir()) return false;
        if (!blockState.getFluidState().isEmpty()) return false;

        Block block = blockState.getBlock();
        if (block == Blocks.GLOW_LICHEN || block == Blocks.BARRIER || block == Blocks.LIGHT) {
            return false;
        }

        VoxelShape collisionShape = blockState.getCollisionShape(mc.world, pos);
        if (collisionShape.isEmpty()) return false;

        Vec3d localStart = rayStart.subtract(pos.getX(), pos.getY(), pos.getZ());
        Vec3d localEnd = rayEnd.subtract(pos.getX(), pos.getY(), pos.getZ());

        Box rayBox = new Box(localStart, localEnd).expand(0.01);

        return collisionShape.getBoundingBoxes().stream()
                .anyMatch(box -> box.intersects(rayBox));
    }

    // ==================== GENERATE TARGET POINTS ====================

    public record TargetPoint(Vec3d pos, String hitboxType, boolean occluded, boolean isCenter) {
        public TargetPoint(Vec3d pos, String hitboxType, boolean occluded) {
            this(pos, hitboxType, occluded, false);
        }

        public TargetPoint(Vec3d pos, String hitboxType) {
            this(pos, hitboxType, false, false);
        }
    }

    private static final Map<UUID, CachedPoints> TARGET_POINTS_CACHE = new HashMap<>();

    private record CachedPoints(Set<String> enabledPoints, int multiplier, boolean onEdge, Vec3d eyePos,
                                Vec3d targetPos, Quaternionfc rotation, List<TargetPoint> points) {
        boolean matches(Set<String> ep, int mult, boolean edge, Vec3d eye, Vec3d pos, Quaternionfc rot) {
            return this.multiplier == mult
                    && this.onEdge == edge
                    && Objects.equals(this.enabledPoints, ep)
                    && Objects.equals(this.eyePos, eye)
                    && Objects.equals(this.targetPos, pos)
                    && Objects.equals(this.rotation, rot);
        }
    }

    public static List<ModelHitbox> getTargetHitboxes(CMPlayer target, Set<String> enabledPoints) {
        if (target == null || enabledPoints == null || enabledPoints.isEmpty()) return Collections.emptyList();
        List<ModelHitbox> all = target.getHitboxes(true);
        if (all != null && !all.isEmpty()) {
            List<ModelHitbox> filtered = new ArrayList<>(all.size());
            for (ModelHitbox h : all) {
                if (enabledPoints.contains(h.getHitboxType())) {
                    filtered.add(h);
                }
            }
            return filtered;
        }
        return ModelHitboxCalculator.calculateHitboxes(target, enabledPoints);
    }

    public static boolean isPointOccluded(List<ModelHitbox> allParts, String hitboxType, Vec3d pointPos, Vec3d eyePos) {
        if (allParts == null || pointPos == null || eyePos == null) return false;
        double distToPoint = eyePos.distanceTo(pointPos);
        if (distToPoint < 0.05) return false;
        double maxFraction = 1.0 - (0.02 / distToPoint);
        if (maxFraction <= 0) return false;

        for (ModelHitbox other : allParts) {
            if (other == null) continue;
            if (hitboxType != null && hitboxType.equals(other.getHitboxType())) continue;

            if (other.contains(pointPos)) {
                return true;
            }

            if (other.intersectsRayBefore(eyePos, pointPos, maxFraction)) {
                return true;
            }
        }
        return false;
    }

    public static List<TargetPoint> generateTargetPoints(CMPlayer target, Set<String> enabledPoints) {
        List<TargetPoint> points = new ArrayList<>();
        if (target == null || enabledPoints == null || enabledPoints.isEmpty()) return points;

        int multiplier = Settings.getInstance() != null ? Settings.getInstance().getMultipointMultiplier() : 7;
        boolean onEdge = Settings.getInstance() == null || Settings.getInstance().isOnEdge();
        Vec3d eyePos = mc.player != null ? mc.player.getEyePos() : null;
        Vec3d targetPos = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        Quaternionfc rot = target.getLerpedRotation() != null ? target.getLerpedRotation() : target.getRotation();

        UUID uuid = target.getUuid();
        if (uuid != null) {
            CachedPoints cached = TARGET_POINTS_CACHE.get(uuid);
            if (cached != null && cached.matches(enabledPoints, multiplier, onEdge, eyePos, targetPos, rot)) {
                return cached.points();
            }
        }

        List<ModelHitbox> allParts = target.getHitboxes(true);
        if (allParts == null || allParts.isEmpty()) {
            allParts = ModelHitboxCalculator.calculateHitboxes(target, ALL_POINTS, true);
        }

        List<ModelHitbox> hitboxes = getTargetHitboxes(target, enabledPoints);
        if (!hitboxes.isEmpty()) {
            for (ModelHitbox hitbox : hitboxes) {
                List<TargetPoint> rawPoints = hitbox.generatePoints(multiplier);
                for (TargetPoint raw : rawPoints) {
                    boolean occluded = eyePos != null && isPointOccluded(allParts, raw.hitboxType(), raw.pos(), eyePos);
                    points.add(new TargetPoint(raw.pos(), raw.hitboxType(), occluded, raw.isCenter()));
                }
            }
            if (uuid != null && !points.isEmpty()) {
                if (TARGET_POINTS_CACHE.size() >= 256) {
                    TARGET_POINTS_CACHE.clear();
                }
                TARGET_POINTS_CACHE.put(uuid, new CachedPoints(enabledPoints, multiplier, onEdge, eyePos, targetPos, rot, points));
            }
        }

        return points;
    }

    public static void clearCache() {
        TARGET_POINTS_CACHE.clear();
    }

    public static String getBodyPartType(DisplayEntity.ItemDisplayEntity display, Vec3d partPos, Vec3d headCenter, CMData cmData) {
        if (display == null) return "Body";

        if (cmData != null && mc.player != null) {
            String modelId = ModelUtil.getModelIdFromNbt(display.getItemStack(), mc.player.getRegistryManager());
            if (modelId != null) {
                String modelJson = cmData.getPlayerTracker().getModelFromCache(modelId);
                if (modelJson != null) {
                    CMServer server = cmData.getServerManager() != null ? cmData.getServerManager().getActiveServer() : null;
                    if (server != null) {
                        String matched = server.getMatchedPattern(modelJson);
                        if (matched != null) {
                            String type = server.getPartTypeByPattern(matched);
                            if (type != null) return type;
                        }
                    }
                    String type = ModelHitbox.resolveType(modelJson);
                    if (type != null) return type;
                }
            }
        }

        return "Body";
    }
}