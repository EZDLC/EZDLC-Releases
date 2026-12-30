package ezdlc.util.move;

import ezdlc.IMinecraft;
import lombok.experimental.UtilityClass;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

@UtilityClass
public class KeyBindUtil implements IMinecraft {

    public InputUtil.Key getBoundKey(KeyBinding bind) {
        return KeyBindingHelper.getBoundKeyOf(bind);
    }

    public boolean isPressed(int keyCode, int type) {
        if (mc.getWindow() == null) return false;
        long handle = mc.getWindow().getHandle();
        if (handle == 0L) return false;
        if (type == 0) {
            if (keyCode < 0) return false;
            return org.lwjgl.glfw.GLFW.glfwGetMouseButton(handle, keyCode) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN || keyCode <= 0) return false;
        return org.lwjgl.glfw.GLFW.glfwGetKey(handle, keyCode) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    public boolean isPressed(int keyCode) {
        return isPressed(keyCode, 1);
    }

    public boolean isPressed(ezdlc.modules.module.setting.implement.BindSetting bind) {
        if (bind == null) return false;
        return isPressed(bind.getKey(), bind.getType());
    }

    public void setInputPressed(KeyBinding bind) {
        if (bind == null || mc.getWindow() == null) return;
        long handle = mc.getWindow().getHandle();
        if (handle == 0L) return;
        updateKey(bind, handle);
    }

    public void updateMovementKeys() {
        if (mc.options == null || mc.getWindow() == null) return;
        long handle = mc.getWindow().getHandle();
        if (handle == 0L) return;

        updateKey(mc.options.forwardKey, handle);
        updateKey(mc.options.backKey, handle);
        updateKey(mc.options.leftKey, handle);
        updateKey(mc.options.rightKey, handle);
        updateKey(mc.options.jumpKey, handle);
        updateKey(mc.options.sneakKey, handle);
        updateKey(mc.options.sprintKey, handle);
    }

    public void resetMovementKeys() {
        if (mc.options == null) return;
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
    }

    public void updateAllKeyStates() {
        if (mc.options == null || mc.getWindow() == null) return;
        long handle = mc.getWindow().getHandle();
        if (handle == 0L) return;

        updateMovementKeys();

        if (mc.options.allKeys != null) {
            for (KeyBinding key : mc.options.allKeys) {
                if (key != null) {
                    updateKey(key, handle);
                }
            }
        }
    }

    public void updateKey(KeyBinding key, long handle) {
        try {
            InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(key);
            if (bound == null) return;
            if (bound.getCategory() == InputUtil.Type.KEYSYM) {
                int code = bound.getCode();
                if (code != org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN && code > 0) {
                    key.setPressed(org.lwjgl.glfw.GLFW.glfwGetKey(handle, code) == org.lwjgl.glfw.GLFW.GLFW_PRESS);
                }
            } else if (bound.getCategory() == InputUtil.Type.MOUSE) {
                int code = bound.getCode();
                if (code >= 0) {
                    key.setPressed(org.lwjgl.glfw.GLFW.glfwGetMouseButton(handle, code) == org.lwjgl.glfw.GLFW.GLFW_PRESS);
                }
            } else if (bound.getCategory() == InputUtil.Type.SCANCODE) {
                int code = bound.getCode();
                if (code > 0) {
                    key.setPressed(InputUtil.isKeyPressed(mc.getWindow(), code));
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
