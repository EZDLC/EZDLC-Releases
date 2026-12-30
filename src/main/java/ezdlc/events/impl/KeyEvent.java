package ezdlc.events.impl;

import ezdlc.events.api.events.callables.EventCancellable;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import ezdlc.IMinecraft;
import ezdlc.events.api.events.Event;

import java.util.Objects;

public final class KeyEvent extends EventCancellable implements IMinecraft {
    private final Screen screen;
    private final InputUtil.Type type;
    private final int key;
    private final int action;

    public KeyEvent(Screen screen, InputUtil.Type type, int key, int action) {
        this.screen = screen;
        this.type = type;
        this.key = key;
        this.action = action;
    }

    public boolean isKeyDown(int key) {
        return isKeyDown(key, mc.currentScreen == null);
    }

    public boolean isKeyDown(int key, boolean screen) {
        return this.key == key && action == 1 && screen;
    }

    public boolean isKeyReleased(int key) {
        return isKeyReleased(key, mc.currentScreen == null);
    }

    public boolean isKeyReleased(int key, boolean screen) {
        return this.key == key && action == 0 && screen;
    }

    public Screen screen() {
        return screen;
    }

    public InputUtil.Type type() {
        return type;
    }

    public int key() {
        return key;
    }

    public int action() {
        return action;
    }
}
