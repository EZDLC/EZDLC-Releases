package ezdlc.util.render;

import ezdlc.countermine.model.ModelUtil;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.IMinecraft;
import ezdlc.countermine.core.CMData;
import lombok.Getter;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HandsPartDetector implements IMinecraft {

    @Getter
    public enum HandsPart {
        ARMS("Arms"),
        GLOVES("Gloves"),
        GUN("Gun");

        private final String displayName;

        HandsPart(String displayName) {
            this.displayName = displayName;
        }
    }

    private static final Map<UUID, HandsPart> ENTITY_PART_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, HandsPart> MODEL_PART_CACHE = new ConcurrentHashMap<>();

    private HandsPartDetector() {
    }

    public static HandsPart detect(@Nullable Entity entity) {
        if (!(entity instanceof DisplayEntity.ItemDisplayEntity itemDisplay)) {
            return HandsPart.GUN;
        }

        UUID uuid = itemDisplay.getUuid();
        HandsPart cachedPart = ENTITY_PART_CACHE.get(uuid);
        if (cachedPart != null) {
            return cachedPart;
        }

        ItemStack stack = itemDisplay.getItemStack();
        if (stack == null || stack.isEmpty()) {
            DisplayEntity.ItemDisplayEntity.Data data = itemDisplay.getData();
            if (data != null) {
                stack = data.itemStack();
            }
        }
        if (stack == null || stack.isEmpty()) {
            return HandsPart.GUN;
        }

        String modelId = null;
        if (mc.player != null) {
            modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
        }
        if (modelId == null) {
            var comp = stack.get(DataComponentTypes.ITEM_MODEL);
            if (comp != null) {
                modelId = comp.toString();
            }
        }

        if (modelId == null || modelId.isEmpty()) {
            return HandsPart.GUN;
        }

        HandsPart part = MODEL_PART_CACHE.get(modelId);
        if (part == null) {
            String modelJson = ModelUtil.findHashedModel(modelId);
            if (modelJson == null) {
                modelJson = ModelUtil.findParentModelJson(modelId);
            }
            part = resolveTargetPart(modelJson, modelId);
            MODEL_PART_CACHE.put(modelId, part);
        }

        cacheEntityPart(uuid, part);
        return part;
    }

    private static void cacheEntityPart(UUID uuid, HandsPart part) {
        if (ENTITY_PART_CACHE.size() > 1024) {
            ENTITY_PART_CACHE.clear();
        }
        ENTITY_PART_CACHE.put(uuid, part);
    }

    private static HandsPart resolveTargetPart(@Nullable String modelJson, @NotNull String modelId) {
        if (modelJson != null) {
            String lower = modelJson.toLowerCase(Locale.ROOT);
            if (lower.contains("glove")) {
                return HandsPart.GLOVES;
            }
            if (lower.contains("arm")) {
                return HandsPart.ARMS;
            }

            String parentJson = resolveParentJson(modelJson);
            if (parentJson != null) {
                String parentLower = parentJson.toLowerCase(Locale.ROOT);
                if (parentLower.contains("glove")) {
                    return HandsPart.GLOVES;
                }
                if (parentLower.contains("arm")) {
                    return HandsPart.ARMS;
                }
            }
        }

        String idLower = modelId.toLowerCase(Locale.ROOT);
        if (idLower.contains("glove")) {
            return HandsPart.GLOVES;
        }
        if (idLower.contains("arm")) {
            return HandsPart.ARMS;
        }

        return HandsPart.GUN;
    }

    private static @Nullable String resolveParentJson(String modelJson) {
        if (modelJson == null || !modelJson.contains("\"parent\"")) return null;
        try {
            JsonObject obj = JsonParser.parseString(modelJson).getAsJsonObject();
            JsonElement parentEl = obj.get("parent");
            if (parentEl == null || parentEl.isJsonNull()) return null;
            return ModelUtil.findParentModelJson(parentEl.getAsString());
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void clearEntityCache() {
        ENTITY_PART_CACHE.clear();
    }

    public static void clearAll() {
        ENTITY_PART_CACHE.clear();
        MODEL_PART_CACHE.clear();
    }
}
