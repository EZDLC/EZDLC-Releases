package ezdlc.util.render;

import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.entity.state.EntityRenderState;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public final class SmokeGlowRenderTracker {
    private static final Set<EntityRenderState> SMOKE_STATES = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<OrderedRenderCommandQueueImpl.ItemCommand> SMOKE_COMMANDS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final ThreadLocal<Boolean> SUBMITTING_SMOKE = ThreadLocal.withInitial(() -> false);

    private SmokeGlowRenderTracker() {
    }

    public static void markState(EntityRenderState state) {
        if (state != null) {
            SMOKE_STATES.add(state);
        }
    }

    public static boolean removeState(EntityRenderState state) {
        return state != null && SMOKE_STATES.remove(state);
    }

    public static void beginSubmit() {
        SUBMITTING_SMOKE.set(true);
    }

    public static void endSubmit() {
        SUBMITTING_SMOKE.set(false);
    }

    public static boolean isSubmitting() {
        return Boolean.TRUE.equals(SUBMITTING_SMOKE.get());
    }

    public static void markCommand(OrderedRenderCommandQueueImpl.ItemCommand command) {
        if (command != null) {
            SMOKE_COMMANDS.add(command);
        }
    }

    public static boolean removeCommand(OrderedRenderCommandQueueImpl.ItemCommand command) {
        return command != null && SMOKE_COMMANDS.remove(command);
    }

    public static void clear() {
        SMOKE_COMMANDS.clear();
        SMOKE_STATES.clear();
        SUBMITTING_SMOKE.set(false);
    }
}
