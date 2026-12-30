package ezdlc.countermine.model;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.server.CMServer;
import ezdlc.mixin.DisplayEntityAccessor;
import ezdlc.mixin.ItemRenderStateAccessor;
import ezdlc.mixin.LayerRenderStateAccessor;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ModelHitboxCalculator implements IMinecraft {

    public record ModelLayerInfo(Transformation transform, Box localBox) {
    }

    public record DebugLayerInfo(Transformation transform, Box localBox, int quadCount, boolean is2D) {
    }

    public record DebugModelData(List<DebugLayerInfo> layers, int jsonElements) {
    }

    public record DebugLayerHitbox(ModelHitbox hitbox, int quadCount, boolean is2D) {
    }

    public record DisplayDebugInfo(List<DebugLayerHitbox> hitboxes, int layerCount, int totalQuads, int jsonElements, Vector3f scale) {
    }

    private static final Pattern ELEMENT_PATTERN = Pattern.compile(
            "\"from\"\\s*:\\s*\\[\\s*([0-9.-]+)\\s*,\\s*([0-9.-]+)\\s*,\\s*([0-9.-]+)\\s*\\]\\s*,\\s*\"to\"\\s*:\\s*\\[\\s*([0-9.-]+)\\s*,\\s*([0-9.-]+)\\s*,\\s*([0-9.-]+)\\s*\\]"
    );

    private static final Map<String, List<ModelLayerInfo>> LAYER_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, DebugModelData> FULL_LAYER_CACHE = new ConcurrentHashMap<>();
    private static final int MAX_CACHE_ENTRIES = 256;
    private static final int MAX_FULL_CACHE_ENTRIES = 1024;
    private static final double MIN_2D_THICKNESS = 0.005;

    public static List<ModelHitbox> calculateHitboxes(CMPlayer target, Set<String> enabledPoints) {
        return calculateHitboxes(target, enabledPoints, true);
    }

    public static List<ModelHitbox> calculateHitboxes(CMPlayer target, Set<String> enabledPoints, boolean lerped) {
        List<ModelHitbox> result = new ArrayList<>();
        if (target == null || enabledPoints == null || enabledPoints.isEmpty() || mc.world == null) {
            return result;
        }

        CMData cmData = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                ? Initialization.getInstance().getManager().getCmData()
                : null;

        List<DisplayEntity.ItemDisplayEntity> partsList = new ArrayList<>();
        if (target.getItemDisplay() != null) {
            partsList.add(target.getItemDisplay());
        }

        if (cmData != null) {
            List<DisplayEntity.ItemDisplayEntity> trackedParts = cmData.getPlayerTracker().getPlayerParts().get(target.getUuid());
            if (trackedParts != null) {
                for (DisplayEntity.ItemDisplayEntity display : trackedParts) {
                    if (display != null && !partsList.contains(display)) {
                        partsList.add(display);
                    }
                }
            }
        }

        if (partsList.size() <= 1 && cmData != null) {
            Vec3d center = (lerped && target.getLerpedPos() != null) ? target.getLerpedPos() : target.getPos();
            if (center != null) {
                Box searchBox = new Box(
                        center.x - 2.0, center.y - 2.0, center.z - 2.0,
                        center.x + 2.0, center.y + 2.0, center.z + 2.0
                );
                List<DisplayEntity.ItemDisplayEntity> nearby = mc.world.getNonSpectatingEntities(DisplayEntity.ItemDisplayEntity.class, searchBox);
                for (DisplayEntity.ItemDisplayEntity display : nearby) {
                    if (display == null || partsList.contains(display)) continue;
                    UUID owner = cmData.getPlayerTracker().getPartOwners().get(display.getUuid());
                    if (target.getUuid().equals(owner)) {
                        partsList.add(display);
                    }
                }
            }
        }

        if (partsList.isEmpty()) {
            return result;
        }

        float tickDelta = (lerped && mc.getRenderTickCounter() != null)
                ? mc.getRenderTickCounter().getTickProgress(false)
                : 1.0f;

        DisplayEntity.ItemDisplayEntity rootDisplay = target.getItemDisplay();

        for (DisplayEntity.ItemDisplayEntity display : partsList) {
            if (display == null) continue;
            Vec3d partPos = resolvePartPos(display, lerped, tickDelta);
            List<ModelHitbox> displayHitboxes = buildHitboxesForDisplay(display, rootDisplay, partPos, cmData, lerped, tickDelta, enabledPoints);
            result.addAll(displayHitboxes);
        }

        return result;
    }

    public static List<ModelHitbox> calculateHitboxesForDisplay(DisplayEntity.ItemDisplayEntity display, boolean lerped) {
        if (display == null || mc.world == null) {
            return Collections.emptyList();
        }
        CMData cmData = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                ? Initialization.getInstance().getManager().getCmData()
                : null;
        float tickDelta = (lerped && mc.getRenderTickCounter() != null)
                ? mc.getRenderTickCounter().getTickProgress(false)
                : 1.0f;
        Vec3d partPos = resolvePartPos(display, lerped, tickDelta);
        return buildHitboxesForDisplay(display, null, partPos, cmData, lerped, tickDelta, null);
    }

    public static DisplayDebugInfo calculateDebugHitboxesForDisplay(DisplayEntity.ItemDisplayEntity display, boolean lerped) {
        if (display == null || mc.world == null) {
            return null;
        }
        ItemStack stack = resolveItemStack(display);
        if (stack == null || stack.isEmpty()) {
            return null;
        }

        CMData cmData = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                ? Initialization.getInstance().getManager().getCmData()
                : null;
        float tickDelta = (lerped && mc.getRenderTickCounter() != null)
                ? mc.getRenderTickCounter().getTickProgress(false)
                : 1.0f;

        Vec3d partPos = resolvePartPos(display, lerped, tickDelta);
        Quaternionf billboard = resolveBillboard(display, lerped, tickDelta);
        Matrix4f affineMatrix = resolveAffineMatrix(display, lerped, tickDelta);
        ItemDisplayContext displayContext = resolveDisplayContext(display);

        DebugModelData modelData = getFullModelLayers(display, stack, displayContext, cmData);
        if (modelData.layers().isEmpty()) {
            return null;
        }

        Vector3f scale = affineMatrix.getScale(new Vector3f());
        List<DebugLayerHitbox> hitboxes = new ArrayList<>(modelData.layers().size());
        int totalQuads = 0;

        for (DebugLayerInfo layer : modelData.layers()) {
            if (layer.localBox() == null) continue;
            totalQuads += layer.quadCount();

            MatrixStack ms = new MatrixStack();
            ms.multiply(billboard);
            ms.multiplyPositionMatrix(affineMatrix);
            ms.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.PI));
            if (layer.transform() != null) {
                layer.transform().apply(displayContext.isLeftHand(), ms.peek());
            }

            Matrix4f localMatrix = new Matrix4f(ms.peek().getPositionMatrix());
            ModelHitbox hitbox = new ModelHitbox("Display", layer.localBox(), localMatrix, partPos, null);
            hitboxes.add(new DebugLayerHitbox(hitbox, layer.quadCount(), layer.is2D()));
        }

        if (hitboxes.isEmpty()) {
            return null;
        }

        return new DisplayDebugInfo(hitboxes, modelData.layers().size(), totalQuads, modelData.jsonElements(), scale);
    }

    private static ItemStack resolveItemStack(DisplayEntity.ItemDisplayEntity display) {
        ItemStack stack = display.getItemStack();
        if (stack == null || stack.isEmpty()) {
            if (display.getData() != null && display.getData().itemStack() != null) {
                stack = display.getData().itemStack();
            }
        }
        return stack;
    }

    private static ItemDisplayContext resolveDisplayContext(DisplayEntity.ItemDisplayEntity display) {
        if (display.getData() != null && display.getData().itemTransform() != null) {
            return display.getData().itemTransform();
        }
        return ItemDisplayContext.NONE;
    }

    private static Quaternionf resolveBillboard(DisplayEntity.ItemDisplayEntity display, boolean lerped, float tickDelta) {
        float yaw = (lerped && display.lastYaw != 0.0f && Math.abs(display.getYaw() - display.lastYaw) < 180.0f)
                ? MathHelper.lerp(tickDelta, display.lastYaw, display.getYaw())
                : display.getYaw();
        float pitch = (lerped && display.lastPitch != 0.0f && Math.abs(display.getPitch() - display.lastPitch) < 90.0f)
                ? MathHelper.lerp(tickDelta, display.lastPitch, display.getPitch())
                : display.getPitch();

        DisplayEntity.BillboardMode billboardMode = DisplayEntity.BillboardMode.FIXED;
        DisplayEntity.RenderState rs = display.getRenderState();
        if (rs != null && rs.billboardConstraints() != null) {
            billboardMode = rs.billboardConstraints();
        }

        Quaternionf billboard = new Quaternionf();
        if (billboardMode == DisplayEntity.BillboardMode.FIXED) {
            billboard.rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(pitch), 0.0f);
        } else if (billboardMode == DisplayEntity.BillboardMode.HORIZONTAL) {
            float camPitch = mc.gameRenderer != null && mc.gameRenderer.getCamera() != null
                    ? mc.gameRenderer.getCamera().getPitch()
                    : 0.0f;
            billboard.rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(-camPitch), 0.0f);
        } else if (billboardMode == DisplayEntity.BillboardMode.VERTICAL) {
            float camYaw = mc.gameRenderer != null && mc.gameRenderer.getCamera() != null
                    ? mc.gameRenderer.getCamera().getYaw()
                    : 0.0f;
            billboard.rotationYXZ((float) Math.toRadians(-(camYaw - 180.0f)), (float) Math.toRadians(pitch), 0.0f);
        } else if (billboardMode == DisplayEntity.BillboardMode.CENTER) {
            float camYaw = mc.gameRenderer != null && mc.gameRenderer.getCamera() != null
                    ? mc.gameRenderer.getCamera().getYaw()
                    : 0.0f;
            float camPitch = mc.gameRenderer != null && mc.gameRenderer.getCamera() != null
                    ? mc.gameRenderer.getCamera().getPitch()
                    : 0.0f;
            billboard.rotationYXZ((float) Math.toRadians(-(camYaw - 180.0f)), (float) Math.toRadians(-camPitch), 0.0f);
        }
        return billboard;
    }

    private static Matrix4f resolveAffineMatrix(DisplayEntity.ItemDisplayEntity display, boolean lerped, float tickDelta) {
        DisplayEntity.RenderState rs = display.getRenderState();
        if (lerped && rs != null && rs.transformation() != null) {
            AffineTransformation interp = rs.transformation().interpolate(display.getLerpProgress(tickDelta));
            if (interp != null) {
                return new Matrix4f(interp.getMatrix());
            }
        }
        AffineTransformation transform = ((DisplayEntityAccessor) display).invokeGetTransformation(display.getDataTracker());
        return transform != null ? new Matrix4f(transform.getMatrix()) : new Matrix4f();
    }

    private static Vec3d resolvePartPos(DisplayEntity.ItemDisplayEntity display, boolean lerped, float tickDelta) {
        return (lerped && display.lastX != 0.0 && Math.abs(display.getX() - display.lastX) < 16.0)
                ? display.getLerpedPos(tickDelta)
                : display.getEntityPos();
    }

    private static List<ModelHitbox> buildHitboxesForDisplay(
            DisplayEntity.ItemDisplayEntity display,
            DisplayEntity.ItemDisplayEntity rootDisplay,
            Vec3d partPos,
            CMData cmData,
            boolean lerped,
            float tickDelta,
            Set<String> enabledPoints
    ) {
        List<ModelHitbox> result = new ArrayList<>();

        Quaternionf billboard = resolveBillboard(display, lerped, tickDelta);
        Matrix4f affineMatrix = resolveAffineMatrix(display, lerped, tickDelta);
        ItemStack stack = resolveItemStack(display);
        ItemDisplayContext displayContext = resolveDisplayContext(display);

        String partPattern = null;
        if (cmData != null && cmData.getPlayerTracker() != null) {
            partPattern = cmData.getPlayerTracker().getPartPattern(display.getUuid());
        }
        if (partPattern == null) {
            partPattern = findPatternForDisplay(display, rootDisplay, cmData);
        }

        CMServer server = cmData != null && cmData.getServerManager() != null ? cmData.getServerManager().getActiveServer() : null;
        if (server == null && Initialization.getInstance() != null && Initialization.getInstance().getManager() != null && Initialization.getInstance().getManager().getServerManager() != null) {
            server = Initialization.getInstance().getManager().getServerManager().getActiveServer();
        }

        String resolvedType = null;
        if (server != null && partPattern != null) {
            resolvedType = server.getPartTypeByPattern(partPattern);
        }
        if (resolvedType == null && partPattern != null) {
            resolvedType = ModelHitbox.resolveType(partPattern);
        }
        if (resolvedType == null) {
            resolvedType = display == rootDisplay ? "Head" : "Body";
        }

        if (enabledPoints != null && !enabledPoints.contains(resolvedType)) {
            return result;
        }

        List<ModelLayerInfo> layers = getModelLayers(display, stack, displayContext, cmData);
        for (ModelLayerInfo layer : layers) {
            if (layer.localBox() == null) continue;

            MatrixStack ms = new MatrixStack();
            ms.multiply(billboard);
            ms.multiplyPositionMatrix(affineMatrix);
            ms.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.PI));
            if (layer.transform() != null) {
                layer.transform().apply(displayContext.isLeftHand(), ms.peek());
            }

            Matrix4f localMatrix = new Matrix4f(ms.peek().getPositionMatrix());
            result.add(new ModelHitbox(resolvedType, layer.localBox(), localMatrix, partPos, partPattern));
        }

        return result;
    }

    private static String findPatternForDisplay(DisplayEntity.ItemDisplayEntity display, DisplayEntity.ItemDisplayEntity rootDisplay, CMData cmData) {
        if (display == null) return null;
        ItemStack stack = display.getItemStack();
        if (stack == null || stack.isEmpty()) {
            if (display.getData() != null && display.getData().itemStack() != null) {
                stack = display.getData().itemStack();
            }
        }
        if (stack == null || stack.isEmpty() || mc.player == null) return null;
        String modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
        if (modelId == null) return null;

        String modelJson = null;
        if (cmData != null) modelJson = cmData.getPlayerTracker().getModelFromCache(modelId);
        if (modelJson == null) modelJson = ModelUtil.findResolvedModelJson(modelId);
        if (modelJson == null) return null;

        CMServer server = cmData != null
                ? cmData.getServerManager().getActiveServer()
                : null;

        if (server == null && Initialization.getInstance() != null && Initialization.getInstance().getManager() != null && Initialization.getInstance().getManager().getServerManager() != null) {
            server = Initialization.getInstance().getManager().getServerManager().getActiveServer();
        }
        if (server != null) {
            if (display == rootDisplay) {
                String head = server.getHeadPattern();
                if (head != null && modelJson.contains(head)) return head;
            }
            return server.getMatchedPattern(modelJson);
        }
        return null;
    }

    private static DebugModelData getFullModelLayers(DisplayEntity.ItemDisplayEntity display, ItemStack stack, ItemDisplayContext displayContext, CMData cmData) {
        String modelId = null;
        if (stack != null && !stack.isEmpty() && mc.player != null) {
            modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
        }

        String cacheKey = modelId != null
                ? modelId + "_" + displayContext.name()
                : "item_" + Item.getRawId(stack.getItem()) + "_" + stack.getComponents().hashCode() + "_" + displayContext.name();

        DebugModelData cached = FULL_LAYER_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        DebugModelData data = extractFullModelLayers(display, stack, displayContext, modelId, cmData);
        if (FULL_LAYER_CACHE.size() >= MAX_FULL_CACHE_ENTRIES) {
            FULL_LAYER_CACHE.clear();
        }
        FULL_LAYER_CACHE.put(cacheKey, data);
        return data;
    }

    private static DebugModelData extractFullModelLayers(DisplayEntity.ItemDisplayEntity display, ItemStack stack, ItemDisplayContext displayContext, String modelId, CMData cmData) {
        List<DebugLayerInfo> result = new ArrayList<>();
        if (stack == null || stack.isEmpty()) {
            return new DebugModelData(Collections.emptyList(), 0);
        }

        String modelJson = null;
        if (modelId != null) {
            if (cmData != null && cmData.getPlayerTracker() != null) {
                modelJson = cmData.getPlayerTracker().getModelFromCache(modelId);
            }
            if (modelJson == null) {
                modelJson = ModelUtil.findResolvedModelJson(modelId);
            }
        }

        int jsonElements = countJsonElements(modelJson);

        if (mc.getItemModelManager() != null) {
            try {
                ItemRenderState itemRenderState = new ItemRenderState();
                mc.getItemModelManager().updateForNonLivingEntity(itemRenderState, stack, displayContext, display);

                ItemRenderStateAccessor accessor = (ItemRenderStateAccessor) itemRenderState;
                int layerCount = accessor.getLayerCount();
                ItemRenderState.LayerRenderState[] layers = accessor.getLayers();

                if (layers != null && layerCount > 0) {
                    for (int i = 0; i < layerCount; i++) {
                        ItemRenderState.LayerRenderState layer = layers[i];
                        if (layer == null) continue;

                        LayerRenderStateAccessor layerAccessor = (LayerRenderStateAccessor) layer;
                        List<BakedQuad> quads = layerAccessor.getQuads();
                        Transformation transform = layerAccessor.getTransform();

                        if (quads == null || quads.isEmpty()) continue;

                        Box fullBox = extractFullBoxFromQuads(quads);
                        if (fullBox != null) {
                            boolean is2D = isFlatBox(fullBox);
                            fullBox = ensureNonZeroThickness(fullBox);
                            result.add(new DebugLayerInfo(transform, fullBox, quads.size(), is2D));
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (result.isEmpty() && modelJson != null) {
            Box jsonBox = extractFullBoxFromModelJson(modelJson);
            if (jsonBox != null) {
                boolean is2D = isFlatBox(jsonBox);
                jsonBox = ensureNonZeroThickness(jsonBox);
                result.add(new DebugLayerInfo(null, jsonBox, 0, is2D));
            }
        }

        return new DebugModelData(result.isEmpty() ? Collections.emptyList() : result, jsonElements);
    }

    private static int countJsonElements(String modelJson) {
        if (modelJson == null || modelJson.isEmpty()) return 0;
        Matcher matcher = ELEMENT_PATTERN.matcher(modelJson);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static Box extractFullBoxFromQuads(List<BakedQuad> quads) {
        if (quads == null || quads.isEmpty()) return null;

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        boolean hasVert = false;

        for (BakedQuad quad : quads) {
            if (quad == null) continue;
            for (int v = 0; v < 4; v++) {
                Vector3fc p = quad.getPosition(v);
                if (p == null) continue;
                hasVert = true;
                if (p.x() < minX) minX = p.x();
                if (p.y() < minY) minY = p.y();
                if (p.z() < minZ) minZ = p.z();
                if (p.x() > maxX) maxX = p.x();
                if (p.y() > maxY) maxY = p.y();
                if (p.z() > maxZ) maxZ = p.z();
            }
        }

        if (!hasVert) return null;
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static Box extractFullBoxFromModelJson(String modelJson) {
        if (modelJson == null || modelJson.isEmpty()) return null;

        Matcher matcher = ELEMENT_PATTERN.matcher(modelJson);
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        boolean found = false;

        while (matcher.find()) {
            found = true;
            double x1 = Double.parseDouble(matcher.group(1));
            double y1 = Double.parseDouble(matcher.group(2));
            double z1 = Double.parseDouble(matcher.group(3));
            double x2 = Double.parseDouble(matcher.group(4));
            double y2 = Double.parseDouble(matcher.group(5));
            double z2 = Double.parseDouble(matcher.group(6));

            minX = Math.min(minX, Math.min(x1, x2));
            minY = Math.min(minY, Math.min(y1, y2));
            minZ = Math.min(minZ, Math.min(z1, z2));
            maxX = Math.max(maxX, Math.max(x1, x2));
            maxY = Math.max(maxY, Math.max(y1, y2));
            maxZ = Math.max(maxZ, Math.max(z1, z2));
        }

        if (!found) return null;
        return new Box(minX / 16.0, minY / 16.0, minZ / 16.0, maxX / 16.0, maxY / 16.0, maxZ / 16.0);
    }

    private static boolean isFlatBox(Box box) {
        return (box.maxX - box.minX) < 0.02 || (box.maxY - box.minY) < 0.02 || (box.maxZ - box.minZ) < 0.02;
    }

    private static Box ensureNonZeroThickness(Box box) {
        double minX = box.minX, maxX = box.maxX;
        double minY = box.minY, maxY = box.maxY;
        double minZ = box.minZ, maxZ = box.maxZ;
        double half = MIN_2D_THICKNESS * 0.5;
        if (maxX - minX < MIN_2D_THICKNESS) {
            double mid = (minX + maxX) * 0.5;
            minX = mid - half;
            maxX = mid + half;
        }
        if (maxY - minY < MIN_2D_THICKNESS) {
            double mid = (minY + maxY) * 0.5;
            minY = mid - half;
            maxY = mid + half;
        }
        if (maxZ - minZ < MIN_2D_THICKNESS) {
            double mid = (minZ + maxZ) * 0.5;
            minZ = mid - half;
            maxZ = mid + half;
        }
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static void clearCache() {
        LAYER_CACHE.clear();
        FULL_LAYER_CACHE.clear();
    }

    private static List<ModelLayerInfo> getModelLayers(DisplayEntity.ItemDisplayEntity display, ItemStack stack, ItemDisplayContext displayContext, CMData cmData) {
        String cacheKey = null;
        String modelId = null;
        if (stack != null && !stack.isEmpty() && mc.player != null) {
            modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
            if (modelId != null) {
                cacheKey = modelId + "_" + displayContext.name();
            }
        }

        if (cacheKey != null) {
            List<ModelLayerInfo> cached = LAYER_CACHE.get(cacheKey);
            if (cached != null) {
                return cached;
            }
        }

        List<ModelLayerInfo> layers = extractModelLayers(display, stack, displayContext, modelId, cmData);

        if (cacheKey != null && !layers.isEmpty()) {
            if (LAYER_CACHE.size() >= MAX_CACHE_ENTRIES) {
                LAYER_CACHE.clear();
            }
            LAYER_CACHE.put(cacheKey, layers);
        }

        return layers;
    }

    private static List<ModelLayerInfo> extractModelLayers(DisplayEntity.ItemDisplayEntity display, ItemStack stack, ItemDisplayContext displayContext, String modelId, CMData cmData) {
        List<ModelLayerInfo> result = new ArrayList<>();
        if (stack == null || stack.isEmpty()) {
            return result;
        }

        Box coreBox = null;
        if (modelId != null) {
            String modelJson = null;
            if (cmData != null && cmData.getPlayerTracker() != null) {
                modelJson = cmData.getPlayerTracker().getModelFromCache(modelId);
            }
            if (modelJson == null) {
                modelJson = ModelUtil.findResolvedModelJson(modelId);
            }
            if (modelJson != null) {
                coreBox = extractCoreBoxFromModelJson(modelJson);
            }
        }

        if (mc.getItemModelManager() != null) {
            try {
                ItemRenderState itemRenderState = new ItemRenderState();
                mc.getItemModelManager().updateForNonLivingEntity(itemRenderState, stack, displayContext, display);

                ItemRenderStateAccessor accessor = (ItemRenderStateAccessor) itemRenderState;
                int layerCount = accessor.getLayerCount();
                ItemRenderState.LayerRenderState[] layers = accessor.getLayers();

                if (layers != null && layerCount > 0) {
                    for (int i = 0; i < layerCount; i++) {
                        ItemRenderState.LayerRenderState layer = layers[i];
                        if (layer == null) continue;

                        LayerRenderStateAccessor layerAccessor = (LayerRenderStateAccessor) layer;
                        List<BakedQuad> quads = layerAccessor.getQuads();
                        Transformation transform = layerAccessor.getTransform();

                        Box layerBox = coreBox;
                        if (layerBox == null && quads != null && !quads.isEmpty()) {
                            layerBox = extractCoreBoxFromQuads(quads);
                        }

                        if (layerBox != null) {
                            boolean exists = false;
                            for (ModelLayerInfo info : result) {
                                if (Objects.equals(info.transform(), transform) && Objects.equals(info.localBox(), layerBox)) {
                                    exists = true;
                                    break;
                                }
                            }
                            if (!exists) {
                                result.add(new ModelLayerInfo(transform, layerBox));
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (result.isEmpty() && coreBox != null) {
            result.add(new ModelLayerInfo(null, coreBox));
        }

        return result;
    }

    private static Box extractCoreBoxFromModelJson(String modelJson) {
        if (modelJson == null || modelJson.isEmpty()) return null;

        Matcher matcher = ELEMENT_PATTERN.matcher(modelJson);
        double[] bestElement = null;
        double maxVolume = 0;

        while (matcher.find()) {
            double x1 = Double.parseDouble(matcher.group(1));
            double y1 = Double.parseDouble(matcher.group(2));
            double z1 = Double.parseDouble(matcher.group(3));
            double x2 = Double.parseDouble(matcher.group(4));
            double y2 = Double.parseDouble(matcher.group(5));
            double z2 = Double.parseDouble(matcher.group(6));

            double dx = Math.abs(x2 - x1);
            double dy = Math.abs(y2 - y1);
            double dz = Math.abs(z2 - z1);
            double volume = dx * dy * dz;

            if (volume > maxVolume) {
                maxVolume = volume;
                bestElement = new double[]{
                        Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                        Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2)
                };
            }
        }

        if (bestElement == null || maxVolume <= 0) return null;

        double minX = bestElement[0] / 16.0;
        double minY = bestElement[1] / 16.0;
        double minZ = bestElement[2] / 16.0;
        double maxX = bestElement[3] / 16.0;
        double maxY = bestElement[4] / 16.0;
        double maxZ = bestElement[5] / 16.0;

        if (maxX <= minX || maxY <= minY || maxZ <= minZ) return null;

        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static Box extractCoreBoxFromQuads(List<BakedQuad> quads) {
        if (quads == null || quads.isEmpty()) return null;

        List<double[]> quadData = new ArrayList<>();
        double maxArea = 0;

        for (BakedQuad quad : quads) {
            if (quad == null) continue;
            Vector3fc p0 = quad.getPosition(0);
            Vector3fc p1 = quad.getPosition(1);
            Vector3fc p2 = quad.getPosition(2);
            Vector3fc p3 = quad.getPosition(3);
            if (p0 == null || p1 == null || p2 == null || p3 == null) continue;

            double e1x = p1.x() - p0.x(), e1y = p1.y() - p0.y(), e1z = p1.z() - p0.z();
            double e2x = p3.x() - p0.x(), e2y = p3.y() - p0.y(), e2z = p3.z() - p0.z();
            double cx = e1y * e2z - e1z * e2y;
            double cy = e1z * e2x - e1x * e2z;
            double cz = e1x * e2y - e1y * e2x;
            double area = Math.sqrt(cx * cx + cy * cy + cz * cz);

            if (area > maxArea) {
                maxArea = area;
            }

            double qMinX = Math.min(Math.min(p0.x(), p1.x()), Math.min(p2.x(), p3.x()));
            double qMaxX = Math.max(Math.max(p0.x(), p1.x()), Math.max(p2.x(), p3.x()));
            double qMinY = Math.min(Math.min(p0.y(), p1.y()), Math.min(p2.y(), p3.y()));
            double qMaxY = Math.max(Math.max(p0.y(), p1.y()), Math.max(p2.y(), p3.y()));
            double qMinZ = Math.min(Math.min(p0.z(), p1.z()), Math.min(p2.z(), p3.z()));
            double qMaxZ = Math.max(Math.max(p0.z(), p1.z()), Math.max(p2.z(), p3.z()));

            quadData.add(new double[]{qMinX, qMinY, qMinZ, qMaxX, qMaxY, qMaxZ, area});
        }

        if (quadData.isEmpty() || maxArea <= 0) return null;

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        boolean found = false;

        double areaThreshold = maxArea * 0.70;
        for (double[] q : quadData) {
            if (q[6] >= areaThreshold) {
                found = true;
                minX = Math.min(minX, q[0]);
                minY = Math.min(minY, q[1]);
                minZ = Math.min(minZ, q[2]);
                maxX = Math.max(maxX, q[3]);
                maxY = Math.max(maxY, q[4]);
                maxZ = Math.max(maxZ, q[5]);
            }
        }

        if (!found || maxX <= minX || maxY <= minY || maxZ <= minZ) {
            double allMinX = Double.MAX_VALUE, allMinY = Double.MAX_VALUE, allMinZ = Double.MAX_VALUE;
            double allMaxX = -Double.MAX_VALUE, allMaxY = -Double.MAX_VALUE, allMaxZ = -Double.MAX_VALUE;
            for (double[] q : quadData) {
                allMinX = Math.min(allMinX, q[0]);
                allMinY = Math.min(allMinY, q[1]);
                allMinZ = Math.min(allMinZ, q[2]);
                allMaxX = Math.max(allMaxX, q[3]);
                allMaxY = Math.max(allMaxY, q[4]);
                allMaxZ = Math.max(allMaxZ, q[5]);
            }
            if (allMaxX > allMinX && allMaxY > allMinY && allMaxZ > allMinZ) {
                return new Box(allMinX, allMinY, allMinZ, allMaxX, allMaxY, allMaxZ);
            }
            return null;
        }

        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
