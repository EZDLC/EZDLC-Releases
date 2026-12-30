package ezdlc.modules.impl.player;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.*;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.math.MathUtils;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.ray.AngleConnection;
import net.minecraft.client.option.Perspective;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.util.math.Vec3d;

public class FreeCam extends ModuleStructure {
    public static FreeCam getInstance() {
        return Instance.get(FreeCam.class);
    }

    private Vec3d pos, prevPos;

    SliderSettings speedSetting = new SliderSettings("Speed", "Speed of camera")
            .setValue(2.0F)
            .range(0.5F, 5.0F);

    BooleanSetting freezeSetting = new BooleanSetting("Freeze", "Freeze")
            .setValue(false);

    BooleanSetting reloadChunksSetting = new BooleanSetting("Reload chunks", "Disables cave culling")
            .setValue(true);

    BooleanSetting toggleOnLogSetting = new BooleanSetting("Off after disable", "Off after disable")
            .setValue(true);

    public FreeCam() {
        super("FreeCam", "Detaches the camera to move freely around the world", ModuleCategory.PLAYER);
        setWorkOnSafeMod(false);
        settings(speedSetting, freezeSetting, reloadChunksSetting, toggleOnLogSetting);
    }

    @Override
    public void activate() {
        prevPos = pos = mc.getEntityRenderDispatcher().camera.getCameraPos();

        if (reloadChunksSetting.isValue()) {
            mc.worldRenderer.reload();
        }
    }

    @Override
    public void deactivate() {
        if (reloadChunksSetting.isValue()) {
            mc.execute(mc.worldRenderer::reload);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        switch (e.getPacket()) {
            case PlayerMoveC2SPacket move when freezeSetting.isValue() -> e.cancel();
            case PlayerRespawnS2CPacket respawn -> setState(false);
            case GameJoinS2CPacket join -> setState(false);
            default -> {}
        }
    }

    @EventHandler
    public void onMove(MoveEvent e) {
        if (freezeSetting.isValue()) {
            e.setMovement(Vec3d.ZERO);
        }
    }

    @EventHandler
    public void onInput(InputEvent e) {
        float speed = speedSetting.getValue();
        double[] motion = MoveUtil.calculateDirection(e.forward(), e.sideways(), speed, AngleConnection.INSTANCE.getRotation().getYaw());

        prevPos = pos;
        pos = pos.add(motion[0], e.getInput().jump() ? speed : e.getInput().sneak() ? -speed : 0, motion[1]);

        e.inputNone();
    }

    @EventHandler
    public void onCameraPosition(CameraPositionEvent e) {
        e.setPos(MathUtils.interpolate(prevPos, pos));
        mc.options.setPerspective(Perspective.FIRST_PERSON);
    }

    @EventHandler
    public void onChunkOcclusion(ChunkOcclusionEvent event) {
        event.setCancelled(true);
    }

    @EventHandler
    public void onGameLeft(GameLeftEvent event) {
        if (toggleOnLogSetting.isValue()) {
            setState(false);
        }
    }
}