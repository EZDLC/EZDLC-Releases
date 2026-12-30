package ezdlc.util.render;

import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;

import java.util.IdentityHashMap;
import java.util.Map;

public final class ViewModelEntityRenderTracker {
    private static final Map<EntityRenderState, Entity> STATE_ENTITIES = new IdentityHashMap<>();

    private ViewModelEntityRenderTracker() {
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

    public static void clear() {
        STATE_ENTITIES.clear();
    }
}
