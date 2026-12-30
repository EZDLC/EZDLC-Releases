package ezdlc.countermine.model;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.mixin.ItemRenderStateAccessor;
import ezdlc.mixin.LayerRenderStateAccessor;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.minecraft.util.InvalidIdentifierException;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class ModelUtil implements IMinecraft {
    private static final Pattern PARENT_FIELD_PATTERN =
            Pattern.compile("\"parent\"\\s*:\\s*\"([^\"]+)\"");

    private ModelUtil() {
    }

    public static Box getVisualBBox(DisplayEntity.ItemDisplayEntity entity) {
        if (mc == null || mc.getItemModelManager() == null || entity == null) return null;

        try {
            ItemStack stack = entity.getItemStack();
            if (stack == null || stack.isEmpty()) return null;

            var data = entity.getData();
            ItemDisplayContext mode = data != null ? data.itemTransform() : ItemDisplayContext.NONE;

            ItemRenderState renderState = new ItemRenderState();
            mc.getItemModelManager().updateForNonLivingEntity(renderState, stack, mode, entity);

            MatrixStack matrices = new MatrixStack();
            matrices.push();

            Vec3d min = new Vec3d(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE);
            Vec3d max = new Vec3d(-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE);

            int layerCount = ((ItemRenderStateAccessor) renderState).getLayerCount();
            if (layerCount <= 0) {
                matrices.pop();
                return null;
            }

            ItemRenderState.LayerRenderState[] layers = ((ItemRenderStateAccessor) renderState).getLayers();
            if (layers == null) {
                matrices.pop();
                return null;
            }

            boolean hasQuads = false;

            for (int i = 0; i < layerCount; i++) {
                ItemRenderState.LayerRenderState layer = layers[i];
                if (layer == null) continue;

                Matrix4f matrix = matrices.peek().getPositionMatrix();

                for (BakedQuad quad : ((LayerRenderStateAccessor) layer).getQuads()) {
                    if (quad == null) continue;

                    for (int v = 0; v < 4; v++) {
                        Vector3fc pos = quad.getPosition(v);
                        if (pos == null) continue;

                        hasQuads = true;

                        Vector4f vec = new Vector4f(pos.x(), pos.y(), pos.z(), 1.0F);
                        vec.mul(matrix);

                        min = new Vec3d(
                                Math.min(min.x, vec.x()),
                                Math.min(min.y, vec.y()),
                                Math.min(min.z, vec.z())
                        );
                        max = new Vec3d(
                                Math.max(max.x, vec.x()),
                                Math.max(max.y, vec.y()),
                                Math.max(max.z, vec.z())
                        );
                    }
                }
            }

            matrices.pop();

            if (!hasQuads) return null;

            return new Box(min, max);
        } catch (Exception e) {
            return null;
        }
    }

    public static String findHashedModel(String hashedId) {
        if (Initialization.getInstance().getManager().getServerManager().isCherryPizza()) {
            try {
                var resourceManager = mc.getResourceManager();
                String clean = stripItemPrefixAndExt(hashedId.replace("minecraft:", ""));
                var modelPath = Identifier.of("minecraft", "models/item/" + clean + ".json");
                var resource = resourceManager.getResource(modelPath);
                if (resource.isPresent()) {
                    try (var reader = resource.get().getReader()) {
                        return reader.lines().collect(Collectors.joining("\n"));
                    }
                }
            } catch (Exception ignored) {
            }
        } else {
            try {
                var resourceManager = mc.getResourceManager();
                String clean = stripItemPrefixAndExt(hashedId.replace("minecraft:", "").replace("bcs:", ""));
                var modelPath = Identifier.of("bcs", "models/item/" + clean + ".json");
                var resource = resourceManager.getResource(modelPath);
                if (resource.isPresent()) {
                    try (var reader = resource.get().getReader()) {
                        return reader.lines().collect(Collectors.joining("\n"));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public static @Nullable String findResolvedModelJson(String hashedId) {
        if (hashedId == null || hashedId.isEmpty()) return null;

        String baseJson = findHashedModel(hashedId);
        if (baseJson == null) {
            baseJson = findParentModelJson(hashedId);
        }
        if (baseJson == null) return null;
        if (!baseJson.contains("\"parent\"")) return baseJson;

        StringBuilder combined = new StringBuilder(baseJson);
        Set<String> visited = new HashSet<>();
        visited.add(hashedId);
        String current = baseJson;

        for (int depth = 0; depth < 6; depth++) {
            Matcher matcher = PARENT_FIELD_PATTERN.matcher(current);
            if (!matcher.find()) break;
            String parentId = matcher.group(1);
            if (parentId == null || parentId.isEmpty() || !visited.add(parentId)) break;

            String parentJson = findParentModelJson(parentId);
            if (parentJson == null) break;

            combined.append('\n').append(parentJson);
            current = parentJson;
        }

        return combined.toString();
    }

    public static @Nullable String getModelIdFromNbt(ItemStack itemStack, RegistryWrapper.WrapperLookup registryManager) {
        if (Initialization.getInstance().getManager().getServerManager().isBigCraft()) {
            var modelComponent = itemStack.get(DataComponentTypes.CUSTOM_MODEL_DATA);
            if (modelComponent != null) {
                String customModel = modelComponent.getString(0);
                if (customModel != null) return customModel;
            }
        }

        var modelComponent = itemStack.get(DataComponentTypes.ITEM_MODEL);

        if (modelComponent != null) {
            var codec = DataComponentTypes.ITEM_MODEL.getCodec();
            if (codec != null) {
                var result = codec.encodeStart(registryManager.getOps(NbtOps.INSTANCE), modelComponent);
                if (result.result().isPresent()) {
                    var nbt = result.result().get();
                    if (nbt instanceof NbtCompound compound && compound.contains("model")) {
                        var opt = compound.getString("model");
                        if (opt.isPresent()) return opt.get();
                    }
                }
            }
            return modelComponent.toString();
        }

        return null;
    }

    public static @Nullable String findModelJsonByIdentifier(Identifier id) {
        try {
            var resource = mc.getResourceManager().getResource(id);
            if (resource.isPresent()) {
                try (var reader = resource.get().getReader()) {
                    return reader.lines().collect(Collectors.joining("\n"));
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static @Nullable String findParentModelJson(@NotNull String parentId) {
        if (parentId.contains("builtin")) return null;

        if (Initialization.getInstance().getManager().getServerManager().isCherryPizza()) {
            try {
                String clean = parentId.replace("minecraft:", "");
                String path = clean.startsWith("models/") ? clean : (clean.startsWith("item/") ? "models/" + clean : "models/item/" + clean);
                if (!path.endsWith(".json")) {
                    path += ".json";
                }

                var id = Identifier.of("minecraft", path);
                return findModelJsonByIdentifier(id);
            } catch (InvalidIdentifierException e) {
                if (shouldIgnoreInvalidIdentifiers()) {
                    return null;
                }
                throw e;
            }
        } else {
            try {
                String clean = stripItemPrefixAndExt(parentId.replace("minecraft:", "").replace("bcs:", ""));
                var modelPath = Identifier.of("bcs", "models/item/" + clean + ".json");
                return findModelJsonByIdentifier(modelPath);
            } catch (InvalidIdentifierException e) {
                if (shouldIgnoreInvalidIdentifiers()) {
                    return null;
                }
                throw e;
            }
        }
    }

    private static String stripItemPrefixAndExt(String value) {
        String clean = value;
        if (clean.startsWith("models/item/")) {
            clean = clean.substring(12);
        } else if (clean.startsWith("item/")) {
            clean = clean.substring(5);
        }
        if (clean.endsWith(".json")) {
            clean = clean.substring(0, clean.length() - 5);
        }
        return clean;
    }

    private static boolean shouldIgnoreInvalidIdentifiers() {
        return Initialization.getInstance() != null
                && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getServerManager() != null
                && Initialization.getInstance().getManager().getServerManager().getActiveServer().ignoreInvalidIdentifiers();
    }
}
