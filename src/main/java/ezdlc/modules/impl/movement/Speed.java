package ezdlc.modules.impl.movement;

import com.google.common.eventbus.Subscribe;
import ezdlc.Initialization;
import ezdlc.util.move.AutoStop;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.*;
import ezdlc.modules.impl.rage.PeekAssist;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.util.Instance;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.render.Render2D;
import ezdlc.util.string.PlayerInteractionHelper;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Box;

public final class Speed extends ModuleStructure {
    public static Speed getInstance() {
        return Instance.get(Speed.class);
    }

    /*private boolean prevForward, prevBack, prevLeft, prevRight;
    private boolean lastGround = false;
    private boolean cancel = false;

    private boolean stoppedByWall = false;
    private boolean stoppedByEntity = false;

    private boolean worked = false;

    private final CMData cmData;*/

    BooleanSetting autoKnife = new BooleanSetting("Auto-Knife", "Allows you to run with all weapons")
            .setValue(true);

    private int prevSlot = -1;

    public Speed() {
        super("Speed", "Increases movement speed", ModuleCategory.MOVEMENT);
        setWorkOnSafeMod(false);
        setUnregisterEvents(false);
        //settings(autoKnife);

        //this.cmData = Initialization.getInstance().getManager().getCmData();
    }

    // cancel jumps
    /*@EventHandler
    public void on(KeyEvent e) {
        if (!shouldWork()) return;

        if (e.isKeyDown(KeyBindUtil.getBoundKey(mc.options.jumpKey).getCode())) {
            e.cancel();
        }
    }*/

    /*@EventHandler
    public void on(TickEvent e) {
        if (!shouldWork()) return;

        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();

        boolean canUseSpeed = canUseSpeed();

        if (autoKnife.isValue() && !canUseSpeed && (currentGun == null || !currentGun.isKnife())) {
            if (prevSlot == -1) {
                prevSlot = currentGun == null
                        ? Initialization.getInstance().getManager().getCmData().getCurrentSlot()
                        : switch (currentGun.getCategory()) {
                    case PISTOL -> 1;
                    case KNIFE -> 2;
                    case GRENADE -> 3;
                    default -> 0;
                };
            }
            mc.player.getInventory().setSelectedSlot(2);
            mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
            return;
        } else if (!autoKnife.isValue() && prevSlot != -1) {
            mc.player.getInventory().setSelectedSlot(prevSlot);
            prevSlot = -1;
            mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
            return;
        }

        if (!canUseSpeed) return;

        worked = true;

        if (mc.player.isOnGround()) {
            boolean forward = mc.options.forwardKey.isPressed();
            boolean back = mc.options.backKey.isPressed();
            boolean left = mc.options.leftKey.isPressed();
            boolean right = mc.options.rightKey.isPressed();

            //boolean onlyForward = forward && !back && !left && !right;

            Angle angle = AngleConnection.INSTANCE.getRotation();
            float yaw = angle.getYaw();
            float pitch = angle.getPitch();

            if (!cancel) {
                boolean changed = (forward != prevForward) || (back != prevBack) || (left != prevLeft) || (right != prevRight);

                prevForward = forward;
                prevBack = back;
                prevLeft = left;
                prevRight = right;
                float moveYaw = mc.player.getYaw();

                if (forward && !back) {
                    if (left && !right) moveYaw -= 45;
                    else if (right && !left) moveYaw += 45;
                } else if (back && !forward) {
                    moveYaw += 180;
                    if (left && !right) moveYaw += 45;
                    else if (right && !left) moveYaw -= 45;
                } else if (left && !right && !forward && !back) {
                    moveYaw -= 90;
                } else if (right && !left && !forward && !back) {
                    moveYaw += 90;
                }

                float yawRad = (float) Math.toRadians(moveYaw);

                //float speed = mc.player.getInventory().getSelectedSlot() == 2 ? (onlyForward ? 0.37F : !forward ? 0.2F : 0.31F) : !forward ? 0.2F : 0.30f;
                double speed = !forward ? 0.2 : 0.30;

                {
                    double predictedX = mc.player.getX() + (-Math.sin(yawRad) * speed) * 2;
                    double predictedZ = mc.player.getZ() + (Math.cos(yawRad) * speed) * 2;
                    double currentY = mc.player.getY();

                    Box stepBox = new Box(
                            predictedX - 0.3, currentY + 0.5, predictedZ - 0.3,
                            predictedX + 0.3, currentY + 1.8, predictedZ + 0.3
                    );

                    Box groundBox = new Box(
                            predictedX - 0.3, currentY, predictedZ - 0.3,
                            predictedX + 0.3, currentY + 0.6, predictedZ + 0.3
                    );

                    boolean hasStep = !mc.world.isSpaceEmpty(stepBox);
                    boolean hasWall = !mc.world.isSpaceEmpty(groundBox);

                    if (hasStep || hasWall) {
                        if (!stoppedByWall) {
                            mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
                            stoppedByWall = true;
                        }
                        return;
                    }
                }

                stoppedByWall = false;

                double fullOffsetX = -Math.sin(yawRad) * speed;
                double fullOffsetZ = Math.cos(yawRad) * speed;

                Box afterMoveBox = mc.player.getBoundingBox()
                        .offset(fullOffsetX, 0, fullOffsetZ)
                        .expand(0.07, 0, 0.07);
                if (!mc.world.isSpaceEmpty(afterMoveBox)) {
                    mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
                    return;
                }

                Box playerBox = mc.player.getBoundingBox().offset(fullOffsetX, 0, fullOffsetZ);
                for (CMPlayer player : cmData.getPlayers()) {
                    if (!player.isAlive()) continue;

                    Box collisionBox = player.getLerpedFullBodyBox() != null ? player.getLerpedFullBodyBox() : player.getLerpedBodyBox();
                    if (collisionBox != null && collisionBox.expand(0.3, 0.2, 0.3).intersects(playerBox)) {
                        if (!stoppedByEntity) {
                            mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
                            stoppedByEntity = true;
                        }
                        return;
                    }
                }

                stoppedByEntity = false;

                if (!changed) {
                    PlayerInteractionHelper.sendPacketWithOutEvent(new PlayerMoveC2SPacket.Full(
                            mc.player.getX() + fullOffsetX,
                            mc.player.getY(),
                            mc.player.getZ() + fullOffsetZ,
                            yaw,
                            pitch,
                            mc.player.isOnGround(),
                            mc.player.horizontalCollision
                    ));
                }

                //float speed2 = mc.player.getInventory().getSelectedSlot() == 2 ? (onlyForward ? 0.545F : !forward ? 0.3F : 0.505F) : !forward ? 0.3F : 0.48F;
                float speed2 = !forward ? 0.3F : 0.48F;

                MoveUtil.setVelocity(changed ? 0.01F : speed2, mc.player.getYaw());
            } else {
                MoveUtil.setVelocity((forward ? 0.19F : 0.1F), mc.player.getYaw());
            }
        } else {
            if (lastGround) {
                mc.player.setVelocity(0, mc.player.getVelocity().y, 0);
            }
        }

        lastGround = mc.player.isOnGround();
    }*/

    private boolean shouldWork() {
        /*if (mc.player == null) return false;

        if (!Initialization.onCherryPizza()) return false;
        if (Flight.getInstance().isState()
                || AutoStop.getInstance().isStop()
                || mc.player.isSneaking()) return false;

        return isState() || PeekAssist.getInstance().isReturning();*/
        return false;
    }

    public boolean canUseSpeed() {
        /*GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (currentGun == null || currentGun.isKnife() || currentGun.isGrenade() || currentGun.isOther()) return true;

        if (currentGun.isSniper() && currentGun != GunType.SSG_08) return false;
        if (currentGun == GunType.REVOLVER_R8) return false;
        if (currentGun.isRifle()) return false;
        if (currentGun.isShotgun()) return false;
        return !currentGun.isMachineGun();*/
        return false;
    }

    /*@EventHandler
    public void onRender(Render2D e) {
        if (!worked) return;

        Box box = mc.player.getBoundingBox().expand(0.3, 0, 0.3);
        cancel = !mc.world.isSpaceEmpty(box);
    }*/

    /*@Override
    public void deactivate() {
        if (!worked) return;

        if (prevSlot != -1) {
            mc.player.getInventory().setSelectedSlot(prevSlot);
            prevSlot = -1;
        }

        mc.player.setVelocity(0, 0, 0);
        worked = false;
    }*/
}