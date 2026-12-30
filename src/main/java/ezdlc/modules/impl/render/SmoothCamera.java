package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.CameraEvent;
import ezdlc.events.impl.CameraPositionEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.ray.Angle;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class SmoothCamera extends ModuleStructure {
    public static SmoothCamera getInstance() {
        return Instance.get(SmoothCamera.class);
    }

    public final SliderSettings speed = new SliderSettings("Smoothness", "Camera smoothing speed")
            .range(0.01f, 0.5f)
            .setValue(0.08f);

    private float smoothYaw = 0.0f;
    private float smoothPitch = 0.0f;
    private Vec3d smoothPos = null;
    private boolean initialized = false;

    public SmoothCamera() {
        super("SmoothCamera", "Adds smooth interpolation to camera movement", ModuleCategory.RENDER);
        settings(speed);
    }

    @Override
    public void activate() {
        initialized = false;
        smoothPos = null;
    }

    @Override
    public void deactivate() {
        initialized = false;
        smoothPos = null;
    }

    @EventHandler
    public void onCamera(CameraEvent e) {
        if (mc.options.getPerspective().isFirstPerson()) return;

        Angle target = e.getAngle();

        if (!initialized) {
            smoothYaw = target.getYaw();
            smoothPitch = target.getPitch();
            initialized = true;
            return;
        }

        float factor = speed.getValue();
        float yawDelta = MathHelper.wrapDegrees(target.getYaw() - smoothYaw);
        smoothYaw += yawDelta * factor;
        smoothPitch += (target.getPitch() - smoothPitch) * factor;

        e.setAngle(new Angle(smoothYaw, smoothPitch));
        e.cancel();
    }

    @EventHandler
    public void onCameraPos(CameraPositionEvent e) {
        if (mc.options.getPerspective().isFirstPerson()) return;

        Vec3d target = e.getPos();

        if (smoothPos == null) {
            smoothPos = target;
            return;
        }

        float factor = speed.getValue();
        smoothPos = new Vec3d(
                smoothPos.x + (target.x - smoothPos.x) * factor,
                smoothPos.y + (target.y - smoothPos.y) * factor,
                smoothPos.z + (target.z - smoothPos.z) * factor
        );

        e.setPos(smoothPos);
    }
}