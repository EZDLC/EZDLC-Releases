package ezdlc.modules.impl.rage;

import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import net.minecraft.util.math.Box;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.trackers.item.ItemType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.*;
import ezdlc.mixin.MinecraftClientAccessor;
import ezdlc.modules.impl.legit.TriggerBot;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.Instance;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.MathAngle;
import lombok.Getter;
import net.minecraft.block.BlockState;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

@Getter
public final class AntiAim extends ModuleStructure {
    public static AntiAim getInstance() {
        return Instance.get(AntiAim.class);
    }

    private static final Identifier ARROW_TEXTURE = Identifier.of("ezdlc", "textures/world/arrow.png");

    private final CMData cmData;

    private boolean spin = true;
    private boolean stoppedDueClick = false;
    private int stopTicks = 0;
    private final Random random = ThreadLocalRandom.current();
    private int tickCounter = 0;
    private ManualMode manual = ManualMode.NONE;
    private float spinAngle = 0f;
    private float lastJitterDelta = 0f;

    private float fovCircleAngle = 0f;
    private float fovLastDeltaYaw = 0f;
    private float fovLastDeltaPitch = 0f;
    private int fovRandomTicks = 0;
    private float fovSpinAngle = 0f;
    private float fovCurrentSpeed = 20f;
    private float fovTargetSpeed = 20f;
    private float fovCurrentRadiusRatio = 1f;
    private float fovTargetRadiusRatio = 1f;
    private int fovSmoothSpinChangeTicks = 0;

    private int ticksToAttack = 0;
    private int ticksToUse = 0;
    private boolean allowNextUse = false;
    private boolean holdingAttackAction = false;
    private BlockPos holdingDestroyPos = null;

    private enum ManualMode {
        RIGHT,
        LEFT,
        NONE,
    }

    SelectSetting mode = new SelectSetting("Mode", "Anti-aim mode")
            .value("Lazy", "Spin", "Jitter", "Static", "WallHug", "UpDown", "FOV")
            .selected("Lazy");

    private String lastMode = "Lazy";

    BooleanSetting antiKnife = new BooleanSetting("Anti-Knife", "Prevent being knifed from behind")
            .setValue(true);

    SliderSettings lazyValue = new SliderSettings("Yaw Value", "Vertical rotation value")
            .setValue(180.0F).range(0, 360.0F)
            .visible(() -> mode.isSelected("Lazy"));

    SliderSettings spinSpeed = new SliderSettings("Spin Speed", "Degrees per tick (positive = right, negative = left)")
            .setValue(20.0F).range(-180.0F, 180.0F)
            .visible(() -> mode.isSelected("Spin"));

    SliderSettings fovRadius = new SliderSettings("FOV Radius", "Radius of anti-aim effect around look center")
            .setValue(25.0F).range(1.0F, 90.0F)
            .visible(() -> mode.isSelected("FOV"));

    SelectSetting fovType = new SelectSetting("FOV Type", "FOV anti-aim behavior type")
            .value("Circle", "Random", "Smooth Spin")
            .selected("Circle")
            .visible(() -> mode.isSelected("FOV"));

    SliderSettings fovSpeed = new SliderSettings("FOV Speed", "Rotation speed for Circle/Smooth Spin")
            .setValue(20.0F).range(1.0F, 90.0F)
            .visible(() -> mode.isSelected("FOV") && !fovType.isSelected("Random"));

    SliderSettings fovRandomDelay = new SliderSettings("Random Delay", "Ticks between random shifts")
            .setValue(1.0F).range(1, 20)
            .visible(() -> mode.isSelected("FOV") && fovType.isSelected("Random"));

    SelectSetting jitterMode = new SelectSetting("Jitter Mode", "Jitter type")
            .value("2-Way", "3-Way", "Random", "Unpredictable")
            .selected("2-Way")
            .visible(() -> mode.isSelected("Jitter"));

    BooleanSetting manuals = new BooleanSetting("Manuals", "Enable manual yaw binds")
            .setValue(true)
            .visible(() -> isManualModeSupported(mode.getSelected()));

    BindSetting manualRight = new BindSetting("Manual Right", "Look right with bind")
            .visible(this::areManualsEnabled);

    BindSetting manualLeft = new BindSetting("Manual Left", "Look left with bind")
            .visible(this::areManualsEnabled);

    SelectSetting yawMode = new SelectSetting("Yaw Mode", "Horizontal rotation mode")
            .value("Random", "Opposite", "Away")
            .selected("Random")
            .visible(() -> !mode.isSelected("Spin") && !mode.isSelected("Lazy")
                    && !mode.isSelected("Jitter") && !mode.isSelected("WallHug") && !mode.isSelected("FOV"));

    SelectSetting pitchMode = new SelectSetting("Pitch Mode", "Vertical rotation mode")
            .value("Static", "Random")
            .selected("Random")
            .visible(() -> !mode.isSelected("FOV"));

    SliderSettings pitchValue = new SliderSettings("Pitch Value", "Fixed Pitch value for Static mode")
            .setValue(0.0F).range(-90.0F, 90.0F).visible(() -> !mode.isSelected("FOV") && !pitchMode.isSelected("Random"));

    SliderSettings jitterAngle = new SliderSettings("Jitter Angle", "Symmetric Yaw angle")
            .setValue(25.0F).range(0.0F, 180.0F)
            .visible(() -> mode.isSelected("Jitter") && (jitterMode.isSelected("2-Way") || jitterMode.isSelected("3-Way")));

    SelectSetting jitter3WayType = new SelectSetting("3-Way Type", "Third angle type")
            .value("Pitch", "Yaw")
            .selected("Pitch")
            .visible(() -> mode.isSelected("Jitter") && jitterMode.isSelected("3-Way"));

    SliderSettings jitter3WayThirdPitch = new SliderSettings("3-Way Pitch Angle", "Third Pitch angle")
            .setValue(0.0F).range(-90.0F, 90.0F)
            .visible(() -> mode.isSelected("Jitter") && jitterMode.isSelected("3-Way") && jitter3WayType.isSelected("Pitch"));

    SliderSettings jitter3WayThirdYaw = new SliderSettings("3-Way Yaw Angle", "Third Yaw angle")
            .setValue(0.0F).range(-180.0F, 180.0F)
            .visible(() -> mode.isSelected("Jitter") && jitterMode.isSelected("3-Way") && jitter3WayType.isSelected("Yaw"));

    SliderSettings jitterRandomMin = new SliderSettings("Random Min Delta", "Minimum Yaw delta")
            .setValue(15.0F).range(1.0F, 90.0F)
            .visible(() -> mode.isSelected("Jitter") && jitterMode.isSelected("Random"));

    SliderSettings jitterRandomMax = new SliderSettings("Random Max Delta", "Maximum Yaw delta")
            .setValue(45.0F).range(5.0F, 180.0F)
            .visible(() -> mode.isSelected("Jitter") && jitterMode.isSelected("Random"));

    public AntiAim() {
        super("AntiAim", "Manipulates server-side rotations to evade hits", ModuleCategory.RAGE);
        settings(
                mode,
                antiKnife,
                new SeparatorSetting("Main Mode"),
                lazyValue, spinSpeed,
                fovRadius, fovType, fovSpeed, fovRandomDelay,
                jitterMode,
                manuals,
                manualRight, manualLeft,
                yawMode, pitchMode, pitchValue,
                jitterAngle, jitter3WayType, jitter3WayThirdPitch, jitter3WayThirdYaw,
                jitterRandomMin, jitterRandomMax
        );

        cmData = Initialization.getInstance().getManager().getCmData();
    }

    @Override
    public void activate() {
        spin = true;
        stopTicks = 0;
        lastJitterDelta = 0f;
        spinAngle = mc.player != null ? mc.player.getYaw() : 0f;
        lastMode = mode.getSelected();
        manual = ManualMode.NONE;
        fovCircleAngle = 0f;
        fovLastDeltaYaw = 0f;
        fovLastDeltaPitch = 0f;
        fovRandomTicks = 0;
        fovSpinAngle = 0f;
        fovCurrentSpeed = fovSpeed.getValue();
        fovTargetSpeed = fovSpeed.getValue();
        fovCurrentRadiusRatio = 1f;
        fovTargetRadiusRatio = 1f;
        fovSmoothSpinChangeTicks = 0;
    }

    @Override
    public void deactivate() {
        manual = ManualMode.NONE;
        spin = true;
        stopTicks = 0;
        ticksToAttack = 0;
        ticksToUse = 0;
        allowNextUse = false;
        holdingAttackAction = false;
        holdingDestroyPos = null;
        lastJitterDelta = 0f;
        fovCircleAngle = 0f;
        fovLastDeltaYaw = 0f;
        fovLastDeltaPitch = 0f;
        fovRandomTicks = 0;
        fovSpinAngle = 0f;
        AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
    }

    private DisplayEntity.ItemDisplayEntity findNearestBomb(double maxDistance) {
        ItemDetector itemDetector = Initialization.getInstance().getManager().getItemDetector();
        if (itemDetector == null || mc.player == null) return null;

        DisplayEntity.ItemDisplayEntity nearest = null;
        double nearestDist = maxDistance;
        Vec3d playerPos = mc.player.getEntityPos();

        for (Map.Entry<DisplayEntity.ItemDisplayEntity, ItemType> entry : itemDetector.getDetectedItems().entrySet()) {
            if (entry.getValue() != ItemType.BOMB) continue;
            DisplayEntity.ItemDisplayEntity entity = entry.getKey();
            if (entity == null || entity.isRemoved()) continue;

            double dist = playerPos.distanceTo(entity.getEntityPos());
            if (dist <= nearestDist) {
                nearestDist = dist;
                nearest = entity;
            }
        }

        return nearest;
    }

    public void stopSpin(int ticks) {
        spin = false;
        stopTicks = Math.max(stopTicks, ticks);
        AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
    }

    private boolean isManualModeSupported(String modeName) {
        return "Lazy".equals(modeName) || "Jitter".equals(modeName) || "WallHug".equals(modeName);
    }

    private boolean areManualsEnabled() {
        return manuals.isValue() && isManualModeSupported(mode.getSelected());
    }

    @EventHandler
    public void on(KeyEvent e) {
        if (!areManualsEnabled()) return;

        int rightKey = manualRight.getKey();
        int leftKey = manualLeft.getKey();

        if (e.isKeyDown(rightKey)) {
            manual = manual == ManualMode.RIGHT ? ManualMode.NONE : ManualMode.RIGHT;
        } else if (e.isKeyDown(leftKey)) {
            manual = manual == ManualMode.LEFT ? ManualMode.NONE : ManualMode.LEFT;
        }
    }

    @EventHandler
    public void on(ClickEvent e) {
        if (e.getType() == ClickEvent.ClickType.ATTACK) {
            AutoShoot as = AutoShoot.getInstance();
            var su = Initialization.getInstance().getManager().getShootExecutor();
            TriggerBot tb = TriggerBot.getInstance();
            boolean autoAttacking = (as != null && as.isState() && as.isSpraying())
                    || (su != null && (su.isShooting || su.isSilentHolding() || su.isSyntheticTapActive()))
                    || (tb != null && tb.isState() && (tb.isShooting() || tb.isSpraying() || tb.isSyntheticTapActive()));
            if (autoAttacking) {
                stopSpin(1);
                return;
            }
            if (holdingAttackAction) {
                e.setCancelled(true);
                return;
            }
            if (ticksToAttack <= 0 && spin) {
                e.setCancelled(true);

                ticksToAttack = 1;
                stopSpin(1);
                AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            }
        } else if (e.getType() == ClickEvent.ClickType.USE) {
            if (allowNextUse) {
                allowNextUse = false;
                return;
            }
            if (ticksToUse > 0) {
                e.setCancelled(true);
                return;
            }
            if (spin || AngleConnection.INSTANCE.getCurrentAngle() != null) {
                e.setCancelled(true);

                ticksToUse = 1;
                stopSpin(4);
                AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            }
        }
    }

    @EventHandler
    public void on(DrawEvent e) {
        if (!areManualsEnabled()) return;

        int cx = mc.getWindow().getScaledWidth() / 2;
        int cy = mc.getWindow().getScaledHeight() / 2;
        int size = 18;
        float halfSize = (float) size / 2;

        DrawContext context = e.getDrawContext();

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx + 30, cy);
        context.getMatrices().rotate((float) Math.toRadians(90));
        context.drawTexture(
                RenderPipelines.GUI_TEXTURED,
                ARROW_TEXTURE,
                (int) (-halfSize),
                (int) (-halfSize),
                0, 0,
                size, size,
                size, size,
                manual == ManualMode.RIGHT ? 0xFFD94A4A : 0xFFFFFFFF
        );
        context.getMatrices().popMatrix();

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx - 30, cy);
        context.getMatrices().rotate((float) Math.toRadians(-92));
        context.drawTexture(
                RenderPipelines.GUI_TEXTURED,
                ARROW_TEXTURE,
                (int) (-halfSize),
                (int) (-halfSize),
                0, 0,
                size, size,
                size, size,
                manual == ManualMode.LEFT ? 0xFFD94A4A : 0xFFFFFFFF
        );
        context.getMatrices().popMatrix();
    }

    @EventHandler
    public void on(PostMovementEvent e) {
        if (mc.player == null || mc.player.networkHandler == null) {
            ticksToAttack = 0;
            ticksToUse = 0;
            holdingAttackAction = false;
            holdingDestroyPos = null;
            return;
        }

        if (holdingAttackAction && (!mc.options.attackKey.isPressed() || mc.player.getGameMode() == GameMode.SPECTATOR)) {
            Vec3d pos = mc.player.getEyePos();
            BlockPos blockPos = holdingDestroyPos != null ? holdingDestroyPos : new BlockPos((int) pos.x, (int) pos.y, (int) pos.z);
            Angle rotation = MathAngle.cameraAngle();

            mc.player.networkHandler.sendPacket(new PlayerActionC2SPacket(
                    PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK,
                    blockPos,
                    Direction.fromHorizontalDegrees(rotation.getYaw())
            ));

            holdingAttackAction = false;
            holdingDestroyPos = null;
        }

        if (ticksToAttack > 0 && --ticksToAttack == 0) {
            Vec3d pos = mc.player.getEyePos();
            BlockPos blockPos = new BlockPos((int) pos.x, (int) pos.y, (int) pos.z);
            Angle rotation = MathAngle.cameraAngle();
            GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
            boolean holdable = currentGun != null && (currentGun.isGrenade() || currentGun == GunType.BOMB);

            mc.player.networkHandler.sendPacket(new PlayerActionC2SPacket(
                    PlayerActionC2SPacket.Action.START_DESTROY_BLOCK,
                    blockPos,
                    Direction.fromHorizontalDegrees(rotation.getYaw())
            ));
            mc.player.networkHandler.sendPacket(new HandSwingC2SPacket(Hand.MAIN_HAND));

            if (holdable && mc.options.attackKey.isPressed()) {
                holdingAttackAction = true;
                holdingDestroyPos = blockPos;
            } else {
                mc.player.networkHandler.sendPacket(new PlayerActionC2SPacket(
                        PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK,
                        blockPos,
                        Direction.fromHorizontalDegrees(rotation.getYaw())
                ));
            }
        }

        if (ticksToUse > 0 && --ticksToUse == 0) {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            AngleConnection.INSTANCE.setRotation(null);
            allowNextUse = true;
            try {
                ((MinecraftClientAccessor) mc).invokeDoItemUse();
            } finally {
                allowNextUse = false;
            }
        }
    }

    @EventHandler
    public void on(TickEvent e) {
        String selectedMode = mode.getSelected();
        if (!selectedMode.equals(lastMode)) {
            manual = ManualMode.NONE;
            fovRandomTicks = 0;
            fovSmoothSpinChangeTicks = 0;
            fovCurrentSpeed = fovSpeed.getValue();
            fovTargetSpeed = fovSpeed.getValue();
            fovCurrentRadiusRatio = 1f;
            fovTargetRadiusRatio = 1f;
        }
        lastMode = selectedMode;
        if (!manuals.isValue()) {
            manual = ManualMode.NONE;
        }

        if (mc.player == null || mc.player.getGameMode() == GameMode.SPECTATOR) return;

        AutoShoot as = AutoShoot.getInstance();
        if (as != null && as.isState() && (as.isSpraying() || (!as.getSilentAim().isValue() && as.getCurrentTarget() != null))) {
            spin = false;
            stopTicks = 1;
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            return;
        }

        var su = Initialization.getInstance().getManager().getShootExecutor();
        if (su != null && (su.isShooting || su.isSilentHolding() || su.isSyntheticTapActive())) {
            spin = false;
            stopTicks = 1;
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            return;
        }

        TriggerBot tb = TriggerBot.getInstance();
        if (tb != null && tb.isState() && (tb.isShooting() || tb.isSpraying() || tb.isSyntheticTapActive())) {
            spin = false;
            stopTicks = 1;
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            return;
        }

        if (!Initialization.getInstance().getManager().getCmData().isRoundStarted()) {
            spin = false;
            stopTicks = 1;
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            return;
        }

        tickCounter++;

        boolean isClicking = mc.options.attackKey.isPressed() || mc.options.useKey.isPressed() || holdingAttackAction;

        if (isClicking) {
            spin = false;
            stoppedDueClick = true;
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
        } else if (stoppedDueClick) {
            spin = true;
            stoppedDueClick = false;
            stopTicks = 0;
        }

        if (stopTicks > 0) {
            spin = false;
            stopTicks--;
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            return;
        }
        if (stopTicks <= 0 && !spin && !stoppedDueClick && !isClicking && ticksToAttack <= 0 && ticksToUse <= 0) {
            spin = true;
        }

        if (!spin || stoppedDueClick || isClicking || ticksToAttack > 0 || ticksToUse > 0) {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.ANTI_AIM);
            return;
        }

        String currentMode = mode.getSelected();
        float targetYaw = mc.player.getYaw();
        float targetPitch = mc.player.getPitch();

        Vec3d enemyDirection = getNearestEnemyDirection();
        boolean hasEnemy = !enemyDirection.equals(Vec3d.ZERO);

        boolean goAntiKnife = false;

        if (mc.options.sneakKey.isPressed()) {
            DisplayEntity.ItemDisplayEntity nearestBomb = findNearestBomb(2.5);
            if (nearestBomb != null) {
                Vec3d eyePos = mc.player.getEyePos();
                Vec3d toBomb = nearestBomb.getEntityPos().subtract(eyePos);

                float yawToBomb = (float) Math.toDegrees(Math.atan2(-toBomb.x, toBomb.z));
                float pitchToBomb = MathHelper.clamp(
                        (float) -Math.toDegrees(Math.atan2(toBomb.y, Math.hypot(toBomb.x, toBomb.z))),
                        -90.0f,
                        90.0f
                );

                AngleConnection.INSTANCE.rotateTo(
                        new Angle(yawToBomb, pitchToBomb),
                        1,
                        TaskPriority.ANTI_AIM
                );

                targetYaw = yawToBomb;
                targetPitch = pitchToBomb;
                goAntiKnife = true;
            }
        }

        if (!goAntiKnife && antiKnife.isValue()) {
            CMPlayer nearestPlayer = null;
            double nearestDist = 1.75;

            for (CMPlayer player : cmData.getPlayers()) {
                if (player == null || !player.isAlive() || player.isTeammate()) continue;

                double dist = player.getLerpedPos().distanceTo(mc.player.getEntityPos());
                if (dist < nearestDist) {
                    nearestDist = dist;
                    nearestPlayer = player;
                }
            }

            if (nearestPlayer != null) {
                Box headBox = nearestPlayer.getRealHeadBox();
                if (headBox != null) {
                    Vec3d targetPos = headBox.getCenter();
                    Vec3d eyePos = mc.player.getEyePos();
                    Vec3d toTarget = targetPos.subtract(eyePos);

                    float yawToPlayer = (float) Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z));
                    float pitchToPlayer = (float) -Math.toDegrees(Math.atan2(toTarget.y, Math.hypot(toTarget.x, toTarget.z)));

                    AngleConnection.INSTANCE.rotateTo(
                            new Angle(yawToPlayer, pitchToPlayer),
                            1,
                            TaskPriority.ANTI_AIM
                    );

                    targetYaw = yawToPlayer;
                    targetPitch = (float) Math.clamp(pitchToPlayer, -90.0, 90.0);
                    goAntiKnife = true;
                }
            }
        }

        if (!goAntiKnife) {
            switch (currentMode) {
                case "Lazy" -> {
                    boolean isManual = manuals.isValue() && manual != ManualMode.NONE;

                    targetPitch = switch (pitchMode.getSelected()) {
                        case "Static" -> pitchValue.getValue();
                        case "Random" -> random.nextFloat(-90, 90);
                        default -> random.nextFloat(-90, 90);
                    };

                    if (isManual) {
                        float currentYaw = mc.player.getYaw();

                        if (manual == ManualMode.RIGHT) {
                            targetYaw = currentYaw + 90;
                        } else {
                            targetYaw = currentYaw - 90;
                        }
                    } else {
                        targetYaw = mc.player.getYaw() + Math.abs(lazyValue.getValue());
                    }
                }
                case "Spin" -> {
                    spinAngle += spinSpeed.getValue();
                    spinAngle = MathHelper.wrapDegrees(spinAngle);
                    targetYaw = spinAngle;

                    targetPitch = switch (pitchMode.getSelected()) {
                        case "Static" -> pitchValue.getValue();
                        case "Random" -> random.nextFloat(-90, 90);
                        default -> random.nextFloat(-90, 90);
                    };
                }
                case "Jitter" -> {
                    String selectedJitter = jitterMode.getSelected();
                    boolean isManual = manuals.isValue() && manual != ManualMode.NONE;

                    float yawOffset = 0f;
                    if (isManual) {
                        yawOffset = manual == ManualMode.RIGHT ? -90 : 90;
                    }

                    boolean changePitch = true;

                    switch (selectedJitter) {
                        case "2-Way" -> {
                            float angle = jitterAngle.getValue();
                            targetYaw = mc.player.getYaw() + 180 + (tickCounter % 2 == 0 ? angle : -angle) + yawOffset;
                        }
                        case "3-Way" -> {
                            float angle = jitterAngle.getValue();
                            int step = tickCounter % 3;

                            if (jitter3WayType.isSelected("Pitch")) {
                                float thirdPitch = jitter3WayThirdPitch.getValue();

                                if (step == 0) {
                                    targetYaw = mc.player.getYaw() + 180 + yawOffset;
                                    targetPitch = thirdPitch;
                                } else {
                                    targetYaw = mc.player.getYaw() + 180 + (step == 1 ? angle : -angle) + yawOffset;
                                    targetPitch = 90;
                                }
                                targetPitch = MathHelper.clamp(targetPitch, -90.0f, 90.0f);
                                changePitch = false;
                            } else {
                                float thirdYaw = jitter3WayThirdYaw.getValue();
                                float offset = step == 0 ? thirdYaw : (step == 1 ? angle : -angle);
                                targetYaw = mc.player.getYaw() + 180 + offset + yawOffset;
                            }
                        }
                        case "Random" -> {
                            float minDelta = jitterRandomMin.getValue();
                            float maxDelta = jitterRandomMax.getValue();

                            if (tickCounter % 2 == 0) {
                                float newDelta = minDelta + random.nextFloat() * (maxDelta - minDelta);
                                if (random.nextBoolean()) {
                                    newDelta = -newDelta;
                                }
                                lastJitterDelta = newDelta;
                            }

                            if (tickCounter % 2 == 0) {
                                targetYaw = mc.player.getYaw() + 180 + lastJitterDelta + yawOffset;
                            } else {
                                targetYaw = mc.player.getYaw() + 180 - lastJitterDelta + yawOffset;
                            }
                        }
                        case "Unpredictable" -> {
                            float minDelta = jitterRandomMin.getValue();
                            float maxDelta = jitterRandomMax.getValue();

                            if (tickCounter % random.nextInt(2, 5) == 0) {
                                float newDelta = minDelta + random.nextFloat() * (maxDelta - minDelta);
                                if (random.nextBoolean()) newDelta = -newDelta;
                                lastJitterDelta = newDelta;
                            }

                            if (random.nextFloat() < 0.08f) {
                                lastJitterDelta = (random.nextBoolean() ? 1 : -1) * random.nextFloat(minDelta, maxDelta);
                            }

                            float sign = random.nextBoolean() ? 1f : -1f;
                            targetYaw = mc.player.getYaw() + 180 + lastJitterDelta * sign + yawOffset;
                        }
                    }

                    if (changePitch) {
                        targetPitch = switch (pitchMode.getSelected()) {
                            case "Static" -> pitchValue.getValue();
                            case "Random" -> random.nextFloat(-90, 90);
                            default -> random.nextFloat(-90, 90);
                        };
                    }
                }
                case "Static" -> {
                    switch (yawMode.getSelected()) {
                        case "Random" -> targetYaw = random.nextFloat(-180, 180);
                        case "Opposite" -> {
                            if (hasEnemy) {
                                targetYaw = getOppositeYaw(enemyDirection);
                            } else {
                                targetYaw = random.nextFloat(-180, 180);
                            }
                        }
                        case "Away" -> {
                            if (hasEnemy) {
                                targetYaw = getAwayYaw(enemyDirection);
                            } else {
                                targetYaw = random.nextFloat(-180, 180);
                            }
                        }
                    }

                    targetPitch = switch (pitchMode.getSelected()) {
                        case "Static" -> pitchValue.getValue();
                        case "Random" -> random.nextFloat(-90, 90);
                        default -> random.nextFloat(-90, 90);
                    };

                    targetPitch = Math.min(90, Math.max(-90, targetPitch));
                }
                case "WallHug" -> {
                    WallInfo wall = findClosestWall();

                    if (manuals.isValue() && manual != ManualMode.NONE) {
                        float currentYaw = mc.player.getYaw();

                        if (manual == ManualMode.RIGHT) {
                            targetYaw = currentYaw + 90;
                        } else {
                            targetYaw = currentYaw - 90;
                        }

                        targetYaw += (float) (Math.sin(tickCounter * 0.4) * 3.0);
                    } else {
                        if (wall != null) {
                            Vec3d normal = wall.normal;
                            Vec3d parallel1 = new Vec3d(-normal.z, 0, normal.x);
                            Vec3d parallel2 = new Vec3d(normal.z, 0, -normal.x);

                            int blocks1 = countBlocksInDirection(wall.pos, parallel1, 5);
                            int blocks2 = countBlocksInDirection(wall.pos, parallel2, 5);

                            float yaw1 = (float) Math.toDegrees(Math.atan2(parallel1.z, parallel1.x)) - 90.0f;
                            float yaw2 = (float) Math.toDegrees(Math.atan2(parallel2.z, parallel2.x)) - 90.0f;

                            float currentYaw = mc.player.getYaw();
                            float diff1 = Math.abs(MathHelper.wrapDegrees(yaw1 - currentYaw));
                            float diff2 = Math.abs(MathHelper.wrapDegrees(yaw2 - currentYaw));

                            if (blocks1 > blocks2) {
                                targetYaw = yaw1;
                            } else if (blocks2 > blocks1) {
                                targetYaw = yaw2;
                            } else {
                                targetYaw = diff1 > diff2 ? yaw1 : yaw2;
                            }

                            targetYaw += (float) (Math.sin(tickCounter * 0.5) * 2.0);
                        } else {
                            targetYaw = MathHelper.wrapDegrees(mc.player.getYaw() + 180);
                        }
                    }

                    targetPitch = switch (pitchMode.getSelected()) {
                        case "Static" -> pitchValue.getValue();
                        default -> random.nextFloat(-90, 90);
                    };
                }
                case "UpDown" -> {
                    if (tickCounter % 2 == 0) {
                        if (random.nextBoolean()) {
                            targetPitch = random.nextFloat(87.0f, 90.0f);
                        } else {
                            targetPitch = random.nextFloat(-90.0f, -87.0f);
                        }
                    } else {
                        targetPitch = random.nextFloat(-10.0f, 10.0f);
                    }
                    targetYaw = random.nextFloat(-180.0f, 180.0f);
                }
                case "FOV" -> {
                    float centerYaw = mc.player.getYaw();
                    float centerPitch = mc.player.getPitch();
                    float radius = fovRadius.getValue();

                    switch (fovType.getSelected()) {
                        case "Circle" -> {
                            fovCircleAngle += fovSpeed.getValue();
                            fovCircleAngle = MathHelper.wrapDegrees(fovCircleAngle);
                            double rad = Math.toRadians(fovCircleAngle);
                            float deltaYaw = (float) (radius * Math.cos(rad));
                            float deltaPitch = (float) (radius * Math.sin(rad));
                            targetYaw = centerYaw + deltaYaw;
                            targetPitch = centerPitch + deltaPitch;
                        }
                        case "Random" -> {
                            int delay = Math.max(1, fovRandomDelay.getInt());
                            if (fovRandomTicks <= 0) {
                                double angle = random.nextDouble() * Math.PI * 2.0;
                                double dist = Math.sqrt(random.nextDouble()) * radius;
                                fovLastDeltaYaw = (float) (dist * Math.cos(angle));
                                fovLastDeltaPitch = (float) (dist * Math.sin(angle));
                                fovRandomTicks = delay;
                            }
                            fovRandomTicks--;
                            targetYaw = centerYaw + fovLastDeltaYaw;
                            targetPitch = centerPitch + fovLastDeltaPitch;
                        }
                        case "Smooth Spin" -> {
                            if (--fovSmoothSpinChangeTicks <= 0) {
                                fovSmoothSpinChangeTicks = random.nextInt(10, 25);
                                float baseSpeed = fovSpeed.getValue();
                                float direction = random.nextBoolean() ? 1.0f : -1.0f;
                                fovTargetSpeed = direction * baseSpeed * (0.6f + random.nextFloat() * 0.8f);
                                fovTargetRadiusRatio = 0.4f + random.nextFloat() * 0.6f;
                            }

                            fovCurrentSpeed = MathHelper.lerp(0.15f, fovCurrentSpeed, fovTargetSpeed);
                            fovCurrentRadiusRatio = MathHelper.lerp(0.1f, fovCurrentRadiusRatio, fovTargetRadiusRatio);
                            fovSpinAngle = MathHelper.wrapDegrees(fovSpinAngle + fovCurrentSpeed);

                            double rad = Math.toRadians(fovSpinAngle);
                            float currentRadius = radius * fovCurrentRadiusRatio;
                            float deltaYaw = (float) (currentRadius * Math.cos(rad));
                            float deltaPitch = (float) (currentRadius * Math.sin(rad));

                            targetYaw = centerYaw + deltaYaw;
                            targetPitch = centerPitch + deltaPitch;
                        }
                    }

                    targetPitch = MathHelper.clamp(targetPitch, -90.0f, 90.0f);
                }
            }
        }

        AngleConnection.INSTANCE.rotateTo(
                new Angle(targetYaw, targetPitch),
                1,
                TaskPriority.ANTI_AIM
        );
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        setState(false);
    }

    // Helper methods
    private static class WallInfo {
        Vec3d normal;
        BlockPos pos;
    }

    private WallInfo findClosestWall() {
        if (mc.player == null || mc.world == null) return null;

        Vec3d eyePos = mc.player.getEyePos();
        BlockPos playerPos = mc.player.getBlockPos();

        WallInfo best = null;
        double bestDist = Double.MAX_VALUE;

        BlockPos[] checkOffsets = {
                new BlockPos(1, 0, 0), new BlockPos(-1, 0, 0),
                new BlockPos(0, 0, 1), new BlockPos(0, 0, -1),
                new BlockPos(1, 0, 1), new BlockPos(-1, 0, -1),
                new BlockPos(1, 0, -1), new BlockPos(-1, 0, 1)
        };

        for (BlockPos offset : checkOffsets) {
            BlockPos wallPos = playerPos.add(offset);
            if (isSolidBlock(wallPos) || isSolidBlock(wallPos.up())) {
                Vec3d wallCenter = Vec3d.ofCenter(wallPos);
                Vec3d normal = getClosestFaceNormal(wallCenter, eyePos);

                double dist = eyePos.distanceTo(wallCenter);
                if (dist < bestDist) {
                    bestDist = dist;
                    WallInfo info = new WallInfo();
                    info.normal = normal;
                    info.pos = wallPos;
                    best = info;
                }
            }
        }
        return best;
    }

    private int countBlocksInDirection(BlockPos wallPos, Vec3d dir, int maxSteps) {
        if (mc.world == null) return 0;
        int count = 0;
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int i = 1; i <= maxSteps; i++) {
            mutable.set(
                    wallPos.getX() + (int) Math.round(dir.x * i),
                    wallPos.getY(),
                    wallPos.getZ() + (int) Math.round(dir.z * i)
            );
            BlockState state = mc.world.getBlockState(mutable);
            if (state.isSolidBlock(mc.world, mutable)) {
                count++;
            } else {
                break;
            }
        }
        return count;
    }

    private Vec3d getClosestFaceNormal(Vec3d blockCenter, Vec3d eyePos) {
        Vec3d diff = eyePos.subtract(blockCenter);
        double absX = Math.abs(diff.x);
        double absZ = Math.abs(diff.z);

        if (absX > absZ) {
            return new Vec3d(Math.signum(diff.x), 0, 0);
        } else {
            return new Vec3d(0, 0, Math.signum(diff.z));
        }
    }

    private boolean isSolidBlock(BlockPos pos) {
        if (mc.world == null) return false;
        BlockState state = mc.world.getBlockState(pos);
        return state.isSolidBlock(mc.world, pos);
    }

    private Vec3d getNearestEnemyDirection() {
        if (mc.player == null) return Vec3d.ZERO;

        double nearestDistance = 100.0;
        Vec3d nearestDirection = Vec3d.ZERO;

        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null) continue;
            if (player.isTeammate()) continue;

            Vec3d toEnemy = player.getPos().subtract(mc.player.getEyePos());
            double distance = toEnemy.length();

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestDirection = toEnemy.normalize();
            }
        }

        return nearestDirection;
    }

    private float getOppositeYaw(Vec3d direction) {
        if (direction.equals(Vec3d.ZERO)) return random.nextFloat(-180, 180);

        float yaw = (float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90;
        return yaw + 180;
    }

    private float getAwayYaw(Vec3d direction) {
        if (direction.equals(Vec3d.ZERO)) return random.nextFloat(-180, 180);

        float yaw = (float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90;
        return yaw + 90 + (random.nextFloat(-30, 30));
    }
}