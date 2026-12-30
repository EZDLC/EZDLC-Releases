package ezdlc.util.render;

import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

public final class ChamsEntityRenderTracker {
    public record ItemCommandInfo(@Nullable Entity entity, @Nullable ChamsData chamsData) {
    }

    private static final Map<EntityRenderState, Entity> STATE_ENTITIES = new IdentityHashMap<>();
    private static Entity currentItemDisplayEntity;
    private static final Map<Object, ItemCommandInfo> ITEM_COMMANDS = new IdentityHashMap<>();

    private ChamsEntityRenderTracker() {
    }

    public static void link(EntityRenderState state, Entity entity) {
        if (state != null && entity != null) {
            STATE_ENTITIES.put(state, entity);
        }
    }

    public static Entity get(EntityRenderState state) {
        return STATE_ENTITIES.get(state);
    }

    public static Entity remove(EntityRenderState state) {
        return STATE_ENTITIES.remove(state);
    }

    public static void beginItemDisplayRender(Entity entity) {
        currentItemDisplayEntity = entity;
    }

    public static void endItemDisplayRender() {
        currentItemDisplayEntity = null;
    }

    public static Entity getCurrentItemDisplayEntity() {
        return currentItemDisplayEntity;
    }

    public static void markItemCommand(Object command, Entity entity, ChamsData data) {
        if (command != null) {
            ITEM_COMMANDS.put(command, new ItemCommandInfo(entity, data));
        }
    }

    public static void markItemCommand(Object command) {
        if (command != null) {
            ITEM_COMMANDS.put(command, new ItemCommandInfo(currentItemDisplayEntity, null));
        }
    }

    public static @Nullable ItemCommandInfo removeItemCommandInfo(Object command) {
        return ITEM_COMMANDS.remove(command);
    }

    public static void clear() {
        ITEM_COMMANDS.clear();
        STATE_ENTITIES.clear();
        currentItemDisplayEntity = null;
    }
}
