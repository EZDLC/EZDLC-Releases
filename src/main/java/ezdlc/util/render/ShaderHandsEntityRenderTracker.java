package ezdlc.util.render;

import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

public final class ShaderHandsEntityRenderTracker {
    public record ItemCommandInfo(@Nullable Entity entity) {
    }

    private static final Map<EntityRenderState, Entity> STATE_ENTITIES = new IdentityHashMap<>();
    private static Entity currentItemDisplayEntity;
    private static final Map<Object, Entity> ITEM_COMMANDS = new IdentityHashMap<>();

    private ShaderHandsEntityRenderTracker() {
    }

    public static void link(EntityRenderState state, Entity entity) {
        if (state != null && entity != null) {
            STATE_ENTITIES.put(state, entity);
        }
    }

    public static Entity get(EntityRenderState state) {
        return state != null ? STATE_ENTITIES.get(state) : null;
    }

    public static Entity remove(EntityRenderState state) {
        return state != null ? STATE_ENTITIES.remove(state) : null;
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

    public static void markItemCommand(Object command) {
        if (command != null && currentItemDisplayEntity != null) {
            ITEM_COMMANDS.put(command, currentItemDisplayEntity);
        }
    }

    public static @Nullable Entity removeEntityForCommand(Object command) {
        return command != null ? ITEM_COMMANDS.remove(command) : null;
    }

    public static @Nullable ItemCommandInfo removeItemCommandInfo(Object command) {
        Entity entity = removeEntityForCommand(command);
        return entity != null ? new ItemCommandInfo(entity) : null;
    }

    public static void clear() {
        ITEM_COMMANDS.clear();
        STATE_ENTITIES.clear();
        currentItemDisplayEntity = null;
    }
}
