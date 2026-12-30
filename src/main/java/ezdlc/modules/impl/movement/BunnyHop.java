package ezdlc.modules.impl.movement;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.mixin.ILivingEntity;
import ezdlc.modules.impl.rage.FakeLag;
import ezdlc.modules.impl.rage.TickBase;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.move.MoveUtil;
import lombok.Getter;
import net.minecraft.world.GameMode;

public class BunnyHop extends ModuleStructure {
    public static BunnyHop getInstance() {
        return Instance.get(BunnyHop.class);
    }

    @Getter
    private boolean lagging = false;
    private int airTicks = 0;

    BooleanSetting removeJumpDelay = new BooleanSetting("Remove jump delay", "Remove jump delay")
            .setValue(false);

    BooleanSetting lowHop = new BooleanSetting("Low Hop", "Low Hop")
            .setValue(false);

    SliderSettings lowDistance = new SliderSettings("Low Distance", "Low Distance")
            .range(0.05F, 0.5F)
            .setValue(0.2F)
            .visible(lowHop::isValue);

    public boolean isLowHop() {
        return lowHop.isValue();
    }

    public float getLowDistance() {
        return lowDistance.getValue();
    }

    public BunnyHop() {
        super("BunnyHop", "Automatically jumps to maintain momentum", ModuleCategory.MOVEMENT);
        settings(
                removeJumpDelay,
                new SeparatorSetting("Low Hop"),
                lowHop, lowDistance
        );
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (!isState() || mc.player == null || mc.world == null) return;

        TickBase tickBase = TickBase.getInstance();
        if (FakeLag.getInstance().isState()
                || (tickBase != null && tickBase.isState() && tickBase.getPhase() == TickBase.Phase.RELEASING)) {
            stopLag();
            airTicks = 0;
            return;
        }

        boolean canBhop = mc.player.getGameMode() != GameMode.SPECTATOR
                && !mc.player.isSneaking()
                && !mc.player.isTouchingWater()
                && !mc.player.isInLava()
                && !mc.player.isClimbing()
                && mc.options.jumpKey.isPressed()
                && MoveUtil.hasPlayerMovement();

        if (!canBhop) {
            stopLag();
            airTicks = 0;
            return;
        }

        if (!lagging) {
            lagging = true;
        }

        if (removeJumpDelay.isValue()) {
            ((ILivingEntity) mc.player).setLastJumpCooldown(0);
        }

        boolean ground = mc.player.isOnGround();
        if (ground) {
            airTicks = 0;
        } else {
            int targetAirTicks = (lowHop.isValue() && lowDistance.getValue() < 0.15F) ? 4 : 5;

            if (++airTicks == targetAirTicks) {
                FakeLag fakeLag = FakeLag.getInstance();
                if (fakeLag != null) {
                    fakeLag.flushAllImmediately();
                }
            }
        }
    }

    public void stopLag() {
        if (lagging) {
            lagging = false;
            FakeLag fakeLag = FakeLag.getInstance();
            if (fakeLag != null) {
                fakeLag.flushAllImmediately();
            }
        }
    }

    @Override
    public void deactivate() {
        airTicks = 0;
        stopLag();
    }
}
