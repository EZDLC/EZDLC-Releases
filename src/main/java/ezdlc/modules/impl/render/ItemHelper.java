package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.trackers.item.ItemType;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.mixin.DisplayEntityAccessor;
import ezdlc.modules.impl.misc.DiscordRPC;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.math.Projection;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.chat.ChatMessage;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3fc;
import org.joml.Vector4d;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ItemHelper extends ModuleStructure {
    private static final double MIN_VELOCITY_SQUARED = 0.0004;
    private static final double DEFAULT_SPAWN_Y = 0.063;
    private static final float DEFAULT_THROW_SPEED = 1.070F;
    private static final float DEFAULT_WEAK_SPEED = 0.320F;
    private static final float DEFAULT_MEDIUM_SPEED = 0.695F;
    private static final double DEFAULT_GRAVITY = 0.0228;
    private static final double DEFAULT_ELASTICITY = 0.36;
    private static final double DEFAULT_GROUND_FRICTION = 0.52;
    private static final double DEFAULT_WALL_ELASTICITY = 0.50;
    private static final double DEFAULT_WALL_FRICTION = 0.50;

    private static final Identifier HE_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/he.png");
    private static final Identifier T_MOLOTOV_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/t_molotov.png");
    private static final Identifier CT_MOLOTOV_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/ct_molotov.png");
    private static final Identifier SMOKE_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/smoke.png");
    private static final Identifier FLASHBANG_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/flashbang.png");
    private static final Identifier DECOY_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/decoy.png");

    private static final Box TAGS_BOX = new Box(0, 0, 0, 0, 0.3, 0);

    private static final Vec3d[] DIRECTION_NORMALS;
    private static final double[] CIRCLE_64_COS = new double[65];
    private static final double[] CIRCLE_64_SIN = new double[65];
    private static final double[] CIRCLE_48_COS = new double[49];
    private static final double[] CIRCLE_48_SIN = new double[49];

    static {
        Direction[] dirs = Direction.values();
        DIRECTION_NORMALS = new Vec3d[dirs.length];
        for (int i = 0; i < dirs.length; i++) {
            Direction d = dirs[i];
            DIRECTION_NORMALS[i] = new Vec3d(d.getOffsetX(), d.getOffsetY(), d.getOffsetZ());
        }
        for (int i = 0; i <= 64; i++) {
            double angle = (2.0 * Math.PI * i) / 64.0 - Math.PI / 2.0;
            CIRCLE_64_COS[i] = Math.cos(angle);
            CIRCLE_64_SIN[i] = Math.sin(angle);
        }
        for (int i = 0; i <= 48; i++) {
            double angle = (2.0 * Math.PI * i) / 48.0;
            CIRCLE_48_COS[i] = Math.cos(angle);
            CIRCLE_48_SIN[i] = Math.sin(angle);
        }
    }

    private record ThrowSnapshot(
            Vec3d eyePos,
            float yaw,
            float pitch,
            Vec3d playerVel,
            boolean onGround,
            boolean attack,
            boolean use,
            GunType gun
    ) {}

    public record SimulationResult(List<Vec3d> points, Vec3d impact) {}
    public record DetailedSimulationResult(List<Vec3d> points, Vec3d impact, int flightTicks, int bounces, boolean stoppedEarly) {}
    private record BounceRecord(Vec3d pos, Vec3d normal, String label) {}
    private record DivergenceCheck(boolean diverged, int segmentIndex) {}

    private static class FlyingGrenadeTracker {
        final int entityId;
        ItemType type;
        Vec3d currentPos;
        boolean hasPredicted;
        int ticksAlive;
        int stillTicks;
        volatile List<Vec3d> predictedPoints = Collections.emptyList();
        volatile Vec3d predictedImpact = null;

        FlyingGrenadeTracker(int entityId, ItemType type, Vec3d initialPos) {
            this.entityId = entityId;
            this.type = type;
            this.currentPos = initialPos;
            this.hasPredicted = false;
            this.ticksAlive = 0;
            this.stillTicks = 0;
        }
    }

    private final Map<Integer, FlyingGrenadeTracker> flyingTrackers = new ConcurrentHashMap<>();
    private final Set<Integer> activeFlyingIds = new HashSet<>();
    private final List<Vec3d> smoothPathBuffer = new ArrayList<>(192);

    private double currentSpawnY = DEFAULT_SPAWN_Y;
    private double currentThrowSpeed = DEFAULT_THROW_SPEED;
    private double currentGravity = DEFAULT_GRAVITY;
    private double currentElasticity = DEFAULT_ELASTICITY;
    private double currentGroundFriction = DEFAULT_GROUND_FRICTION;

    private final List<Vec3d> trajectoryPoints = new ArrayList<>(96);
    private Vec3d trajectoryImpact;

    private final List<Vec3d> interpolatedInHandPoints = new ArrayList<>(96);
    private Vec3d interpolatedInHandImpact = null;
    private long lastInterpolationTime = 0L;

    private Vec3d cachedEyePos = null;
    private float cachedYaw = Float.NaN;
    private float cachedPitch = Float.NaN;
    private Vec3d cachedVel = null;
    private boolean cachedAttack = false;
    private boolean cachedUse = false;
    private GunType cachedGun = null;

    private final List<Vec3d> realTrajectory = new ArrayList<>(128);
    private final List<Vec3d> frozenPredictedTrajectory = new ArrayList<>(96);
    private Vec3d frozenPredictedImpact = null;
    private Vec3d realImpact = null;
    private ThrowSnapshot frozenSnapshot = null;
    private DisplayEntity.ItemDisplayEntity trackedGrenade = null;

    private final Set<Integer> knownEntityIds = new HashSet<>();
    private boolean wasHolding = false;
    private int lastHoldTick = 0;
    private int tickCounter = 0;
    private int throwDetectionWindow = 0;
    private int realTicks = 0;
    private int stillTicks = 0;
    private Vec3d lastEntityPos = null;
    private int bounceCount = 0;
    private double lastMeasuredBounce = -1.0;
    private double lastMeasuredFriction = -1.0;
    private final List<BounceRecord> debugBounces = new ArrayList<>();
    private int lastBounceTick = -10;
    private double lastFloorElasticity = -1.0;
    private double lastFloorFriction = -1.0;
    private double lastWallElasticity = -1.0;
    private double lastWallFriction = -1.0;
    private double lastMeasuredMargin = -1.0;

    private ThrowSnapshot lastValidSnapshot = null;
    private List<Vec3d> lastValidPoints = new ArrayList<>();
    private Vec3d lastValidImpact = null;

    private ThrowSnapshot pendingThrowSnapshot = null;
    private List<Vec3d> pendingPredictedPoints = new ArrayList<>();
    private Vec3d pendingPredictedImpact = null;

    SliderSettings lineWidth = new SliderSettings("Line Width", "Prediction line thickness")
            .setValue(1.5F).range(0.5F, 4.0F);

    ColorSetting lineColor = new ColorSetting("Line Color", "Grenade trajectory color")
            .value(0xFF62FF8E);

    BooleanSetting inHand = new BooleanSetting("In Hand", "Predict trajectory for grenade held in hand")
            .setValue(true);

    BooleanSetting alwaysShow = new BooleanSetting("Always Show", "Shows trajectory preview without grenade in hand")
            .setValue(false).visible(inHand::isValue);

    public BooleanSetting jumpthrowPreview = new BooleanSetting("Jumpthrow Preview", "Simulate trajectory as if throwing with a jump")
            .setValue(false).visible(inHand::isValue);

    BooleanSetting flyingGrenades = new BooleanSetting("Flying Grenades", "Predict trajectory for grenades flying in world")
            .setValue(true);

    BooleanSetting heRadius = new BooleanSetting("HE Radius", "Show 3-block blast radius circle for HE grenade")
            .setValue(true);

    BooleanSetting grenadeTimer = new BooleanSetting("Timer", "Show countdown timer on flying grenades")
            .setValue(true);

    BooleanSetting debugMode = new BooleanSetting("Debug Mode", "Record and compare real grenade flight path against prediction")
            .setValue(false)
            .visible(this::isDevRole);

    BooleanSetting debugChat = new BooleanSetting("Debug Chat", "Log real spawn offsets, v0 and impact error to chat")
            .setValue(true).visible(this::isDebugActive);

    ColorSetting debugRealColor = new ColorSetting("Real Path Color", "Color of real recorded grenade trajectory")
            .value(0xFFFF3333).visible(this::isDebugActive);

    ColorSetting debugPredColor = new ColorSetting("Pred Path Color", "Color of frozen predicted trajectory")
            .value(0xFF00FFCC).visible(this::isDebugActive);

    ButtonSetting clearDebugBtn = new ButtonSetting("Clear Debug", "Clear recorded trajectories")
            .visible(this::isDebugActive);

    private boolean isDevRole() {
        return "Dev".equals(DiscordRPC.resolveRole());
    }

    private boolean isDebugActive() {
        return isDevRole() && debugMode.isValue();
    }

    public static ItemHelper getInstance() {
        return Instance.get(ItemHelper.class);
    }

    public ItemHelper() {
        super("GrenadePredict", "Predicts grenade trajectories and displays item ESP", ModuleCategory.RENDER);
        clearDebugBtn.setButtonName("Clear").setRunnable(this::clearDebug);
        settings(
                new SeparatorSetting("Visuals"),
                lineWidth, lineColor, inHand, alwaysShow, jumpthrowPreview, flyingGrenades,
                new SeparatorSetting("ESP"),
                heRadius, grenadeTimer,
                new SeparatorSetting("Debug").visible(this::isDevRole),
                debugMode, debugChat, debugRealColor, debugPredColor, clearDebugBtn
        );
    }

    public void clearDebug() {
        trackedGrenade = null;
        realTrajectory.clear();
        frozenPredictedTrajectory.clear();
        frozenPredictedImpact = null;
        realImpact = null;
        realTicks = 0;
        stillTicks = 0;
        lastEntityPos = null;
        frozenSnapshot = null;
        pendingThrowSnapshot = null;
        throwDetectionWindow = 0;
        bounceCount = 0;
        lastMeasuredBounce = -1.0;
        lastMeasuredFriction = -1.0;
        debugBounces.clear();
        lastBounceTick = -10;
        lastFloorElasticity = -1.0;
        lastFloorFriction = -1.0;
        lastWallElasticity = -1.0;
        lastWallFriction = -1.0;
        lastMeasuredMargin = -1.0;
        currentSpawnY = DEFAULT_SPAWN_Y;
        currentThrowSpeed = DEFAULT_THROW_SPEED;
        currentGravity = DEFAULT_GRAVITY;
        currentElasticity = DEFAULT_ELASTICITY;
        currentGroundFriction = DEFAULT_GROUND_FRICTION;
    }

    private Vec3d lastTickPlayerPos = null;
    private Vec3d playerDeltaMotion = Vec3d.ZERO;

    @Override
    public void deactivate() {
        cachedEyePos = null;
        cachedYaw = Float.NaN;
        cachedPitch = Float.NaN;
        cachedVel = null;
        cachedGun = null;
        trajectoryPoints.clear();
        trajectoryImpact = null;
        interpolatedInHandPoints.clear();
        interpolatedInHandImpact = null;
        lastInterpolationTime = 0L;
        lastTickPlayerPos = null;
        playerDeltaMotion = Vec3d.ZERO;
        flyingTrackers.clear();
        clearDebug();
    }

    private Vec3d getPlayerVelocity() {
        return playerDeltaMotion != null && playerDeltaMotion != Vec3d.ZERO
                ? playerDeltaMotion
                : mc.player.getVelocity();
    }

    public Vec3d getEffectivePlayerMotion(Vec3d playerVel, boolean onGround) {
        if (playerVel == null) return Vec3d.ZERO;
        double vy = (jumpthrowPreview.isValue() && onGround) || (!onGround && playerVel.y > -0.1)
                ? 0.433
                : (onGround ? 0.0 : playerVel.y * 1.25);
        return new Vec3d(playerVel.x * 1.30, vy, playerVel.z * 1.30);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        if (lastTickPlayerPos != null) {
            playerDeltaMotion = mc.player.getEntityPos().subtract(lastTickPlayerPos);
        }
        lastTickPlayerPos = mc.player.getEntityPos();

        if (flyingGrenades.isValue()) {
            updateFlyingGrenades();
        } else if (!flyingTrackers.isEmpty()) {
            flyingTrackers.clear();
        }

        tickCounter++;
        boolean debugActive = isDebugActive();

        if (debugActive) {
            boolean holding = isHoldingGrenade();
            GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
            GunType currentGun = detector != null ? detector.getCurrentGun() : null;

            if (holding) {
                ezdlc.util.ray.Angle activeAngle = ezdlc.util.ray.AngleConnection.INSTANCE.getCurrentAngle();
                float snapYaw = activeAngle != null ? activeAngle.getYaw() : mc.player.getYaw();
                float snapPitch = activeAngle != null ? activeAngle.getPitch() : mc.player.getPitch();
                lastValidSnapshot = new ThrowSnapshot(
                        mc.player.getEyePos(),
                        snapYaw,
                        snapPitch,
                        getPlayerVelocity(),
                        mc.player.isOnGround(),
                        mc.options.attackKey.isPressed(),
                        mc.options.useKey.isPressed(),
                        currentGun
                );
                SimulationResult sim = simulateTrajectory(
                        lastValidSnapshot.eyePos(),
                        lastValidSnapshot.yaw(),
                        lastValidSnapshot.pitch(),
                        lastValidSnapshot.playerVel(),
                        lastValidSnapshot.onGround(),
                        lastValidSnapshot.attack(),
                        lastValidSnapshot.use(),
                        lastValidSnapshot.gun()
                );
                lastValidPoints = new ArrayList<>(sim.points());
                lastValidImpact = sim.impact();
                wasHolding = true;
                lastHoldTick = tickCounter;
            } else if (wasHolding) {
                if (tickCounter - lastHoldTick <= 3 && lastValidSnapshot != null) {
                    throwDetectionWindow = 12;
                    pendingThrowSnapshot = lastValidSnapshot;
                    pendingPredictedPoints = lastValidPoints;
                    pendingPredictedImpact = lastValidImpact;
                }
                wasHolding = false;
            }
        }

        if (debugActive && throwDetectionWindow > 0 && pendingThrowSnapshot != null) {
            throwDetectionWindow--;
            DisplayEntity.ItemDisplayEntity newlySpawned = findNewlySpawnedGrenade(pendingThrowSnapshot.eyePos());
            if (newlySpawned != null) {
                trackedGrenade = newlySpawned;
                throwDetectionWindow = 0;
                realTrajectory.clear();
                realTicks = 0;
                realImpact = null;
                stillTicks = 0;
                lastEntityPos = null;

                bounceCount = 0;
                lastMeasuredBounce = -1.0;
                lastMeasuredFriction = -1.0;
                lastFloorElasticity = -1.0;
                lastFloorFriction = -1.0;
                lastWallElasticity = -1.0;
                lastWallFriction = -1.0;
                lastMeasuredMargin = -1.0;

                frozenSnapshot = pendingThrowSnapshot;
                frozenPredictedTrajectory.clear();
                frozenPredictedTrajectory.addAll(pendingPredictedPoints);
                frozenPredictedImpact = pendingPredictedImpact;

                Vec3d spawnPos = getEntityPosSafe(newlySpawned);
                realTrajectory.add(spawnPos);
                lastEntityPos = spawnPos;

                if (debugChat.isValue()) {
                    Vec3d eye = frozenSnapshot.eyePos();
                    double worldUp = spawnPos.y - eye.y;
                    double dist = spawnPos.distanceTo(eye);
                    Vec3d pVel = frozenSnapshot.playerVel();
                    double pHoriz = Math.hypot(pVel.x, pVel.z);
                    Vec3d added = getEffectivePlayerMotion(pVel, frozenSnapshot.onGround());
                    ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §fSpawn: §b(%.3f, %.3f, %.3f) §7[worldUp=%.3f, dist=%.3f]",
                            spawnPos.x, spawnPos.y, spawnPos.z, worldUp, dist));
                    ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §fPlayer Motion: §dHoriz=%.3f b/t §f| §dY=%.3f §7(onGround=%b)",
                            pHoriz, pVel.y, frozenSnapshot.onGround()));
                    ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §fAdded Motion: §d(%.3f, %.3f, %.3f)",
                            added.x, added.y, added.z));
                }
            }
        }

        if (isDebugActive() && trackedGrenade != null) {
            if (trackedGrenade.isRemoved()) {
                finishTracking();
            } else {
                if (realTicks >= 400 || (pendingThrowSnapshot != null && isMolotov(pendingThrowSnapshot.gun()) && realTicks >= 40)
                        || (pendingThrowSnapshot != null && (pendingThrowSnapshot.gun() == GunType.FLASHBANG || pendingThrowSnapshot.gun() == GunType.HE_GRENADE) && realTicks >= 30)) {
                    finishTracking();
                    return;
                }

                Vec3d cur = getEntityPosSafe(trackedGrenade);
                realTrajectory.add(cur);
                realTicks++;

                if (realTicks == 2 && frozenSnapshot != null) {
                    Vec3d v0 = cur.subtract(realTrajectory.get(0));
                    if (debugChat.isValue()) {
                        ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §fReal v0: §b%.3f b/t §7(dx=%.3f, dy=%.3f, dz=%.3f)", v0.length(), v0.x, v0.y, v0.z));

                        float effectivePitch = getEffectivePitch(frozenSnapshot.pitch());
                        Vec3d look = AngleConnection.getVectorFromRotation(frozenSnapshot.yaw(), effectivePitch).normalize();
                        float baseSpeed = getThrowSpeed(frozenSnapshot.attack(), frozenSnapshot.use());
                        double baseVy = look.y * baseSpeed;
                        double playerVy = frozenSnapshot.playerVel().y;
                        double clientVy = getEffectivePlayerMotion(frozenSnapshot.playerVel(), frozenSnapshot.onGround()).y;
                        double serverVy = v0.y - baseVy;
                        double ratio = Math.abs(playerVy) > 0.005 ? (serverVy / playerVy) : 0.0;

                        if (Math.abs(playerVy) > 0.005 || !frozenSnapshot.onGround()) {
                            ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §6[Y-MOTION] §fBaseVy=§b%.3f §f| PlayerVy=§d%.3f §7(onGround=%b) §f| ClientAdded=§c%.3f §f| ServerAdded=§a%.3f §f(Ratio=§e%.2f§f)",
                                    baseVy, playerVy, frozenSnapshot.onGround(), clientVy, serverVy, ratio));
                        }
                    }
                }

                int count = realTrajectory.size();
                if (count >= 3) {
                    Vec3d p0 = realTrajectory.get(count - 3);
                    Vec3d p1 = realTrajectory.get(count - 2);
                    Vec3d p2 = cur;
                    processBounceDebug(p0, p1, p2, realTicks);
                }

                if (lastEntityPos != null && cur.squaredDistanceTo(lastEntityPos) < 0.0001) {
                    stillTicks++;
                    if (stillTicks >= 6) {
                        finishTracking();
                    }
                } else {
                    stillTicks = 0;
                }
                lastEntityPos = cur;
            }
        }

        if (debugActive) {
            updateKnownEntities();
        }
    }

    private void processBounceDebug(Vec3d p0, Vec3d p1, Vec3d p2, int tick) {
        if (tick - lastBounceTick < 2) return;

        Vec3d v1 = p1.subtract(p0);
        Vec3d v2 = p2.subtract(p1);
        if (v1.lengthSquared() < 0.0025 || v2.lengthSquared() < 0.0016) return;

        Vec3d expectedV2 = new Vec3d(v1.x, v1.y - currentGravity, v1.z);
        Vec3d deltaV = v2.subtract(expectedV2);
        double impulse = deltaV.length();

        if (impulse < 0.08) return;

        Vec3d J = deltaV.normalize();
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                p0,
                p1.add(v1.normalize().multiply(0.4)),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        if (hit.getType() != HitResult.Type.BLOCK) {
            hit = mc.world.raycast(new RaycastContext(
                    p1,
                    p1.subtract(J.multiply(0.7)),
                    RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,
                    mc.player
            ));
        }

        if (hit.getType() != HitResult.Type.BLOCK || mc.world.getBlockState(hit.getBlockPos()).getBlock() == Blocks.BARRIER) {
            return;
        }

        Direction side = hit.getSide();
        BlockPos blockPos = hit.getBlockPos();
        String blockName = mc.world.getBlockState(blockPos).getBlock().getName().getString();
        Vec3d normal = DIRECTION_NORMALS[side.ordinal()];
        double margin = Math.abs(p1.subtract(hit.getPos()).dotProduct(normal));

        double v1n = v1.dotProduct(normal);
        double v2n = v2.dotProduct(normal);
        if (v1n >= -0.01 || v2n <= 0.005) return;

        Vec3d v1t = v1.subtract(normal.multiply(v1n));
        double v1tLen = v1t.length();

        Vec3d v2t = v2.subtract(normal.multiply(v2n));
        double v2tLen = v2t.length();

        double eNorm = v2n / -v1n;
        double fTang = v1tLen > 0.01 ? (v2tLen / v1tLen) : 1.0;

        if (eNorm > 1.05 || fTang > 1.25) return;

        boolean isFloor = side == Direction.UP;
        boolean isWall = side != Direction.UP && side != Direction.DOWN;

        bounceCount++;
        lastBounceTick = tick;
        lastMeasuredMargin = margin;

        if (isFloor) {
            lastFloorElasticity = eNorm;
            lastFloorFriction = fTang;
        } else if (isWall) {
            lastWallElasticity = eNorm;
            lastWallFriction = fTang;
        }

        debugBounces.add(new BounceRecord(p1, normal, side.name()));

        if (debugChat.isValue()) {
            String typeStr = isFloor ? "Floor" : (isWall ? "Wall" : "Ceiling");
            ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §a%s Bounce #%d! §7[%s] §fBlock: §b%s",
                    typeStr, bounceCount, side.name(), blockName));
            ChatMessage.brandmessage(String.format("  §fMargin: §d%.3fb §f| Steps: §7d01=§b%.3f§7, d12=§b%.3f",
                    margin, v1.length(), v2.length()));
            ChatMessage.brandmessage(String.format("  §fNorm: §c%.3f §7-> §a%.3f §f(e_n=§e%.3f§f) | Tang: §c%.3f §7-> §a%.3f §f(f_t=§e%.3f§f)",
                    v1n, v2n, eNorm, v1tLen, v2tLen, fTang));
        }
    }

    private void finishTracking() {
        if (!realTrajectory.isEmpty()) {
            realImpact = realTrajectory.getLast();
            if (debugChat.isValue()) {
                double error = frozenPredictedImpact != null ? realImpact.distanceTo(frozenPredictedImpact) : 0.0;
                ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §aGrenade landed! §fTicks: §e%d §f| Bounces: §e%d §f| Landing error: §c%.2f blocks", realTicks, bounceCount, error));
                if (lastMeasuredMargin >= 0.0) {
                    ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §6[PHYSICS] §fHitbox Margin: §b%.3fb §f| Floor: e=§b%.3f§f, f=§b%.3f §f| Wall: e=§b%.3f§f, f=§b%.3f",
                            lastMeasuredMargin, lastFloorElasticity, lastFloorFriction, lastWallElasticity, lastWallFriction));
                }
                ChatMessage.brandmessage(String.format("§e[GrenadeDebug] §6[COPY-PASTE] §fSpawnY=§b%.3f§f, v0=§b%.3f§f, Gravity=§b%.4f§f, Bounce=§b%.3f§f, Friction=§b%.3f§f, Ticks=§e%d",
                        currentSpawnY, currentThrowSpeed, currentGravity, currentElasticity, currentGroundFriction, realTicks));
            }
        }
        trackedGrenade = null;
        stillTicks = 0;
        lastEntityPos = null;
    }

    private DisplayEntity.ItemDisplayEntity findNewlySpawnedGrenade(Vec3d eyePos) {
        Box searchBox = new Box(
                eyePos.x - 4.5, eyePos.y - 4.5, eyePos.z - 4.5,
                eyePos.x + 4.5, eyePos.y + 4.5, eyePos.z + 4.5
        );
        List<DisplayEntity.ItemDisplayEntity> nearby = mc.world.getEntitiesByClass(
                DisplayEntity.ItemDisplayEntity.class,
                searchBox,
                e -> !mc.player.getPassengerList().contains(e)
        );

        ItemDetector itemDetector = Initialization.getInstance().getManager().getItemDetector();
        Map<DisplayEntity.ItemDisplayEntity, ItemType> detectedItems = itemDetector != null ? itemDetector.getDetectedItems() : Collections.emptyMap();

        DisplayEntity.ItemDisplayEntity best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (DisplayEntity.ItemDisplayEntity display : nearby) {
            if (!knownEntityIds.contains(display.getId())) {
                double distSq = display.squaredDistanceTo(eyePos);
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    best = display;
                }
            }
        }

        if (best != null) return best;

        for (Map.Entry<DisplayEntity.ItemDisplayEntity, ItemType> entry : detectedItems.entrySet()) {
            DisplayEntity.ItemDisplayEntity display = entry.getKey();
            if (display != null && !knownEntityIds.contains(display.getId()) && !mc.player.getPassengerList().contains(display)) {
                double distSq = display.squaredDistanceTo(eyePos);
                if (distSq <= 25.0 && distSq < bestDistSq) {
                    bestDistSq = distSq;
                    best = display;
                }
            }
        }

        return best;
    }

    private void updateKnownEntities() {
        if (mc.world == null || mc.player == null) return;
        Vec3d eye = mc.player.getEyePos();
        Box searchBox = new Box(
                eye.x - 20.0, eye.y - 20.0, eye.z - 20.0,
                eye.x + 20.0, eye.y + 20.0, eye.z + 20.0
        );
        List<DisplayEntity.ItemDisplayEntity> nearby = mc.world.getEntitiesByClass(
                DisplayEntity.ItemDisplayEntity.class,
                searchBox,
                e -> true
        );
        knownEntityIds.clear();
        for (DisplayEntity.ItemDisplayEntity e : nearby) {
            knownEntityIds.add(e.getId());
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null || mc.world == null) return;

        if (grenadeTimer.isValue()) {
            renderLandingTimers();
        }
    }

    private void renderLandingTimers() {
        for (FlyingGrenadeTracker tracker : flyingTrackers.values()) {
            if (tracker.stillTicks >= 10 || tracker.predictedImpact == null || tracker.type == ItemType.BOMB) continue;

            ItemType type = tracker.type;
            float seconds;
            float progress;

            if (type == ItemType.FLASHBANG || type == ItemType.HE_GRENADE) {
                int maxTicks = 30;
                int remaining = Math.max(0, maxTicks - tracker.ticksAlive);
                seconds = remaining / 20.0F;
                progress = (float) remaining / (float) maxTicks;
            } else if (type == ItemType.T_MOLOTOV || type == ItemType.CT_MOLOTOV) {
                int maxTicks = 40;
                int remaining = Math.max(0, maxTicks - tracker.ticksAlive);
                seconds = remaining / 20.0F;
                progress = (float) remaining / (float) maxTicks;
            } else {
                int totalFlight = Math.max(1, tracker.predictedPoints.size());
                int remaining = Math.max(0, totalFlight - tracker.ticksAlive);
                seconds = remaining / 20.0F;
                progress = (float) remaining / (float) totalFlight;
            }

            Vec3d impact = tracker.predictedImpact;
            Vector4d projected = Projection.getVector4D(impact.add(0.0, 0.35, 0.0), TAGS_BOX);
            if (projected == null || Projection.cantSee(projected)) continue;

            int color = getGrenadeColor(type);
            drawLandingTimerWidget((float) projected.x, (float) projected.y, seconds, progress, color);
        }

        if (inHand.isValue() && (alwaysShow.isValue() || isHoldingGrenade()) && interpolatedInHandImpact != null) {
            GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
            GunType currentGun = detector != null ? detector.getCurrentGun() : null;
            int flightTicks = trajectoryPoints.size();
            float seconds;
            float progress;

            if (currentGun == GunType.FLASHBANG || currentGun == GunType.HE_GRENADE) {
                seconds = Math.min(1.5F, flightTicks / 20.0F);
                progress = seconds / 1.5F;
            } else if (isMolotov(currentGun)) {
                seconds = Math.min(2.0F, flightTicks / 20.0F);
                progress = seconds / 2.0F;
            } else {
                seconds = flightTicks / 20.0F;
                progress = 1.0F;
            }

            int color = lineColor.getColor();
            Vector4d projected = Projection.getVector4D(interpolatedInHandImpact.add(0.0, 0.35, 0.0), TAGS_BOX);
            if (projected != null && !Projection.cantSee(projected)) {
                drawLandingTimerWidget((float) projected.x, (float) projected.y, seconds, progress, color);
            }
        }
    }

    private void drawLandingTimerWidget(float screenX, float screenY, float seconds, float progress, int color) {
        float r = 7.0F;
        float thickness = 1.6F;
        int trackColor = 0x33000000;
        int activeColor = ColorUtil.multAlpha(color, 0.90F);

        Render2D.drawCircleFilled(screenX, screenY, r + 2.0F, 0x4D000000);
        Render2D.drawProgressCircle(screenX, screenY, r, thickness, progress, trackColor, activeColor);

        String timeStr = String.format(Locale.US, "%.1fs", seconds);
        float textY = screenY - r - 7.5F;
        int timerColor = seconds > 1.0F ? 0xFFF0F0F0 : (seconds > 0.5F ? 0xFFFFD54F : 0xFFFF5252);

        Fonts.INTER_SEMIBOLD.drawCentered(timeStr, screenX - 0.5F, textY, 4.5F, 0xAA000000);
        Fonts.INTER_SEMIBOLD.drawCentered(timeStr, screenX + 0.5F, textY, 4.5F, 0xAA000000);
        Fonts.INTER_SEMIBOLD.drawCentered(timeStr, screenX, textY - 0.5F, 4.5F, 0xAA000000);
        Fonts.INTER_SEMIBOLD.drawCentered(timeStr, screenX, textY + 0.5F, 4.5F, 0xAA000000);
        Fonts.INTER_SEMIBOLD.drawCentered(timeStr, screenX, textY, 4.5F, timerColor);
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || mc.player.getGameMode() == GameMode.SPECTATOR) return;

        GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = detector != null ? detector.getCurrentGun() : null;

        if (inHand.isValue() && (alwaysShow.isValue() || isHoldingGrenade())) {
            predictTrajectory(e.getPartialTicks());
            updateInHandInterpolation();
            if (interpolatedInHandPoints.size() >= 2) {
                renderTrajectoryPath(interpolatedInHandPoints, interpolatedInHandImpact, lineColor.getColor(), lineWidth.getValue(), null);
            }

            if (heRadius.isValue() && currentGun == GunType.HE_GRENADE && interpolatedInHandImpact != null) {
                renderBlastRadiusCircle(interpolatedInHandImpact, 3.0F, 0xFFFF3333, lineWidth.getValue());
            }

            if (grenadeTimer.isValue() && interpolatedInHandImpact != null && currentGun != GunType.HE_GRENADE) {
                renderTimerGroundCircle(interpolatedInHandImpact, 0.28F, lineColor.getColor(), 1.0F, lineWidth.getValue());
            }
        } else if (!trajectoryPoints.isEmpty() || !interpolatedInHandPoints.isEmpty()) {
            trajectoryPoints.clear();
            interpolatedInHandPoints.clear();
            interpolatedInHandImpact = null;
            lastInterpolationTime = 0L;
            cachedEyePos = null;
        }

        if (flyingGrenades.isValue()) {
            renderFlyingGrenades(e.getPartialTicks());
        }

        if (isDebugActive()) {
            renderDebug();
        }
    }

    private void updateInHandInterpolation() {
        if (trajectoryPoints.isEmpty()) {
            interpolatedInHandPoints.clear();
            interpolatedInHandImpact = null;
            lastInterpolationTime = 0L;
            return;
        }

        long now = System.currentTimeMillis();
        if (lastInterpolationTime == 0L || interpolatedInHandPoints.isEmpty()) {
            interpolatedInHandPoints.clear();
            interpolatedInHandPoints.addAll(trajectoryPoints);
            interpolatedInHandImpact = trajectoryImpact;
            lastInterpolationTime = now;
            return;
        }

        if (interpolatedInHandPoints.get(0).squaredDistanceTo(trajectoryPoints.get(0)) > 25.0) {
            interpolatedInHandPoints.clear();
            interpolatedInHandPoints.addAll(trajectoryPoints);
            interpolatedInHandImpact = trajectoryImpact;
            lastInterpolationTime = now;
            return;
        }

        double dt = (now - lastInterpolationTime) / 1000.0;
        lastInterpolationTime = now;
        if (dt < 0.0001) return;
        if (dt > 0.1) dt = 0.1;

        double factor = 1.0 - Math.exp(-22.0 * dt);

        int targetSize = trajectoryPoints.size();
        while (interpolatedInHandPoints.size() < targetSize) {
            interpolatedInHandPoints.add(interpolatedInHandPoints.getLast());
        }
        while (interpolatedInHandPoints.size() > targetSize) {
            interpolatedInHandPoints.removeLast();
        }

        for (int i = 0; i < targetSize; i++) {
            Vec3d cur = interpolatedInHandPoints.get(i);
            Vec3d target = trajectoryPoints.get(i);
            interpolatedInHandPoints.set(i, cur.lerp(target, factor));
        }

        if (trajectoryImpact != null) {
            if (interpolatedInHandImpact == null) {
                interpolatedInHandImpact = trajectoryImpact;
            } else {
                interpolatedInHandImpact = interpolatedInHandImpact.lerp(trajectoryImpact, factor);
            }
        } else {
            interpolatedInHandImpact = null;
        }
    }

    private boolean isHoldingGrenade() {
        GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = detector != null ? detector.getCurrentGun() : null;
        return currentGun != null && currentGun.isGrenade();
    }

    public int getSimulationTicks(GunType currentGun) {
        if (currentGun == null) return 400;
        return switch (currentGun) {
            case FLASHBANG, HE_GRENADE -> 30;
            case T_MOLOTOV, CT_MOLOTOV -> 40;
            case SMOKE, DECOY -> 400;
            default -> 400;
        };
    }

    private void predictTrajectory(float partialTicks) {
        GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = detector != null ? detector.getCurrentGun() : null;
        Vec3d eyePos = mc.player.getCameraPosVec(partialTicks);
        ezdlc.util.ray.Angle activeAngle = ezdlc.util.ray.AngleConnection.INSTANCE.getCurrentAngle();
        float yaw = activeAngle != null ? activeAngle.getYaw() : mc.player.getYaw();
        float pitch = activeAngle != null ? activeAngle.getPitch() : mc.player.getPitch();
        Vec3d vel = getPlayerVelocity();
        boolean onGround = mc.player.isOnGround();
        boolean attack = mc.options.attackKey.isPressed();
        boolean use = mc.options.useKey.isPressed();

        if (cachedEyePos != null
                && cachedVel != null
                && Math.abs(cachedEyePos.x - eyePos.x) < 0.0005
                && Math.abs(cachedEyePos.y - eyePos.y) < 0.0005
                && Math.abs(cachedEyePos.z - eyePos.z) < 0.0005
                && Math.abs(cachedYaw - yaw) < 0.01f
                && Math.abs(cachedPitch - pitch) < 0.01f
                && Math.abs(cachedVel.x - vel.x) < 0.0005
                && Math.abs(cachedVel.y - vel.y) < 0.0005
                && Math.abs(cachedVel.z - vel.z) < 0.0005
                && cachedAttack == attack
                && cachedUse == use
                && cachedGun == currentGun) {
            return;
        }

        cachedEyePos = eyePos;
        cachedYaw = yaw;
        cachedPitch = pitch;
        cachedVel = vel;
        cachedAttack = attack;
        cachedUse = use;
        cachedGun = currentGun;

        SimulationResult result = simulateTrajectory(eyePos, yaw, pitch, vel, onGround, attack, use, currentGun);
        trajectoryPoints.clear();
        trajectoryPoints.addAll(result.points());
        trajectoryImpact = result.impact();
    }

    public SimulationResult simulateTrajectory(
            Vec3d eyePos,
            float yaw,
            float pitch,
            Vec3d playerVel,
            boolean onGround,
            boolean attack,
            boolean use,
            GunType gun
    ) {
        float effectivePitch = getEffectivePitch(pitch);
        Vec3d look = AngleConnection.getVectorFromRotation(yaw, effectivePitch).normalize();
        Vec3d position = getThrowStart(eyePos, attack, use);
        Vec3d effectiveMotion = getEffectivePlayerMotion(playerVel, onGround);
        if (jumpthrowPreview.isValue() && onGround) {
            position = position.add(0.0, 0.45, 0.0).add(effectiveMotion.multiply(0.4));
        } else if (!onGround) {
            position = position.add(effectiveMotion.multiply(0.2));
        }
        float speed = getThrowSpeed(attack, use);
        Vec3d velocity = look.multiply(speed).add(effectiveMotion);

        int maxTicks = getSimulationTicks(gun);
        boolean molotov = isMolotov(gun);
        boolean timer = (gun == GunType.FLASHBANG || gun == GunType.HE_GRENADE);

        return simulateFromState(position, velocity, maxTicks, molotov, timer);
    }

    public SimulationResult simulateFromState(
            Vec3d startPos,
            Vec3d startVel,
            int maxTicks,
            boolean molotov,
            boolean timer
    ) {
        DetailedSimulationResult detailed = simulateDetailed(startPos, startVel, maxTicks, molotov, timer);
        return new SimulationResult(detailed.points(), detailed.impact());
    }

    public DetailedSimulationResult simulateDetailed(
            Vec3d startPos,
            Vec3d startVel,
            int maxTicks,
            boolean molotov,
            boolean timer
    ) {
        List<Vec3d> points = new ArrayList<>(Math.min(maxTicks + 8, 128));
        Vec3d impact = null;
        Vec3d position = startPos;
        Vec3d velocity = startVel;

        points.add(position);

        int bounces = 0;
        int flightTicks = maxTicks;
        boolean stoppedEarly = false;

        for (int i = 0; i < maxTicks; i++) {
            velocity = applyPhysicsStep(velocity);

            Vec3d stepVel = velocity;
            double remainingFraction = 1.0;
            int stepBounces = 0;

            while (remainingFraction > 0.001 && stepBounces < 3) {
                Vec3d currentStep = stepVel.multiply(remainingFraction);
                Vec3d nextPosition = position.add(currentStep);

                BlockHitResult hit = mc.world.raycast(new RaycastContext(
                        position,
                        nextPosition,
                        RaycastContext.ShapeType.COLLIDER,
                        RaycastContext.FluidHandling.NONE,
                        mc.player
                ));

                if (hit.getType() == HitResult.Type.BLOCK && mc.world.getBlockState(hit.getBlockPos()).getBlock() != Blocks.BARRIER) {
                    Vec3d hitPos = hit.getPos();
                    points.add(hitPos);

                    Vec3d normal = getNormal(hit);
                    boolean isFloor = hit.getSide() == Direction.UP || normal.y > 0.5;

                    if (molotov && isFloor) {
                        impact = hitPos;
                        return new DetailedSimulationResult(points, impact, i + 1, bounces, true);
                    }

                    impact = hitPos;

                    double travelDist = position.distanceTo(hitPos);
                    double stepDist = currentStep.length();
                    double fractionUsed = stepDist > 0.0001 ? Math.min(1.0, travelDist / stepDist) : 1.0;
                    remainingFraction *= (1.0 - fractionUsed);

                    stepVel = bounce(stepVel, hit);
                    velocity = stepVel;
                    position = hitPos.add(normal.multiply(0.003));
                    bounces++;
                    stepBounces++;

                    if (bounces >= 30 || velocity.lengthSquared() < MIN_VELOCITY_SQUARED) {
                        return new DetailedSimulationResult(points, impact, i + 1, bounces, true);
                    }
                } else {
                    position = nextPosition;
                    points.add(position);
                    break;
                }
            }

            if (velocity.lengthSquared() < MIN_VELOCITY_SQUARED && bounces > 0) {
                impact = position;
                flightTicks = i + 1;
                stoppedEarly = true;
                break;
            }
        }

        if (timer && !points.isEmpty()) {
            impact = points.getLast();
        } else if (impact == null && !points.isEmpty()) {
            impact = points.getLast();
        }

        return new DetailedSimulationResult(points, impact, flightTicks, bounces, stoppedEarly);
    }

    private void updateFlyingGrenades() {
        if (mc.world == null || mc.player == null) return;

        ItemDetector itemDetector = Initialization.getInstance().getManager().getItemDetector();
        Map<DisplayEntity.ItemDisplayEntity, ItemType> detectedItems = itemDetector != null
                ? itemDetector.getDetectedItems()
                : Collections.emptyMap();

        Box searchBox = mc.player.getBoundingBox().expand(128.0);
        List<DisplayEntity.ItemDisplayEntity> entities = mc.world.getEntitiesByClass(
                DisplayEntity.ItemDisplayEntity.class,
                searchBox,
                e -> !e.isRemoved() && e.getVehicle() == null && !mc.player.getPassengerList().contains(e)
        );

        activeFlyingIds.clear();

        for (DisplayEntity.ItemDisplayEntity display : entities) {
            ItemType type = detectedItems.get(display);
            if (type == ItemType.BOMB) continue;

            int id = display.getId();
            activeFlyingIds.add(id);
            Vec3d pos = getEntityPosSafe(display);

            FlyingGrenadeTracker tracker = flyingTrackers.get(id);
            if (tracker == null) {
                if (type != null) {
                    tracker = new FlyingGrenadeTracker(id, type, pos);
                    flyingTrackers.put(id, tracker);
                }
            } else {
                if (tracker.type == null && type != null) {
                    tracker.type = type;
                }

                tracker.ticksAlive++;
                Vec3d delta = pos.subtract(tracker.currentPos);
                tracker.currentPos = pos;

                if (delta.lengthSquared() < 0.0001) {
                    tracker.stillTicks++;
                } else {
                    if (tracker.stillTicks >= 10) {
                        tracker.hasPredicted = false;
                    }
                    tracker.stillTicks = 0;
                }

                if (!tracker.hasPredicted) {
                    if (tracker.type == null) {
                        tracker.type = ItemDetector.detect(display);
                    }
                    if (tracker.type != null && delta.lengthSquared() >= 0.04) {
                        updateFlyingTrackerPrediction(tracker, delta, -1);
                    }
                } else if (tracker.stillTicks < 5 && delta.lengthSquared() >= 0.04) {
                    DivergenceCheck check = checkTrajectoryDivergence(tracker.currentPos, delta, tracker.predictedPoints);
                    if (check.diverged()) {
                        updateFlyingTrackerPrediction(tracker, delta, check.segmentIndex());
                    }
                }
            }
        }

        if (!flyingTrackers.isEmpty()) {
            flyingTrackers.keySet().removeIf(id -> !activeFlyingIds.contains(id));
        }
    }

    private DivergenceCheck checkTrajectoryDivergence(Vec3d currentPos, Vec3d delta, List<Vec3d> predictedPoints) {
        if (predictedPoints == null || predictedPoints.size() < 2) {
            return new DivergenceCheck(false, -1);
        }

        double minDistSq = Double.MAX_VALUE;
        int closestIdx = -1;
        int size = predictedPoints.size();

        for (int i = 0; i < size - 1; i++) {
            Vec3d a = predictedPoints.get(i);
            Vec3d b = predictedPoints.get(i + 1);
            double dSq = distSqToSegment(currentPos, a, b);
            if (dSq < minDistSq) {
                minDistSq = dSq;
                closestIdx = i;
            }
        }

        if (minDistSq > 9) {
            return new DivergenceCheck(true, closestIdx);
        }

        if (closestIdx >= 0 && delta.lengthSquared() >= 0.04) {
            Vec3d a = predictedPoints.get(closestIdx);
            Vec3d b = predictedPoints.get(closestIdx + 1);
            Vec3d segDir = b.subtract(a);
            if (segDir.lengthSquared() >= 0.0001) {
                double dot = delta.normalize().dotProduct(segDir.normalize());
                if (dot < -0.25) {
                    return new DivergenceCheck(true, closestIdx);
                }
            }
        }

        return new DivergenceCheck(false, closestIdx);
    }

    private double distSqToSegment(Vec3d p, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double lenSq = ab.lengthSquared();
        if (lenSq < 1e-6) {
            return p.squaredDistanceTo(a);
        }
        double t = ((p.x - a.x) * ab.x + (p.y - a.y) * ab.y + (p.z - a.z) * ab.z) / lenSq;
        t = MathHelper.clamp(t, 0.0, 1.0);
        Vec3d proj = a.add(ab.multiply(t));
        return p.squaredDistanceTo(proj);
    }

    private void updateFlyingTrackerPrediction(FlyingGrenadeTracker tracker, Vec3d delta, int cutIndex) {
        ItemType t = tracker.type;
        if (t == null) return;
        int maxTotalTicks = switch (t) {
            case FLASHBANG, HE_GRENADE -> 30;
            case T_MOLOTOV, CT_MOLOTOV -> 40;
            case SMOKE, DECOY -> 400;
            default -> 400;
        };
        int remainingTicks = Math.max(1, maxTotalTicks - tracker.ticksAlive);
        boolean molotov = t == ItemType.T_MOLOTOV || t == ItemType.CT_MOLOTOV;
        boolean timer = t == ItemType.FLASHBANG || t == ItemType.HE_GRENADE;

        SimulationResult res = simulateFromState(tracker.currentPos, delta, remainingTicks, molotov, timer);
        if (cutIndex > 0 && cutIndex < tracker.predictedPoints.size()) {
            List<Vec3d> combined = new ArrayList<>(cutIndex + 1 + res.points().size());
            combined.addAll(tracker.predictedPoints.subList(0, cutIndex + 1));
            combined.addAll(res.points());
            tracker.predictedPoints = combined;
        } else {
            tracker.predictedPoints = new ArrayList<>(res.points());
        }
        tracker.predictedImpact = res.impact();
        tracker.hasPredicted = true;
    }

    private void renderFlyingGrenades(float partialTicks) {
        for (FlyingGrenadeTracker tracker : flyingTrackers.values()) {
            if (tracker.stillTicks >= 10) continue;

            int color = getGrenadeColor(tracker.type);
            List<Vec3d> points = tracker.predictedPoints;
            if (points.size() >= 2) {
                Vec3d curPos = tracker.currentPos;
                Entity entity = mc.world.getEntityById(tracker.entityId);
                if (entity instanceof DisplayEntity.ItemDisplayEntity display) {
                    Vec3d lerped = CMPlayer.getLerpedPos(display, partialTicks);
                    if (lerped != null) {
                        curPos = lerped;
                    }
                }
                renderTrajectoryPath(points, tracker.predictedImpact, color, lineWidth.getValue(), curPos);
            }

            if (heRadius.isValue() && tracker.type == ItemType.HE_GRENADE && tracker.predictedImpact != null) {
                renderBlastRadiusCircle(tracker.predictedImpact, 3.0F, 0xFFFF3333, lineWidth.getValue());
            }

            if (grenadeTimer.isValue() && tracker.predictedImpact != null && tracker.type != ItemType.BOMB) {
                float progress;
                if (tracker.type == ItemType.FLASHBANG || tracker.type == ItemType.HE_GRENADE) {
                    progress = Math.max(0.0F, 1.0F - (float) tracker.ticksAlive / 30.0F);
                } else if (tracker.type == ItemType.T_MOLOTOV || tracker.type == ItemType.CT_MOLOTOV) {
                    progress = Math.max(0.0F, 1.0F - (float) tracker.ticksAlive / 40.0F);
                } else {
                    int total = Math.max(1, tracker.predictedPoints.size());
                    progress = Math.max(0.0F, 1.0F - (float) tracker.ticksAlive / (float) total);
                }
                renderTimerGroundCircle(tracker.predictedImpact, 0.28F, color, progress, lineWidth.getValue());
            }
        }
    }

    private void renderTimerGroundCircle(Vec3d center, float radius, int color, float progress, float width) {
        int segments = 64;
        double baseY = center.y + 0.02;
        int activeSegments = Math.max(0, Math.min(segments, Math.round(segments * progress)));

        int trackColor = ColorUtil.multAlpha(color, 0.15F);
        int ringColor = ColorUtil.multAlpha(color, 0.70F);
        float ringWidth = Math.max(1.0F, width * 0.85F);

        Vec3d prev = new Vec3d(center.x + CIRCLE_64_COS[0] * radius, baseY, center.z + CIRCLE_64_SIN[0] * radius);
        for (int i = 0; i < segments; i++) {
            Vec3d next = new Vec3d(center.x + CIRCLE_64_COS[i + 1] * radius, baseY, center.z + CIRCLE_64_SIN[i + 1] * radius);
            Render3D.drawLine(prev, next, trackColor, ringWidth, false);
            if (i < activeSegments) {
                Render3D.drawLine(prev, next, ringColor, ringWidth, false);
            }
            prev = next;
        }
    }

    private int getGrenadeColor(ItemType type) {
        if (type == null) return lineColor.getColor();
        return switch (type) {
            case HE_GRENADE -> 0xFFFF3333;
            case T_MOLOTOV, CT_MOLOTOV -> 0xFFFF7700;
            case FLASHBANG -> 0xFFFFFF55;
            case SMOKE -> 0xFF00EEFF;
            case DECOY -> 0xFFFF44FF;
            default -> lineColor.getColor();
        };
    }

    public boolean isMolotov(GunType gun) {
        return gun == GunType.T_MOLOTOV || gun == GunType.CT_MOLOTOV;
    }

    public float getThrowSpeed(boolean attack, boolean use) {
        if (attack && use) {
            return DEFAULT_MEDIUM_SPEED;
        }
        if (use && !attack) {
            return DEFAULT_WEAK_SPEED;
        }
        return (float) currentThrowSpeed;
    }

    public static float toEffectivePitch(float pitch) {
        return pitch < 0.0F
                ? -10.0F + pitch * (80.0F / 90.0F)
                : -10.0F + pitch * (100.0F / 90.0F);
    }

    public static float toRawPitch(float effectivePitch) {
        float raw = effectivePitch < -10.0F
                ? (effectivePitch + 10.0F) * (90.0F / 80.0F)
                : (effectivePitch + 10.0F) * (90.0F / 100.0F);
        return MathHelper.clamp(raw, -89.0F, 89.0F);
    }

    public float getEffectivePitch(float pitch) {
        return toEffectivePitch(pitch);
    }

    public Vec3d getThrowStart(Vec3d eyePos, boolean attack, boolean use) {
        double spawnY = (use && !attack) ? -0.280 : ((attack && use) ? -0.108 : currentSpawnY);
        return eyePos.add(0.0, spawnY, 0.0);
    }

    private Vec3d applyPhysicsStep(Vec3d velocity) {
        return new Vec3d(velocity.x, velocity.y - currentGravity, velocity.z);
    }

    private Vec3d bounce(Vec3d velocity, BlockHitResult hit) {
        Vec3d normal = getNormal(hit);
        double dot = velocity.dotProduct(normal);

        if (dot >= 0.0) return velocity;

        Vec3d vNorm = normal.multiply(dot);
        Vec3d vTang = velocity.subtract(vNorm);

        boolean isFloor = hit.getSide() == Direction.UP || normal.y > 0.5;
        if (isFloor) {
            double normalSpeed = Math.abs(dot);
            Vec3d bounceNorm;
            if (normalSpeed < 0.12) {
                bounceNorm = Vec3d.ZERO;
            } else {
                bounceNorm = vNorm.multiply(-currentElasticity);
            }
            return vTang.multiply(currentGroundFriction).add(bounceNorm);
        } else {
            Vec3d bounceNorm = vNorm.multiply(-DEFAULT_WALL_ELASTICITY);
            return vTang.multiply(DEFAULT_WALL_FRICTION).add(bounceNorm);
        }
    }

    private Vec3d getNormal(BlockHitResult hit) {
        return DIRECTION_NORMALS[hit.getSide().ordinal()];
    }

    public static Vec3d getEntityPosSafe(DisplayEntity.ItemDisplayEntity entity) {
        if (entity == null) return Vec3d.ZERO;
        try {
            AffineTransformation transformation = ((DisplayEntityAccessor) entity).invokeGetTransformation(entity.getDataTracker());
            if (transformation != null) {
                Vector3fc translation = transformation.getTranslation();
                if (translation != null) {
                    return entity.getEntityPos().add(translation.x(), translation.y(), translation.z());
                }
            }
        } catch (Exception ignored) {}
        return entity.getEntityPos();
    }

    private void renderBlastRadiusCircle(Vec3d center, float radius, int color, float width) {
        int segments = 48;
        double baseY = center.y + 0.02;
        float animProgress = (float) ((System.currentTimeMillis() % 2000L) / 2000.0 * Math.PI * 2);
        float pulse = MathHelper.sin(animProgress) * 0.05F;
        float r = radius + pulse;

        int ringColor = color;
        int fillColor = ColorUtil.multAlpha(color, 0.12F);

        Vec3d centerVec = new Vec3d(center.x, baseY, center.z);
        Vec3d prev = new Vec3d(center.x + CIRCLE_48_COS[0] * r, baseY, center.z + CIRCLE_48_SIN[0] * r);

        for (int i = 0; i < segments; i++) {
            Vec3d next = new Vec3d(center.x + CIRCLE_48_COS[i + 1] * r, baseY, center.z + CIRCLE_48_SIN[i + 1] * r);

            Render3D.drawLine(prev, next, ringColor, width * 1.2F, false);
            Render3D.drawQuad(centerVec, prev, next, prev, fillColor, false);
            prev = next;
        }
    }

    public void renderTrajectoryPath(List<Vec3d> points, Vec3d impact, int baseColor, float width) {
        renderTrajectoryPath(points, impact, baseColor, width, null);
    }

    public void renderTrajectoryPath(List<Vec3d> points, Vec3d impact, int baseColor, float width, Vec3d currentPos) {
        int size = points.size();
        if (size < 2) return;

        float flowTime = (float) ((System.currentTimeMillis() % 1400L) / 1400.0);

        List<Vec3d> smoothedPoints = buildSmoothPath(points);
        int smoothSize = smoothedPoints.size();

        int closestIndex = -1;
        if (currentPos != null) {
            double minDistSq = Double.MAX_VALUE;
            for (int i = 0; i < smoothSize; i++) {
                double dSq = smoothedPoints.get(i).squaredDistanceTo(currentPos);
                if (dSq < minDistSq) {
                    minDistSq = dSq;
                    closestIndex = i;
                }
            }
        }

        for (int i = 0; i < smoothSize - 1; i++) {
            float fadeStart = 1.0F;
            float fadeEnd = 1.0F;

            if (currentPos != null && closestIndex >= 0) {
                if (i < closestIndex) {
                    float f1 = Math.max(0.0F, 1.0F - (float) (closestIndex - i) / 16.0F);
                    fadeStart = f1 * f1 * (3.0F - 2.0F * f1);
                }
                if (i + 1 < closestIndex) {
                    float f2 = Math.max(0.0F, 1.0F - (float) (closestIndex - (i + 1)) / 16.0F);
                    fadeEnd = f2 * f2 * (3.0F - 2.0F * f2);
                }
            }

            if (fadeStart <= 0.005F && fadeEnd <= 0.005F) continue;

            Vec3d start = smoothedPoints.get(i);
            Vec3d end = smoothedPoints.get(i + 1);

            float progress = (float) i / Math.max(1, smoothSize - 2);

            float flowPhase = (progress - flowTime);
            flowPhase = flowPhase - (float) Math.floor(flowPhase);
            float pulseWave = Math.max(0.0F, MathHelper.sin(flowPhase * MathHelper.TAU));

            int startColor = ColorUtil.multAlpha(baseColor, (1.0F - progress * 0.35F) * fadeStart);
            int endColor = ColorUtil.multAlpha(baseColor, (1.0F - Math.min(1.0F, progress + 0.05F) * 0.35F) * fadeEnd);

            if (pulseWave > 0.3F) {
                float boost = (pulseWave - 0.3F) / 0.7F;
                startColor = ColorUtil.interpolateColor(startColor, 0xFFFFFFFF, boost * 0.45F);
                endColor = ColorUtil.interpolateColor(endColor, 0xFFFFFFFF, boost * 0.45F);
                startColor = ColorUtil.multAlpha(startColor, fadeStart);
                endColor = ColorUtil.multAlpha(endColor, fadeEnd);
            }

            Render3D.drawLineGradient(start, end, startColor, endColor, width, false);
        }

        if (impact != null) {
            renderImpactMarker(impact, baseColor, width);
        }
    }

    private List<Vec3d> buildSmoothPath(List<Vec3d> raw) {
        int count = raw.size();
        if (count <= 2) return raw;

        smoothPathBuffer.clear();
        smoothPathBuffer.add(raw.get(0));

        double halfGravity = currentGravity * 0.125;

        for (int i = 0; i < count - 1; i++) {
            Vec3d p1 = raw.get(i);
            Vec3d p2 = raw.get(i + 1);

            double distSq = p1.squaredDistanceTo(p2);
            if (distSq > 0.04) {
                Vec3d mid = new Vec3d(
                        (p1.x + p2.x) * 0.5,
                        (p1.y + p2.y) * 0.5 + halfGravity,
                        (p1.z + p2.z) * 0.5
                );
                smoothPathBuffer.add(mid);
            }
            smoothPathBuffer.add(p2);
        }
        return smoothPathBuffer;
    }

    private void renderDebug() {
        if (frozenPredictedTrajectory.size() >= 2) {
            renderTrajectoryPath(frozenPredictedTrajectory, frozenPredictedImpact, debugPredColor.getColor(), lineWidth.getValue());
        }

        if (realTrajectory.size() >= 2) {
            int realCol = debugRealColor.getColor();
            float width = lineWidth.getValue() * 1.2F;
            int size = realTrajectory.size();

            for (int i = 0; i < size - 1; i++) {
                Vec3d start = realTrajectory.get(i);
                Vec3d end = realTrajectory.get(i + 1);
                Render3D.drawLine(start, end, realCol, width, false);

                double pointSize = 0.035;
                Box pointBox = new Box(
                        start.x - pointSize, start.y - pointSize, start.z - pointSize,
                        start.x + pointSize, start.y + pointSize, start.z + pointSize
                );
                Render3D.drawBox(pointBox, realCol, realCol, 1.0F, false);
            }

            for (BounceRecord br : debugBounces) {
                Vec3d bPos = br.pos();
                double bSize = 0.06;
                Box bBox = new Box(
                        bPos.x - bSize, bPos.y - bSize, bPos.z - bSize,
                        bPos.x + bSize, bPos.y + bSize, bPos.z + bSize
                );
                Render3D.drawBox(bBox, 0xFFFFDD00, 0xFFFFDD00, 1.5F, false);
                Render3D.drawLine(bPos, bPos.add(br.normal().multiply(0.4)), 0xFFFFDD00, width * 1.5F, false);
            }

            if (realImpact != null) {
                renderImpactMarker(realImpact, realCol, width);
            } else if (!realTrajectory.isEmpty()) {
                renderImpactMarker(realTrajectory.getLast(), realCol, width);
            }
        }
    }

    private void renderImpactMarker(Vec3d impact, int color, float width) {
        float animProgress = (float) ((System.currentTimeMillis() % 1600L) / 1600.0 * Math.PI * 2);
        float pulse = (float) Math.sin(animProgress) * 0.02F;
        double radius = 0.12 + pulse;
        double yOffset = Math.sin(animProgress * 0.5) * 0.015;

        Box marker = new Box(
                impact.x - radius, impact.y - radius + yOffset, impact.z - radius,
                impact.x + radius, impact.y + radius + yOffset, impact.z + radius
        );

        int alphaColor = ColorUtil.multAlpha(color, 0.75F);
        Render3D.drawBox(marker, alphaColor, alphaColor, width, false);
    }
}
