package ezdlc.modules.impl.rage;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.KeyEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.Instance;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.render.Render3D;
import lombok.Getter;
import net.minecraft.block.BlockState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.List;

@Getter
public class PeekAssist extends ModuleStructure {
    public static PeekAssist getInstance() {
        return Instance.get(PeekAssist.class);
    }

    private boolean lastForward = false, lastBack = false, lastLeft = false, lastRight = false;

    private Vec3d savedPos = null;
    private final List<Vec3d> pathHistory = new ArrayList<>();
    private int returnTargetIndex = 0;
    private boolean isReturning = false;
    private boolean pressed = false;

    private Vec3d currentDir = null;
    private int sameDirCounter = 0;

    private Vec3d lastPos = null;
    private int stuckCounter = 0;
    private static final int STUCK_THRESHOLD = 2;

    private double lastDist = 0;
    private int noProgressCounter = 0;
    private static final int NO_PROGRESS_THRESHOLD = 20;

    BindSetting backBind = new BindSetting("Bind", "Remembers the position when pressed, returns to it when released.");

    SliderSettings yThreshold = new SliderSettings("Y threshold", "Maximum difference in Y for return")
            .range(0.1f, 2.0f)
            .setValue(0.3f);

    BooleanSetting autoRestore = new BooleanSetting("Auto-return", "Automatically run to saved position when fired")
            .setValue(true);

    BooleanSetting clearAfterReturn = new BooleanSetting("Clear After Return", "Remove saved position after returning")
            .setValue(false);

    //BooleanSetting useRotation = new BooleanSetting("Поворачивать", "Поворачивать игрока в направлении движения")
    //        .setValue(true);

    BooleanSetting showSaved = new BooleanSetting("Show saved pos", "Render saved pos as box")
            .setValue(true);

    ColorSetting colorSaved = new ColorSetting("Saved pos color", "Color for saved pos")
            .setColor(0xFFFFFFFF)
            .visible(() -> showSaved.isValue());

    public PeekAssist() {
        super("PeekAssist", "Quick return to cover", ModuleCategory.RAGE);
        settings(
                backBind, yThreshold, autoRestore, clearAfterReturn,
                new SeparatorSetting("Render"),
                showSaved, colorSaved
        );
    }

    @Override
    public void deactivate() {
        restoreKeys();
        savedPos = null;
        pathHistory.clear();
        returnTargetIndex = 0;
        isReturning = false;
        pressed = false;
        currentDir = null;
        sameDirCounter = 0;
        lastPos = null;
        stuckCounter = 0;
        lastDist = 0;
        noProgressCounter = 0;
        AngleConnection.INSTANCE.removeRotations(TaskPriority.PEEK_ASSIST);
    }

    @EventHandler
    public void on(ShootEvent e) {
        if (autoRestore.isValue() && savedPos != null) {
            restore();
        }
    }

    @EventHandler
    public void onKey(KeyEvent e) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (e.isKeyDown(backBind.getKey())) {
            if (isReturning) {
                Notifications.getInstance().addNotification("Return stopped", 2000);
                isReturning = false;
                restoreKeys();
                return;
            }

            if (savedPos == null) {
                Vec3d saveTarget = resolveGroundSavePos();
                if (saveTarget == null) {
                    Notifications.getInstance().addNotification("Cannot save pos in air", 1500);
                    return;
                }
                savedPos = saveTarget;
                pathHistory.clear();
                pathHistory.add(savedPos);
                returnTargetIndex = 0;
                isReturning = false;
                Notifications.getInstance().addNotification("Pos saved", 1000);
            } else if (autoRestore.isValue()) {
                savedPos = null;
                pathHistory.clear();
                returnTargetIndex = 0;
                isReturning = false;
                Notifications.getInstance().addNotification("Pos removed", 1000);
            } else {
                double dy = mc.player.getY() - savedPos.y;
                if (Math.abs(dy) > yThreshold.getValue()) {
                    Notifications.getInstance().addNotification("Return cancelled", 2000);
                    savedPos = null;
                    isReturning = false;
                    restoreKeys();
                } else {
                    restore();
                }
            }
        }
    }

    private Vec3d resolveGroundSavePos() {
        if (mc.player == null || mc.world == null) return null;
        Vec3d pos = mc.player.getEntityPos();
        if (mc.player.isOnGround()) {
            return pos;
        }
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                pos.add(0, 0.05, 0),
                pos.add(0, -0.35, 0),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        if (hit != null && hit.getType() == HitResult.Type.BLOCK && pos.y - hit.getPos().y <= 0.35) {
            return new Vec3d(pos.x, hit.getPos().y, pos.z);
        }
        return null;
    }

    private void restore() {
        isReturning = true;
        returnTargetIndex = pathHistory.isEmpty() ? 0 : pathHistory.size() - 1;
        Notifications.getInstance().addNotification("Return...", 1000);
        lastPos = mc.player.getEntityPos();
        stuckCounter = 0;
        lastDist = mc.player.getEntityPos().distanceTo(savedPos);
        noProgressCounter = 0;
        currentDir = null;
        sameDirCounter = 0;
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (showSaved.isValue() && savedPos != null) {
            Render3D.drawBox(new Box(
                    savedPos.x - 0.3,
                    savedPos.y - 0.0,
                    savedPos.z - 0.3,
                    savedPos.x + 0.3,
                    savedPos.y + 0.1,
                    savedPos.z + 0.3
            ), colorSaved.getColorWithAlpha(), 1f);
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || savedPos == null) {
            if (!isReturning && (lastForward || lastBack || lastLeft || lastRight)) {
                restoreKeys();
            }
            return;
        }

        if (!isReturning) {
            if (lastForward || lastBack || lastLeft || lastRight) {
                restoreKeys();
            }
            Vec3d currentPos = mc.player.getEntityPos();
            if (pathHistory.isEmpty()) {
                pathHistory.add(savedPos);
            }
            Vec3d lastRecorded = pathHistory.get(pathHistory.size() - 1);
            if (currentPos.distanceTo(lastRecorded) >= 0.45) {
                pathHistory.add(currentPos);
                if (pathHistory.size() > 120) {
                    pathHistory.remove(1);
                }
            }
            return;
        }

        double dy = mc.player.getY() - savedPos.y;
        if (Math.abs(dy) > yThreshold.getValue()) {
            Notifications.getInstance().addNotification("Y-drop, return cancelled", 2000);
            isReturning = false;
            savedPos = null;
            pressed = false;
            restoreKeys();
            return;
        }

        double dist = mc.player.getEntityPos().distanceTo(savedPos);
        if (dist < 0.25) {
            mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
            isReturning = false;
            pathHistory.clear();
            if (clearAfterReturn.isValue()) {
                savedPos = null;
            } else {
                pathHistory.add(savedPos);
            }
            returnTargetIndex = 0;
            restoreKeys();
            Notifications.getInstance().addNotification("Return completed", 1000);
            return;
        }

        if (dist >= lastDist - 0.01) {
            noProgressCounter++;
        } else {
            noProgressCounter = 0;
        }
        lastDist = dist;

        if (noProgressCounter > NO_PROGRESS_THRESHOLD) {
            Notifications.getInstance().addNotification("It is impossible to achieve the goal", 2000);
            isReturning = false;
            savedPos = null;
            restoreKeys();
            return;
        }

        if (lastPos != null && mc.player.getEntityPos().distanceTo(lastPos) < 0.01) {
            stuckCounter++;
        } else {
            stuckCounter = 0;
        }
        lastPos = mc.player.getEntityPos();

        if (stuckCounter > STUCK_THRESHOLD) {
            currentDir = null;
            stuckCounter = 0;
        }

        Vec3d waypoint = resolveWaypoint();
        if (waypoint.y - mc.player.getY() > 0.65 && mc.player.getEntityPos().distanceTo(waypoint) < 1.5) {
            Notifications.getInstance().addNotification("Jump required, return cancelled", 2000);
            isReturning = false;
            restoreKeys();
            return;
        }
        Vec3d chosenDir = chooseDirection(waypoint);
        if (chosenDir == null) {
            Notifications.getInstance().addNotification("There is no way to the goal", 2000);
            isReturning = false;
            savedPos = null;
            restoreKeys();
            return;
        }

        setKeysFromDirection(chosenDir);
    }

    private Vec3d resolveWaypoint() {
        if (pathHistory.isEmpty()) {
            return savedPos;
        }
        Vec3d playerPos = mc.player.getEntityPos();
        returnTargetIndex = Math.max(0, Math.min(returnTargetIndex, pathHistory.size() - 1));

        for (int i = 0; i <= returnTargetIndex; i++) {
            if (isLineClear(playerPos, pathHistory.get(i))) {
                returnTargetIndex = i;
                break;
            }
        }

        while (returnTargetIndex > 0 && playerPos.distanceTo(pathHistory.get(returnTargetIndex)) < 0.45) {
            returnTargetIndex--;
        }

        return pathHistory.get(returnTargetIndex);
    }

    private boolean isLineClear(Vec3d from, Vec3d to) {
        if (mc.world == null || mc.player == null) return false;
        Vec3d dir = to.subtract(from);
        double horizLen = Math.hypot(dir.x, dir.z);
        double sideX = horizLen > 1e-4 ? (-dir.z / horizLen) * 0.35 : 0.35;
        double sideZ = horizLen > 1e-4 ? (dir.x / horizLen) * 0.35 : 0.0;

        return isRayClear(from, to)
                && isRayClear(from.add(sideX, 0, sideZ), to.add(sideX, 0, sideZ))
                && isRayClear(from.add(-sideX, 0, -sideZ), to.add(-sideX, 0, -sideZ));
    }

    private boolean isRayClear(Vec3d from, Vec3d to) {
        BlockHitResult low = mc.world.raycast(new RaycastContext(
                from.add(0, 0.4, 0),
                to.add(0, 0.4, 0),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        if (low != null && low.getType() != HitResult.Type.MISS) {
            return false;
        }
        BlockHitResult high = mc.world.raycast(new RaycastContext(
                from.add(0, 1.5, 0),
                to.add(0, 1.5, 0),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        return high == null || high.getType() == HitResult.Type.MISS;
    }

    private Vec3d chooseDirection(Vec3d target) {
        Vec3d playerPos = mc.player.getEntityPos();
        Vec3d dirToTarget = target.subtract(playerPos);
        Vec3d horizontalDir = new Vec3d(dirToTarget.x, 0, dirToTarget.z);
        double length = horizontalDir.length();
        if (length < 0.001) return null;

        double[] offsets;
        if (currentDir != null && sameDirCounter < 5) {
            offsets = new double[]{0};
        } else {
            offsets = new double[]{0, 45, -45, 90, -90, 135, -135, 180};
        }

        Vec3d bestDir = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (double offset : offsets) {
            Vec3d testDir = rotateVector(horizontalDir.normalize(), Math.toRadians(offset));
            if (isPathClear(testDir)) {
                Vec3d newPos = playerPos.add(testDir.normalize().multiply(0.5));
                double newDist = newPos.distanceTo(target);
                double safety = getSafetyScore(newPos);
                double score = (lastDist - newDist) - Math.abs(offset) * 0.1 + safety;

                if (currentDir != null && testDir.distanceTo(currentDir) < 0.1) {
                    score += 0.5;
                }

                if (score > bestScore) {
                    bestScore = score;
                    bestDir = testDir;
                }
            }
        }

        if (bestDir == null) {
            for (double offset : new double[]{0, 45, -45, 90, -90, 135, -135, 180}) {
                Vec3d testDir = rotateVector(horizontalDir.normalize(), Math.toRadians(offset));
                if (isPathClear(testDir)) {
                    bestDir = testDir;
                    break;
                }
            }
        }

        if (bestDir != null) {
            if (currentDir == null || bestDir.distanceTo(currentDir) > 0.1) {
                currentDir = bestDir;
                sameDirCounter = 0;
            } else {
                sameDirCounter++;
            }
        }

        return bestDir;
    }

    private double getSafetyScore(Vec3d pos) {
        int blockCount = 0;
        int radius = 1;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    BlockPos bp = new BlockPos((int)Math.floor(pos.x + dx), (int)Math.floor(pos.y + dy), (int)Math.floor(pos.z + dz));
                    BlockState state = mc.world.getBlockState(bp);

                    if (state.isFullCube(mc.world, bp)) {
                        blockCount++;
                    }
                }
            }
        }

        return -blockCount * 0.15;
    }

    private Vec3d rotateVector(Vec3d vec, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3d(
                vec.x * cos - vec.z * sin,
                0,
                vec.x * sin + vec.z * cos
        );
    }

    private boolean isPathClear(Vec3d dir) {
        if (dir.lengthSquared() < 1e-6) return false;
        Vec3d norm = dir.normalize();
        double step = 0.5;
        Box testBox = mc.player.getBoundingBox().offset(norm.x * step, 0.61, norm.z * step);
        int minX = (int) Math.floor(testBox.minX);
        int maxX = (int) Math.floor(testBox.maxX);
        int minY = (int) Math.floor(testBox.minY);
        int maxY = (int) Math.floor(testBox.maxY);
        int minZ = (int) Math.floor(testBox.minZ);
        int maxZ = (int) Math.floor(testBox.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockState state = mc.world.getBlockState(new BlockPos(x, y, z));
                    if (state.isFullCube(mc.world, new BlockPos(x, y, z))) {
                        Box blockBox = new Box(x, y, z, x + 1, y + 1, z + 1);
                        if (blockBox.intersects(testBox)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private void setKeysFromDirection(Vec3d dir) {
        if (dir.lengthSquared() < 1e-6) {
            setKeys(false, false, false, false);
            return;
        }
        float targetYaw = (float) (MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(dir.z, dir.x)) - 90));
        float currentYaw = mc.player.getYaw();
        float deltaYaw = MathHelper.wrapDegrees(targetYaw - currentYaw);
        double deltaRad = Math.toRadians(deltaYaw);
        double forwardComponent = Math.cos(deltaRad);
        double rightComponent = Math.sin(deltaRad);

        final double THRESHOLD = 0.3;
        boolean forward = forwardComponent > THRESHOLD;
        boolean back = forwardComponent < -THRESHOLD;
        boolean right = rightComponent > THRESHOLD;
        boolean left = rightComponent < -THRESHOLD;

        final double HYSTERESIS = 0.15;
        if (lastForward && forwardComponent > THRESHOLD - HYSTERESIS) forward = true;
        if (lastBack && forwardComponent < -THRESHOLD + HYSTERESIS) back = true;
        if (lastRight && rightComponent > THRESHOLD - HYSTERESIS) right = true;
        if (lastLeft && rightComponent < -THRESHOLD + HYSTERESIS) left = true;

        if (!forward && !back && !left && !right) {
            forward = true;
        }

        setKeys(forward, back, left, right);

//        if (useRotation.isValue()) {
//            Angle targetAngle = new Angle(targetYaw, mc.player.getPitch());
//            AngleConnection.INSTANCE.rotateTo(
//                    targetAngle,
//                    new AngleConfig(new LinearConstructor(), true, false, true),
//                    1,
//                    TaskPriority.PEEK_ASSIST
//            );
//        }
    }

    private void setKeys(boolean forward, boolean back, boolean left, boolean right) {
        mc.options.forwardKey.setPressed(forward);
        mc.options.sprintKey.setPressed(forward && !back);
        mc.options.backKey.setPressed(back);
        mc.options.leftKey.setPressed(left);
        mc.options.rightKey.setPressed(right);

        lastForward = forward;
        lastBack = back;
        lastLeft = left;
        lastRight = right;
    }

    private void restoreKeys() {
        mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
        KeyBindUtil.setInputPressed(mc.options.sprintKey);
        KeyBindUtil.setInputPressed(mc.options.forwardKey);
        KeyBindUtil.setInputPressed(mc.options.backKey);
        KeyBindUtil.setInputPressed(mc.options.leftKey);
        KeyBindUtil.setInputPressed(mc.options.rightKey);
        lastForward = lastBack = lastLeft = lastRight = false;
        lastPos = null;
        stuckCounter = 0;
        lastDist = 0;
        noProgressCounter = 0;
        currentDir = null;
        sameDirCounter = 0;
        AngleConnection.INSTANCE.removeRotations(TaskPriority.PEEK_ASSIST);
    }
}