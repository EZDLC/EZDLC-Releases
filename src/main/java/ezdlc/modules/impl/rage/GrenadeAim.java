package ezdlc.modules.impl.rage;

import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.types.EventType;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.RotationUpdateEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.render.ItemHelper;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.math.Projection;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;
import org.joml.Vector4d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class GrenadeAim extends ModuleStructure {
    public static GrenadeAim getInstance() {
        return Instance.get(GrenadeAim.class);
    }

    private static final Box TAGS_BOX = new Box(0, 0, 0, 0, 0.3, 0);

    private record AimSolution(
            float yaw,
            float pitch,
            double error,
            double score,
            int flightTicks,
            int bounces,
            List<Vec3d> points,
            Vec3d impact,
            float speed,
            Vec3d targetPos
    ) {}

    private record TargetCandidate(UUID uuid, Vec3d pos, Vec3d velocity, CMPlayer cmPlayer, AbstractClientPlayerEntity entity) {}

    private static class TargetMotionState {
        Vec3d lastRawPos;
        Vec3d smoothedVel = Vec3d.ZERO;
        int staleTicks = 0;
        long lastSeenTick = 0;

        void update(Vec3d currentPos, long tick) {
            if (currentPos == null) return;
            if (lastRawPos == null) {
                lastRawPos = currentPos;
                lastSeenTick = tick;
                return;
            }

            Vec3d delta = currentPos.subtract(lastRawPos);
            long dt = Math.max(1L, tick - lastSeenTick);

            if (delta.lengthSquared() > 4.0) {
                smoothedVel = Vec3d.ZERO;
                lastRawPos = currentPos;
                lastSeenTick = tick;
                staleTicks = 0;
                return;
            }

            if (delta.lengthSquared() > 1e-6) {
                Vec3d instantVel = delta.multiply(1.0 / dt);
                double horiz = Math.hypot(instantVel.x, instantVel.z);
                if (horiz > 0.38) {
                    double scale = 0.38 / horiz;
                    instantVel = new Vec3d(instantVel.x * scale, instantVel.y, instantVel.z * scale);
                }
                smoothedVel = smoothedVel.multiply(0.55).add(instantVel.multiply(0.45));
                staleTicks = 0;
                lastRawPos = currentPos;
                lastSeenTick = tick;
            } else {
                staleTicks++;
                if (staleTicks >= 3) {
                    smoothedVel = smoothedVel.multiply(0.4);
                    if (smoothedVel.lengthSquared() < 1e-5) {
                        smoothedVel = Vec3d.ZERO;
                    }
                }
            }
        }
    }

    private final Map<UUID, TargetMotionState> motionStates = new HashMap<>();
    private long tickCounter = 0;

    private record EvalCandidate(
            float yaw,
            float effPitch,
            double error,
            double score,
            ItemHelper.DetailedSimulationResult res,
            Vec3d targetPos
    ) {}

    BooleanSetting silentAim = new BooleanSetting("Silent Aim", "Don't rotate camera visually")
            .setValue(true);

    BooleanSetting heGrenade = new BooleanSetting("HE Grenade", "Aim HE grenades at enemies")
            .setValue(true);

    BooleanSetting molotov = new BooleanSetting("Molotov", "Aim Molotovs at enemy feet")
            .setValue(true);

    BooleanSetting flashbang = new BooleanSetting("Flashbang", "Aim Flashbangs at enemies")
            .setValue(false);

    BooleanSetting smoke = new BooleanSetting("Smoke", "Aim Smoke at enemies")
            .setValue(false);

    BooleanSetting predictMovement = new BooleanSetting("Predict Movement", "Lead target based on grenade flight time")
            .setValue(true);

    SliderSettings predictionScale = new SliderSettings("Lead Factor", "Multiplier for movement prediction")
            .setValue(1.0F).range(0.5F, 1.3F).visible(predictMovement::isValue);

    BooleanSetting allowBounces = new BooleanSetting("Allow Bounces", "Search wall and bank-shot bounce trajectories")
            .setValue(true);

    SliderSettings maxBounces = new SliderSettings("Max Bounces", "Maximum allowed bounces for a trajectory")
            .setValue(2).range(0, 5).visible(allowBounces::isValue);

    SliderSettings maxRange = new SliderSettings("Max Range", "Max enemy distance to target")
            .setValue(26).range(8, 36);

    SliderSettings maxLandingError = new SliderSettings("Max Error", "Max acceptable landing distance from target")
            .setValue(2.2F).range(0.5F, 5.0F);

    BooleanSetting renderSolution = new BooleanSetting("Render Solution", "Draw calculated throw trajectory to enemy")
            .setValue(true);

    ColorSetting solutionColor = new ColorSetting("Solution Color", "Color of trajectory when target is locked")
            .value(0xFFFF2255);

    BooleanSetting targetTag = new BooleanSetting("Target Tag", "Render locked indicator above target")
            .setValue(true);

    private AimSolution currentSolution = null;
    private TargetCandidate lockedTarget = null;
    private int lostLockTicks = 0;
    private boolean wasHoldingGrenade = false;
    private boolean wasAttacking = false;
    private int throwHoldTicks = 0;
    private float lastValidYaw = 0.0F;
    private float lastValidPitch = 0.0F;
    @Getter
    private boolean isAiming = false;

    private float smoothTagX = 0.0F;
    private float smoothTagY = 0.0F;
    private boolean hasSmoothTag = false;

    private final List<Vec3d> interpolatedPoints = new ArrayList<>(96);
    private Vec3d interpolatedImpact = null;
    private Vec3d interpolatedPredTarget = null;
    private long lastInterpolationTime = 0L;

    public GrenadeAim() {
        super("GrenadeAim", "Automatically calculates and aims optimal grenade trajectory at enemies", ModuleCategory.RAGE);
        settings(
                new SeparatorSetting("Aim"),
                silentAim,
                new SeparatorSetting("Grenades"),
                heGrenade, molotov, flashbang, smoke,
                new SeparatorSetting("Targeting"),
                predictMovement, predictionScale, allowBounces, maxBounces, maxRange, maxLandingError,
                new SeparatorSetting("Visuals"),
                renderSolution, solutionColor, targetTag
        );
    }

    @Override
    public void deactivate() {
        clearAim();
        currentSolution = null;
        lockedTarget = null;
        wasHoldingGrenade = false;
        wasAttacking = false;
        throwHoldTicks = 0;
        lostLockTicks = 0;
        hasSmoothTag = false;
        motionStates.clear();
        interpolatedPoints.clear();
        interpolatedImpact = null;
        interpolatedPredTarget = null;
        lastInterpolationTime = 0L;
    }

    @EventHandler(Priority.HIGH)
    public void onRotation(RotationUpdateEvent e) {
        if (e.getType() != EventType.PRE) return;
        if (!isState() || mc.player == null || mc.world == null || mc.player.getGameMode() == GameMode.SPECTATOR) {
            clearAim();
            return;
        }

        if (isConflicting()) {
            clearAim();
            return;
        }

        GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
        GunType gun = detector != null ? detector.getCurrentGun() : null;
        boolean holdingGrenade = gun != null && isValidGrenade(gun);
        boolean isAttacking = mc.options.attackKey.isPressed() || mc.options.useKey.isPressed();

        if (wasAttacking && !isAttacking && holdingGrenade) {
            throwHoldTicks = 5;
        }
        wasAttacking = isAttacking;

        if (wasHoldingGrenade && !holdingGrenade) {
            throwHoldTicks = 5;
        }
        wasHoldingGrenade = holdingGrenade;

        if (holdingGrenade) {
            updateSolution(gun);
            if (currentSolution != null) {
                lastValidYaw = currentSolution.yaw();
                lastValidPitch = currentSolution.pitch();
                applyRotation(lastValidYaw, lastValidPitch);
                isAiming = true;
            } else {
                clearAim();
                currentSolution = null;
                lockedTarget = null;
            }
        } else if (throwHoldTicks > 0) {
            throwHoldTicks--;
            applyRotation(lastValidYaw, lastValidPitch);
            isAiming = true;
            if (throwHoldTicks == 0) {
                clearAim();
                currentSolution = null;
                lockedTarget = null;
            }
        } else {
            clearAim();
            currentSolution = null;
            lockedTarget = null;
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (!isState() || mc.player == null) return;

        tickCounter++;
        updateMotionStates();

        GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
        GunType gun = detector != null ? detector.getCurrentGun() : null;
        boolean holdingGrenade = gun != null && isValidGrenade(gun);

        if (!holdingGrenade && throwHoldTicks <= 0) {
            currentSolution = null;
            lockedTarget = null;
            clearAim();
        }
    }

    private void updateMotionStates() {
        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData != null && cmData.getPlayers() != null && !cmData.getPlayers().isEmpty()) {
            for (CMPlayer p : cmData.getPlayers()) {
                if (p != null && p.isAlive() && !p.isTeammate()) {
                    Vec3d pos = p.getCleanPos() != null ? p.getCleanPos() : p.getPos();
                    if (pos != null) {
                        motionStates.computeIfAbsent(p.getUuid(), id -> new TargetMotionState())
                                .update(pos, tickCounter);
                    }
                }
            }
        } else if (mc.world != null) {
            for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
                if (p != null && p != mc.player && p.isAlive() && !p.isTeammate(mc.player)) {
                    motionStates.computeIfAbsent(p.getUuid(), id -> new TargetMotionState())
                            .update(p.getEntityPos(), tickCounter);
                }
            }
        }

        motionStates.entrySet().removeIf(entry -> tickCounter - entry.getValue().lastSeenTick > 60);
    }

    private boolean isConflicting() {
        AutoShoot as = AutoShoot.getInstance();
        return as != null && as.isState() && (as.isSpraying() || as.getCurrentTarget() != null);
    }

    private void applyRotation(float yaw, float pitch) {
        if (silentAim.isValue()) {
            AngleConnection.INSTANCE.rotateTo(
                    new Angle(yaw, pitch),
                    1,
                    TaskPriority.GRENADE_AIM
            );
        } else {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.GRENADE_AIM);
            Angle adj = Angle.adjustSensitivity(yaw, pitch, mc.player.getYaw(), mc.player.getPitch());
            mc.player.setYaw(adj.getYaw());
            mc.player.setPitch(adj.getPitch());
        }
    }

    private void clearAim() {
        if (isAiming) {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.GRENADE_AIM);
            isAiming = false;
        }
    }

    private boolean isValidGrenade(GunType gun) {
        if (gun == null) return false;
        return switch (gun) {
            case HE_GRENADE -> heGrenade.isValue();
            case T_MOLOTOV, CT_MOLOTOV -> molotov.isValue();
            case FLASHBANG -> flashbang.isValue();
            case SMOKE -> smoke.isValue();
            default -> false;
        };
    }

    private boolean isSameTarget(TargetCandidate a, TargetCandidate b) {
        if (a == null || b == null) return false;
        return a.uuid() != null && a.uuid().equals(b.uuid());
    }

    private void updateSolution(GunType gun) {
        ItemHelper helper = ItemHelper.getInstance();
        if (helper == null) return;

        List<TargetCandidate> candidates = getTargetCandidates();
        if (candidates.isEmpty()) {
            currentSolution = null;
            lockedTarget = null;
            lostLockTicks = 0;
            return;
        }

        Vec3d eyePos = mc.player.getEyePos();
        Vec3d playerVel = mc.player.getVelocity();
        boolean onGround = mc.player.isOnGround();

        candidates.sort(Comparator.comparingDouble(t -> {
            Vec3d toT = t.pos().subtract(eyePos);
            float yawTo = (float) Math.toDegrees(Math.atan2(-toT.x, toT.z));
            float diff = Math.abs(MathHelper.wrapDegrees(yawTo - mc.player.getYaw()));
            double stickiness = isSameTarget(lockedTarget, t) ? -4.0 : 0.0;
            return diff * 0.15 + toT.length() + stickiness;
        }));

        AimSolution best = null;
        TargetCandidate bestTarget = null;
        int evaluated = 0;
        double baseMaxRange = maxRange.getInt();

        for (TargetCandidate candidate : candidates) {
            boolean isLocked = isSameTarget(lockedTarget, candidate);
            double allowedRange = isLocked ? baseMaxRange + 2.0 : baseMaxRange;
            if (eyePos.distanceTo(candidate.pos()) > allowedRange) continue;
            if (evaluated >= 3) break;
            evaluated++;

            AimSolution prevSol = isLocked ? currentSolution : null;
            double allowedErr = isLocked ? maxLandingError.getValue() + 0.55 : maxLandingError.getValue();
            AimSolution sol = solveBestTrajectory(helper, eyePos, candidate, gun, playerVel, onGround, prevSol, allowedErr);
            if (sol != null) {
                double effectiveScore = isLocked ? sol.score() - 0.35 : sol.score();
                double bestEffectiveScore = (best != null && isSameTarget(lockedTarget, bestTarget)) ? best.score() - 0.35 : (best != null ? best.score() : Double.MAX_VALUE);
                if (best == null || effectiveScore < bestEffectiveScore) {
                    best = sol;
                    bestTarget = candidate;
                    if (best.score() < 0.45 && best.bounces() == 0) break;
                }
            }
        }

        if (best != null) {
            currentSolution = best;
            lockedTarget = bestTarget;
            lostLockTicks = 0;
        } else if (lockedTarget != null && currentSolution != null && lostLockTicks < 4) {
            TargetCandidate refreshed = null;
            for (TargetCandidate c : candidates) {
                if (isSameTarget(lockedTarget, c) && eyePos.distanceTo(c.pos()) <= baseMaxRange + 2.5) {
                    refreshed = c;
                    break;
                }
            }
            if (refreshed != null) {
                lockedTarget = refreshed;
                lostLockTicks++;
            } else {
                currentSolution = null;
                lockedTarget = null;
                lostLockTicks = 0;
            }
        } else {
            currentSolution = null;
            lockedTarget = null;
            lostLockTicks = 0;
        }
    }

    private Vec3d getEnemyTargetPoint(TargetCandidate candidate, GunType gun, boolean isMolotov) {
        if (candidate.cmPlayer() != null) {
            CMPlayer p = candidate.cmPlayer();
            Box bodyBox = p.getLerpedFullBodyBox();
            double feetY = bodyBox != null ? bodyBox.minY : (p.getLerpedPos() != null ? p.getLerpedPos().y - 1.4 : p.getPos().y - 1.4);
            double centerX = bodyBox != null ? bodyBox.getCenter().x : (p.getLerpedPos() != null ? p.getLerpedPos().x : p.getPos().x);
            double centerZ = bodyBox != null ? bodyBox.getCenter().z : (p.getLerpedPos() != null ? p.getLerpedPos().z : p.getPos().z);

            if (isMolotov) {
                return new Vec3d(centerX, feetY, centerZ);
            } else if (gun == GunType.HE_GRENADE) {
                return new Vec3d(centerX, feetY + 0.15, centerZ);
            } else {
                return new Vec3d(centerX, feetY + 1.2, centerZ);
            }
        } else if (candidate.entity() != null) {
            AbstractClientPlayerEntity e = candidate.entity();
            double feetY = e.getY();
            double centerX = e.getX();
            double centerZ = e.getZ();

            if (isMolotov) {
                return new Vec3d(centerX, feetY, centerZ);
            } else if (gun == GunType.HE_GRENADE) {
                return new Vec3d(centerX, feetY + 0.15, centerZ);
            } else {
                return new Vec3d(centerX, feetY + 1.2, centerZ);
            }
        }
        return candidate.pos();
    }

    private Vec3d predictTargetPoint(TargetCandidate candidate, GunType gun, boolean isMolotov, int flightTicks) {
        Vec3d basePoint = getEnemyTargetPoint(candidate, gun, isMolotov);
        if (!predictMovement.isValue() || flightTicks <= 0 || mc.world == null) {
            return basePoint;
        }

        Vec3d vel = candidate.velocity().multiply(predictionScale.getValue());
        if (vel.lengthSquared() < 1e-5) {
            return basePoint;
        }

        double leadTicks = Math.min(flightTicks, 45);
        double feetY = getEnemyFeetY(candidate);
        double yOffset = basePoint.y - feetY;

        Vec3d pos = new Vec3d(basePoint.x, feetY, basePoint.z);
        double vx = vel.x;
        double vy = vel.y;
        double vz = vel.z;
        boolean onGround = isPositionOnGround(pos.x, pos.y, pos.z);
        if (onGround && vy < 0.0) {
            vy = 0.0;
        }

        int steps = Math.min(4, Math.max(1, (int) Math.ceil(leadTicks / 8.0)));
        double dt = leadTicks / steps;

        for (int s = 0; s < steps; s++) {
            Vec3d horizStep = new Vec3d(vx * dt, 0.0, vz * dt);
            if (horizStep.lengthSquared() > 1e-6) {
                Vec3d waistOrigin = new Vec3d(pos.x, pos.y + 0.6, pos.z);
                BlockHitResult wallHit = mc.world.raycast(new RaycastContext(
                        waistOrigin,
                        waistOrigin.add(horizStep),
                        RaycastContext.ShapeType.COLLIDER,
                        RaycastContext.FluidHandling.NONE,
                        mc.player
                ));

                if (wallHit.getType() == HitResult.Type.BLOCK && mc.world.getBlockState(wallHit.getBlockPos()).getBlock() != Blocks.BARRIER) {
                    Vec3d toHit = wallHit.getPos().subtract(waistOrigin);
                    double hitLen = toHit.length();
                    Vec3d safeApproach = hitLen > 0.35 ? toHit.multiply((hitLen - 0.35) / hitLen) : Vec3d.ZERO;
                    Vec3d remaining = horizStep.subtract(safeApproach);

                    Vec3d normal = new Vec3d(
                            wallHit.getSide().getOffsetX(),
                            0.0,
                            wallHit.getSide().getOffsetZ()
                    );
                    double dot = remaining.dotProduct(normal);
                    Vec3d slide = dot < 0.0 ? remaining.subtract(normal.multiply(dot)) : remaining;

                    pos = pos.add(safeApproach);
                    if (slide.lengthSquared() > 1e-6) {
                        Vec3d slideOrigin = new Vec3d(pos.x, pos.y + 0.6, pos.z);
                        BlockHitResult slideHit = mc.world.raycast(new RaycastContext(
                                slideOrigin,
                                slideOrigin.add(slide),
                                RaycastContext.ShapeType.COLLIDER,
                                RaycastContext.FluidHandling.NONE,
                                mc.player
                        ));
                        if (slideHit.getType() == HitResult.Type.MISS || mc.world.getBlockState(slideHit.getBlockPos()).getBlock() == Blocks.BARRIER) {
                            pos = pos.add(slide);
                        } else {
                            Vec3d toSlideHit = slideHit.getPos().subtract(slideOrigin);
                            double sLen = toSlideHit.length();
                            if (sLen > 0.35) {
                                pos = pos.add(toSlideHit.multiply((sLen - 0.35) / sLen));
                            }
                        }
                    }
                } else {
                    pos = pos.add(horizStep);
                }
            }

            if (!onGround || vy > 0.02) {
                vy -= 0.08 * dt;
                double nextY = pos.y + vy * dt;
                if (vy < 0.0) {
                    BlockHitResult floorHit = mc.world.raycast(new RaycastContext(
                            new Vec3d(pos.x, pos.y + 0.1, pos.z),
                            new Vec3d(pos.x, nextY - 0.05, pos.z),
                            RaycastContext.ShapeType.COLLIDER,
                            RaycastContext.FluidHandling.NONE,
                            mc.player
                    ));
                    if (floorHit.getType() == HitResult.Type.BLOCK && mc.world.getBlockState(floorHit.getBlockPos()).getBlock() != Blocks.BARRIER) {
                        pos = new Vec3d(pos.x, floorHit.getPos().y, pos.z);
                        vy = 0.0;
                        onGround = true;
                    } else {
                        pos = new Vec3d(pos.x, nextY, pos.z);
                    }
                } else {
                    pos = new Vec3d(pos.x, nextY, pos.z);
                }
            }
        }

        return new Vec3d(pos.x, pos.y + yOffset, pos.z);
    }

    private boolean isPositionOnGround(double x, double feetY, double z) {
        if (mc.world == null) return true;
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                new Vec3d(x, feetY + 0.1, z),
                new Vec3d(x, feetY - 0.2, z),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        return hit.getType() == HitResult.Type.BLOCK && mc.world.getBlockState(hit.getBlockPos()).getBlock() != Blocks.BARRIER;
    }

    private double getEnemyFeetY(TargetCandidate candidate) {
        if (candidate.cmPlayer() != null) {
            CMPlayer p = candidate.cmPlayer();
            Box bodyBox = p.getLerpedFullBodyBox();
            if (bodyBox != null) return bodyBox.minY;
            Vec3d pos = p.getLerpedPos() != null ? p.getLerpedPos() : p.getPos();
            return pos != null ? pos.y - 1.4 : candidate.pos().y - 1.4;
        }
        if (candidate.entity() != null) {
            return candidate.entity().getY();
        }
        return candidate.pos().y;
    }

    private boolean hasDetonationLos(Vec3d impact, Vec3d predictedTarget, boolean isMolotov) {
        if (mc.world == null) return true;
        Vec3d from = impact.add(0.0, 0.15, 0.0);
        Vec3d to = isMolotov ? predictedTarget.add(0.0, 0.5, 0.0) : predictedTarget.add(0.0, 0.65, 0.0);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                from,
                to,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        return hit.getType() == HitResult.Type.MISS || mc.world.getBlockState(hit.getBlockPos()).getBlock() == Blocks.BARRIER;
    }

    private AimSolution solveBestTrajectory(
            ItemHelper helper,
            Vec3d eyePos,
            TargetCandidate candidate,
            GunType gun,
            Vec3d playerVel,
            boolean onGround,
            AimSolution prevSolution,
            double maxAllowedError
    ) {
        boolean isMolotov = helper.isMolotov(gun);
        Vec3d baseTarget = getEnemyTargetPoint(candidate, gun, isMolotov);

        double baseDx = baseTarget.x - eyePos.x;
        double baseDz = baseTarget.z - eyePos.z;
        double baseDistHoriz = Math.hypot(baseDx, baseDz);
        if (baseDistHoriz < 0.01) return null;

        Vec3d effectiveMotion = helper.getEffectivePlayerMotion(playerVel, onGround);

        boolean attack = mc.options.attackKey.isPressed();
        boolean use = mc.options.useKey.isPressed();
        float fullSpeed = helper.getThrowSpeed(true, false);
        float weakSpeed = helper.getThrowSpeed(false, true);
        float medSpeed = helper.getThrowSpeed(true, true);

        float[] speeds;
        boolean[] speedAttack;
        boolean[] speedUse;
        if (attack && use) {
            speeds = new float[]{ medSpeed };
            speedAttack = new boolean[]{ true };
            speedUse = new boolean[]{ true };
        } else if (use && !attack) {
            speeds = new float[]{ weakSpeed };
            speedAttack = new boolean[]{ false };
            speedUse = new boolean[]{ true };
        } else if (attack && !use) {
            speeds = new float[]{ fullSpeed };
            speedAttack = new boolean[]{ true };
            speedUse = new boolean[]{ false };
        } else if (baseDistHoriz < 9.0) {
            speeds = new float[]{ fullSpeed, medSpeed, weakSpeed };
            speedAttack = new boolean[]{ true, true, false };
            speedUse = new boolean[]{ false, true, true };
        } else if (baseDistHoriz < 16.0) {
            speeds = new float[]{ fullSpeed, medSpeed };
            speedAttack = new boolean[]{ true, true };
            speedUse = new boolean[]{ false, true };
        } else {
            speeds = new float[]{ fullSpeed };
            speedAttack = new boolean[]{ true };
            speedUse = new boolean[]{ false };
        }

        int maxTicks = helper.getSimulationTicks(gun);
        boolean isTimer = (gun == GunType.FLASHBANG || gun == GunType.HE_GRENADE);
        boolean hasMotion = Math.abs(effectiveMotion.x) + Math.abs(effectiveMotion.z) > 0.02;
        int allowedBounces = allowBounces.isValue() ? maxBounces.getInt() : 0;

        AimSolution bestSolution = null;

        for (int s = 0; s < speeds.length; s++) {
            float speed = speeds[s];
            Vec3d startPos = helper.getThrowStart(eyePos, speedAttack[s], speedUse[s]);
            if (helper.jumpthrowPreview.isValue() && onGround) {
                startPos = startPos.add(0.0, 0.45, 0.0).add(effectiveMotion.multiply(0.4));
            } else if (!onGround) {
                startPos = startPos.add(effectiveMotion.multiply(0.2));
            }

            int estTicks = MathHelper.clamp((int) Math.round(baseDistHoriz / Math.max(0.25, speed)), 4, maxTicks);
            Vec3d estTarget = predictTargetPoint(candidate, gun, isMolotov, estTicks);
            double dx = estTarget.x - eyePos.x;
            double dz = estTarget.z - eyePos.z;
            double distHoriz = Math.hypot(dx, dz);
            if (distHoriz < 0.01) {
                dx = baseDx;
                dz = baseDz;
                distHoriz = baseDistHoriz;
            }
            float baseYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));

            List<EvalCandidate> topBasins = new ArrayList<>(4);
            EvalCandidate bestDirect = null;

            if (prevSolution != null && Math.abs(prevSolution.speed() - speed) < 0.01F) {
                float prevEffPitch = ItemHelper.toEffectivePitch(prevSolution.pitch());
                EvalCandidate warmEval = evaluateCandidate(
                        helper, eyePos, startPos, prevSolution.yaw(), prevEffPitch, speed,
                        effectiveMotion, maxTicks, isMolotov, isTimer,
                        candidate, gun, allowedBounces
                );
                if (warmEval != null) {
                    insertBasin(topBasins, warmEval, 3);
                }
            }

            for (float effPitch = -82.0F; effPitch <= 65.0F; effPitch += 1.5F) {
                float effPitchRad = (float) Math.toRadians(effPitch);
                double horizSpeed = speed * Math.cos(effPitchRad);
                double desiredVx = (dx / distHoriz) * horizSpeed;
                double desiredVz = (dz / distHoriz) * horizSpeed;
                double neededVx = desiredVx - effectiveMotion.x;
                double neededVz = desiredVz - effectiveMotion.z;
                float compYaw = (float) Math.toDegrees(Math.atan2(-neededVx, neededVz));

                float[] testYaws = hasMotion
                        ? new float[]{ compYaw, compYaw - 2.0F, compYaw + 2.0F }
                        : new float[]{ baseYaw };

                for (float testYaw : testYaws) {
                    EvalCandidate eval = evaluateCandidate(
                            helper, eyePos, startPos, testYaw, effPitch, speed,
                            effectiveMotion, maxTicks, isMolotov, isTimer,
                            candidate, gun, allowedBounces
                    );
                    if (eval != null) {
                        if (bestDirect == null || eval.score() < bestDirect.score()) {
                            bestDirect = eval;
                        }
                        insertBasin(topBasins, eval, 3);
                    }
                }
            }

            if (allowedBounces >= 1 && (bestDirect == null || bestDirect.score() > 0.85)) {
                float[] yawOffsets = {-108.0F, -88.0F, -70.0F, -55.0F, -42.0F, -30.0F, -20.0F, -10.0F,
                        10.0F, 20.0F, 30.0F, 42.0F, 55.0F, 70.0F, 88.0F, 108.0F};
                float[] bouncePitches = {-45.0F, -32.0F, -20.0F, -10.0F, 0.0F, 10.0F, 22.0F, 35.0F};

                for (float yawOff : yawOffsets) {
                    float testYaw = MathHelper.wrapDegrees(baseYaw + yawOff);
                    for (float effPitch : bouncePitches) {
                        EvalCandidate eval = evaluateCandidate(
                                helper, eyePos, startPos, testYaw, effPitch, speed,
                                effectiveMotion, maxTicks, isMolotov, isTimer,
                                candidate, gun, allowedBounces
                        );
                        if (eval != null) {
                            insertBasin(topBasins, eval, 3);
                        }
                    }
                }
            }

            EvalCandidate bestRefined = null;
            float[] yawSteps = {2.0F, 0.75F, 0.25F};
            float[] pitchSteps = {1.5F, 0.6F, 0.2F};

            for (EvalCandidate basin : topBasins) {
                EvalCandidate current = basin;
                for (int level = 0; level < yawSteps.length; level++) {
                    float yStep = yawSteps[level];
                    float pStep = pitchSteps[level];
                    float centerYaw = current.yaw();
                    float centerPitch = current.effPitch();

                    for (int yi = -2; yi <= 2; yi++) {
                        float fineYaw = MathHelper.wrapDegrees(centerYaw + yi * yStep);
                        for (int pi = -2; pi <= 2; pi++) {
                            if (yi == 0 && pi == 0) continue;
                            float finePitch = MathHelper.clamp(centerPitch + pi * pStep, -85.0F, 70.0F);
                            EvalCandidate eval = evaluateCandidate(
                                    helper, eyePos, startPos, fineYaw, finePitch, speed,
                                    effectiveMotion, maxTicks, isMolotov, isTimer,
                                    candidate, gun, allowedBounces
                            );
                            if (eval != null && eval.score() < current.score()) {
                                current = eval;
                            }
                        }
                    }
                }
                if (bestRefined == null || current.score() < bestRefined.score()) {
                    bestRefined = current;
                }
            }

            if (bestRefined != null && bestRefined.error() <= maxAllowedError) {
                float rawPitch = ItemHelper.toRawPitch(bestRefined.effPitch());
                if (bestSolution == null || bestRefined.score() < bestSolution.score()) {
                    bestSolution = new AimSolution(
                            bestRefined.yaw(),
                            rawPitch,
                            bestRefined.error(),
                            bestRefined.score(),
                            bestRefined.res().flightTicks(),
                            bestRefined.res().bounces(),
                            bestRefined.res().points(),
                            bestRefined.res().impact(),
                            speed,
                            bestRefined.targetPos()
                    );
                }
            }
        }

        return bestSolution;
    }

    private EvalCandidate evaluateCandidate(
            ItemHelper helper,
            Vec3d eyePos,
            Vec3d startPos,
            float yaw,
            float effPitch,
            float speed,
            Vec3d effectiveMotion,
            int maxTicks,
            boolean isMolotov,
            boolean isTimer,
            TargetCandidate candidate,
            GunType gun,
            int allowedBounces
    ) {
        Vec3d look = AngleConnection.getVectorFromRotation(yaw, effPitch).normalize();
        Vec3d velocity = look.multiply(speed).add(effectiveMotion);

        ItemHelper.DetailedSimulationResult res = helper.simulateDetailed(startPos, velocity, maxTicks, isMolotov, isTimer);
        if (res == null || res.impact() == null) return null;
        if (res.bounces() > allowedBounces) return null;

        Vec3d impact = res.impact();
        if ((gun == GunType.HE_GRENADE || isMolotov) && impact.distanceTo(eyePos) < 2.2) {
            return null;
        }

        Vec3d predictedTarget = predictTargetPoint(candidate, gun, isMolotov, res.flightTicks());
        double distError = calculateError(impact, predictedTarget, isMolotov);

        double losPenalty = 0.0;
        if ((gun == GunType.HE_GRENADE || gun == GunType.FLASHBANG || isMolotov)
                && distError <= maxLandingError.getValue() + 1.5
                && !hasDetonationLos(impact, predictedTarget, isMolotov)) {
            losPenalty = isMolotov ? 2.0 : 3.5;
        }

        double score = distError
                + res.flightTicks() * 0.025
                + res.bounces() * 0.18
                + losPenalty;

        return new EvalCandidate(yaw, effPitch, distError, score, res, predictedTarget);
    }

    private void insertBasin(List<EvalCandidate> basins, EvalCandidate candidate, int maxBasins) {
        for (int i = 0; i < basins.size(); i++) {
            EvalCandidate existing = basins.get(i);
            float dy = Math.abs(MathHelper.wrapDegrees(existing.yaw() - candidate.yaw()));
            float dp = Math.abs(existing.effPitch() - candidate.effPitch());
            if (dy < 8.0F && dp < 8.0F) {
                if (candidate.score() < existing.score()) {
                    basins.set(i, candidate);
                    basins.sort(Comparator.comparingDouble(EvalCandidate::score));
                }
                return;
            }
        }

        if (basins.size() < maxBasins) {
            basins.add(candidate);
            basins.sort(Comparator.comparingDouble(EvalCandidate::score));
        } else if (candidate.score() < basins.getLast().score()) {
            basins.set(basins.size() - 1, candidate);
            basins.sort(Comparator.comparingDouble(EvalCandidate::score));
        }
    }

    private double calculateError(Vec3d impact, Vec3d targetPos, boolean isMolotov) {
        if (impact == null) return Double.MAX_VALUE;

        if (isMolotov) {
            double horiz = Math.hypot(impact.x - targetPos.x, impact.z - targetPos.z);
            double vert = Math.abs(impact.y - targetPos.y);
            return horiz + vert * 0.65;
        }

        return impact.distanceTo(targetPos);
    }

    private Vec3d clampEnemyVelocity(Vec3d rawVel, boolean onGround) {
        if (rawVel == null || rawVel.lengthSquared() > 1.0) return Vec3d.ZERO;
        double vy = (onGround && rawVel.y < 0.0) ? 0.0 : rawVel.y;
        double horiz = Math.hypot(rawVel.x, rawVel.z);
        if (horiz > 0.36) {
            double scale = 0.36 / horiz;
            return new Vec3d(rawVel.x * scale, vy, rawVel.z * scale);
        }
        return new Vec3d(rawVel.x, vy, rawVel.z);
    }

    private List<TargetCandidate> getTargetCandidates() {
        List<TargetCandidate> list = new ArrayList<>();
        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData != null && cmData.getPlayers() != null && !cmData.getPlayers().isEmpty()) {
            for (CMPlayer p : cmData.getPlayers()) {
                if (p != null && p.isAlive() && !p.isTeammate()) {
                    Vec3d pos = p.getLerpedPos() != null ? p.getLerpedPos() : p.getPos();
                    if (pos != null) {
                        TargetMotionState motion = motionStates.get(p.getUuid());
                        Vec3d vel = motion != null ? motion.smoothedVel : Vec3d.ZERO;
                        if (vel.lengthSquared() < 1e-6 && p.getCleanPos() != null && p.getPrevPos() != null) {
                            vel = clampEnemyVelocity(p.getCleanPos().subtract(p.getPrevPos()), true);
                        }
                        list.add(new TargetCandidate(p.getUuid(), pos, vel, p, null));
                    }
                }
            }
        }
        if (list.isEmpty() && mc.world != null) {
            for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
                if (p != null && p != mc.player && p.isAlive() && !p.isTeammate(mc.player)) {
                    TargetMotionState motion = motionStates.get(p.getUuid());
                    Vec3d vel = motion != null && motion.smoothedVel.lengthSquared() > 1e-6
                            ? motion.smoothedVel
                            : clampEnemyVelocity(p.getVelocity(), p.isOnGround());
                    list.add(new TargetCandidate(p.getUuid(), p.getEntityPos(), vel, null, p));
                }
            }
        }
        return list;
    }

    private void updateSolutionInterpolation() {
        if (currentSolution == null || currentSolution.points() == null || currentSolution.points().isEmpty()) {
            interpolatedPoints.clear();
            interpolatedImpact = null;
            interpolatedPredTarget = null;
            lastInterpolationTime = 0L;
            return;
        }

        List<Vec3d> targetPoints = currentSolution.points();
        Vec3d targetImpact = currentSolution.impact();
        Vec3d targetPred = currentSolution.targetPos();

        long now = System.currentTimeMillis();
        if (lastInterpolationTime == 0L || interpolatedPoints.isEmpty()) {
            interpolatedPoints.clear();
            interpolatedPoints.addAll(targetPoints);
            interpolatedImpact = targetImpact;
            interpolatedPredTarget = targetPred;
            lastInterpolationTime = now;
            return;
        }

        if (interpolatedPoints.get(0).squaredDistanceTo(targetPoints.get(0)) > 25.0) {
            interpolatedPoints.clear();
            interpolatedPoints.addAll(targetPoints);
            interpolatedImpact = targetImpact;
            interpolatedPredTarget = targetPred;
            lastInterpolationTime = now;
            return;
        }

        double dt = (now - lastInterpolationTime) / 1000.0;
        lastInterpolationTime = now;
        if (dt < 0.0001) return;
        if (dt > 0.1) dt = 0.1;

        double factor = 1.0 - Math.exp(-22.0 * dt);

        int targetSize = targetPoints.size();
        while (interpolatedPoints.size() < targetSize) {
            interpolatedPoints.add(interpolatedPoints.getLast());
        }
        while (interpolatedPoints.size() > targetSize) {
            interpolatedPoints.removeLast();
        }

        for (int i = 0; i < targetSize; i++) {
            Vec3d cur = interpolatedPoints.get(i);
            Vec3d target = targetPoints.get(i);
            interpolatedPoints.set(i, cur.lerp(target, factor));
        }

        if (targetImpact != null) {
            interpolatedImpact = interpolatedImpact == null
                    ? targetImpact
                    : interpolatedImpact.lerp(targetImpact, factor);
        } else {
            interpolatedImpact = null;
        }

        if (targetPred != null) {
            interpolatedPredTarget = interpolatedPredTarget == null
                    ? targetPred
                    : interpolatedPredTarget.lerp(targetPred, factor);
        } else {
            interpolatedPredTarget = null;
        }
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        if (!isState() || mc.player == null || mc.world == null) return;
        if (!renderSolution.isValue() || currentSolution == null) {
            interpolatedPoints.clear();
            interpolatedImpact = null;
            interpolatedPredTarget = null;
            lastInterpolationTime = 0L;
            return;
        }

        ItemHelper helper = ItemHelper.getInstance();
        if (helper == null) return;

        updateSolutionInterpolation();

        if (interpolatedPoints.size() >= 2) {
            int col = solutionColor.getColor();
            helper.renderTrajectoryPath(interpolatedPoints, interpolatedImpact, col, 2.0F);

            if (interpolatedImpact != null) {
                Vec3d imp = interpolatedImpact;
                Box marker = new Box(imp.x - 0.15, imp.y - 0.15, imp.z - 0.15, imp.x + 0.15, imp.y + 0.15, imp.z + 0.15);
                Render3D.drawBox(marker, col, col, 1.5F, false);
            }

            if (predictMovement.isValue() && lockedTarget != null && interpolatedPredTarget != null) {
                Vec3d pred = interpolatedPredTarget;
                if (pred.distanceTo(lockedTarget.pos()) > 0.25) {
                    Box predBox = new Box(pred.x - 0.18, pred.y - 0.05, pred.z - 0.18, pred.x + 0.18, pred.y + 0.3, pred.z + 0.18);
                    Render3D.drawBox(predBox, 0x5500FFFF, 0xFF00FFFF, 1.2F, false);
                }
            }
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!isState() || mc.player == null || mc.world == null) return;
        if (!targetTag.isValue() || currentSolution == null || lockedTarget == null) {
            hasSmoothTag = false;
            return;
        }

        Vec3d targetPos = null;
        if (lockedTarget.cmPlayer() != null) {
            targetPos = lockedTarget.cmPlayer().getLerpedPos();
            if (targetPos == null) targetPos = lockedTarget.cmPlayer().getPos();
        } else if (lockedTarget.entity() != null) {
            targetPos = lockedTarget.entity().getLerpedPos(e.getPartialTicks());
            if (targetPos == null) targetPos = lockedTarget.entity().getEntityPos();
        } else {
            targetPos = lockedTarget.pos();
        }

        if (targetPos == null) {
            hasSmoothTag = false;
            return;
        }

        Vector4d proj = Projection.getVector4D(targetPos.add(0.0, 1.85, 0.0), TAGS_BOX);
        if (proj == null || Projection.cantSee(proj)) {
            hasSmoothTag = false;
            return;
        }

        float targetX = (float) Projection.centerX(proj);
        float targetY = (float) proj.y - 2.0F;

        if (!hasSmoothTag) {
            smoothTagX = targetX;
            smoothTagY = targetY;
            hasSmoothTag = true;
        } else {
            float factor = Math.min(1.0F, e.getPartialTicks() * 0.4F + 0.25F);
            smoothTagX = MathHelper.lerp(factor, smoothTagX, targetX);
            smoothTagY = MathHelper.lerp(factor, smoothTagY, targetY);
        }

        float sx = smoothTagX;
        float sy = smoothTagY;

        double flightSeconds = currentSolution.flightTicks() / 20.0;
        String tag = currentSolution.bounces() > 0
                ? String.format(Locale.US, "GRENADE LOCK [%.1fm | %.2fs | %dB]", currentSolution.error(), flightSeconds, currentSolution.bounces())
                : String.format(Locale.US, "GRENADE LOCK [%.1fm | %.2fs]", currentSolution.error(), flightSeconds);
        float tagWidth = Fonts.INTER_SEMIBOLD.getWidth(tag, 5.0F);

        Render2D.rect(sx - tagWidth / 2.0F - 3.0F, sy - 1.0F, tagWidth + 6.0F, 9.0F, 0x88000000, 2.0F);
        Render2D.outline(sx - tagWidth / 2.0F - 3.0F, sy - 1.0F, tagWidth + 6.0F, 9.0F, 1.0F, solutionColor.getColor(), 2.0F);

        Fonts.INTER_SEMIBOLD.drawCentered(tag, sx, sy + 1.0F, 5.0F, 0xFFFFFFFF);
    }
}
