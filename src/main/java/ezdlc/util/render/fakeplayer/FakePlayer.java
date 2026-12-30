package ezdlc.util.render.fakeplayer;

import com.mojang.authlib.GameProfile;
import ezdlc.IMinecraft;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import lombok.Getter;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

@Getter
public class FakePlayer implements IMinecraft {
    private final PlayerEntity fakeEntity;

    public FakePlayer(ClientWorld world) {
        this.fakeEntity = new OtherClientPlayerEntity(
                world,
                new GameProfile(
                        UUID.fromString("66666666-6666-6666-6666-666666666666"),
                        "EZDLC"
                )
        );

        if (mc.player != null) {
            Angle angle = AngleConnection.INSTANCE.getRotation();

            fakeEntity.limbAnimator.setSpeed(mc.player.limbAnimator.getSpeed());
            fakeEntity.getInterpolator().setLerpDuration(1);
            this.fakeEntity.getInterpolator().refreshPositionAndAngles(mc.player.getEntityPos(), angle.getYaw(), angle.getPitch());
            this.fakeEntity.setYaw(angle.getYaw());
            this.fakeEntity.setPitch(angle.getPitch());
            this.fakeEntity.setBodyYaw(angle.getYaw());
            this.fakeEntity.setHeadYaw(angle.getYaw());
            this.fakeEntity.setPose(mc.player.getPose());
        }

        world.addEntity(this.fakeEntity);
    }
    
    public void update() {
        if (mc.player == null || fakeEntity == null) return;

        Angle angle = AngleConnection.INSTANCE.getRotation();

        fakeEntity.limbAnimator.setSpeed(mc.player.limbAnimator.getSpeed());
        fakeEntity.getInterpolator().setLerpDuration(1);
        fakeEntity.getInterpolator().refreshPositionAndAngles(mc.player.getEntityPos(), angle.getYaw(), angle.getPitch());
        fakeEntity.setYaw(angle.getYaw());
        fakeEntity.setPitch(angle.getPitch());
        fakeEntity.setBodyYaw(angle.getYaw());
        fakeEntity.setHeadYaw(angle.getYaw());
        fakeEntity.setPose(mc.player.getPose());

        fakeEntity.setVelocity(mc.player.getVelocity());
    }
    
    public void remove() {
        if (fakeEntity != null && mc.world != null) {
            mc.world.removeEntity(fakeEntity.getId(), Entity.RemovalReason.DISCARDED);
        }
    }
}