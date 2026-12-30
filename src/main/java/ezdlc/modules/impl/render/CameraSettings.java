package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.CameraEvent;
import ezdlc.events.impl.FovEvent;
import ezdlc.events.impl.HotBarScrollEvent;
import ezdlc.events.impl.KeyEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BindSetting;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.Instance;
import ezdlc.util.math.MathUtils;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.string.PlayerInteractionHelper;
import lombok.Getter;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;

@Getter
public class CameraSettings extends ModuleStructure {
    public static CameraSettings getInstance() {
        return Instance.get(CameraSettings.class);
    }

    private float fov = 70;
    private float smoothFov = 70;
    private float lastChangedFov = 30;

    BooleanSetting cameraClip = new BooleanSetting("Camera Clip", "Camera passes through blocks")
            .setValue(true);

    BooleanSetting disableFrontView = new BooleanSetting("Disable Front View", "F5 toggles only between 1st and 3rd person (no front view)")
            .setValue(true);

    BooleanSetting cameraAnimation = new BooleanSetting("Animation", "Camera animation")
            .setValue(true);

    SliderSettings animationDuration = new SliderSettings("Animation Duration", "Camera animation duration")
            .range(100, 500)
            .setValue(150)
            .visible(() -> cameraAnimation.isValue());

    SliderSettings distanceSetting = new SliderSettings("Camera Distance", "Camera distance adjustment")
            .setValue(3.0F).range(2.0F, 5.0F);

    SliderSettings yOffset = new SliderSettings("Y Offset", "Camera Y offset")
            .setValue(0.5F).range(-2.0F, 2.0F);

    BindSetting zoomSetting = new BindSetting("Zoom", "Key for camera zoom");

    public CameraSettings() {
        super("CameraSettings", "Customizes third-person camera distance and behavior", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("Main"),
                cameraClip,
                disableFrontView,
                new SeparatorSetting("Animation"),
                cameraAnimation,
                animationDuration,
                new SeparatorSetting("Offsets"),
                distanceSetting,
                yOffset,
                new SeparatorSetting("Zoom"),
                zoomSetting
        );
    }

    @Override
    public void activate() {
        super.activate();

        if (mc.options != null && mc.options.getFov() != null) {
            fov = mc.options.getFov().getValue().floatValue();
            smoothFov = fov;
            lastChangedFov = Math.max(10.0f, fov - 20.0f);
        }

        NoRender noRender = NoRender.getInstance();
        if (!noRender.isState() || !noRender.getNoF5().isValue()) {
            Notifications.getInstance().addNotification("Enable NoRender for F5 to work properly!", 4500);
        }
    }

    @Override
    public void deactivate() {
        if (mc.options != null && mc.options.getFov() != null) {
            float baseFov = mc.options.getFov().getValue().floatValue();
            fov = baseFov;
            smoothFov = baseFov;
        }
    }

    @EventHandler
    public void onKey(KeyEvent e) {
        if (zoomSetting.getKey() != -1 && e.isKeyDown(zoomSetting.getKey())) {
            fov = Math.min(lastChangedFov, (float) mc.options.getFov().getValue() - 20.0f);
        }
        if (zoomSetting.getKey() != -1 && e.isKeyReleased(zoomSetting.getKey(), true)) {
            lastChangedFov = fov;
            fov = (float) mc.options.getFov().getValue();
        }

        if (disableFrontView.isValue() && e.isKeyDown(KeyBindUtil.getBoundKey(mc.options.togglePerspectiveKey).getCode())) {
            e.cancel();

            Perspective current = mc.options.getPerspective();

            if (current == Perspective.FIRST_PERSON) {
                mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            } else {
                mc.options.setPerspective(Perspective.FIRST_PERSON);
            }
        }
    }

    @EventHandler
    public void onHotBarScroll(HotBarScrollEvent e) {
        if (PlayerInteractionHelper.isKey(zoomSetting)) {
            fov = MathHelper.clamp(fov - (float) e.getVertical() * 10.0f, 10.0f, (float) mc.options.getFov().getValue());
            e.cancel();
        }
    }

    @EventHandler
    public void onFov(FovEvent e) {
        if (mc.options == null || mc.options.getFov() == null) return;
        boolean zooming = PlayerInteractionHelper.isKey(zoomSetting);
        float baseFov = mc.options.getFov().getValue().floatValue();

        if (zooming) {
            smoothFov = MathUtils.interpolateSmooth(1.6, smoothFov, fov);
            e.setFov(MathHelper.clamp(smoothFov, 10.0f, baseFov));
            e.cancel();
        } else {
            fov = baseFov;
            if (Math.abs(smoothFov - baseFov) > 0.5f) {
                smoothFov = MathUtils.interpolateSmooth(1.6, smoothFov, baseFov);
                e.setFov(MathHelper.clamp(smoothFov, 10.0f, baseFov));
                e.cancel();
            } else {
                smoothFov = baseFov;
            }
        }
    }

    @EventHandler
    public void onCamera(CameraEvent e) {
        e.setYOffset(yOffset.getValue());
        e.setCameraClip(cameraClip.isValue());
        e.setDistance(distanceSetting.getValue());
        e.cancel();
    }
}