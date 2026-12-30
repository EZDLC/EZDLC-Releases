package ezdlc.countermine.skinchanger;

import ezdlc.countermine.model.ModelUtil;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.ItemRendererEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.util.config.impl.ConfigPath;
import ezdlc.mixin.ItemRenderStateAccessor;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.render.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Atlases;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SkinChanger implements IMinecraft {

    private static SkinChanger instance;

    public static synchronized SkinChanger getInstance() {
        if (instance == null) {
            instance = new SkinChanger();
        }
        return instance;
    }

    @Getter
    @Setter
    private boolean enabled = true;

    @Getter
    @Setter
    private boolean separateTeams = false;

    @Getter
    private final Map<String, String> equippedSkins = new ConcurrentHashMap<>();
    @Getter
    private final Map<String, String> equippedSkinsT = new ConcurrentHashMap<>();
    @Getter
    private final Map<String, String> equippedSkinsCT = new ConcurrentHashMap<>();

    private final Map<String, GunType> gunTypeCache = new ConcurrentHashMap<>();
    private final Set<String> nonGunCache = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<String, Map<BakedQuad, BakedQuad>> skinQuadCache = new ConcurrentHashMap<>();

    private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> false);

    public static boolean isBypass() {
        return BYPASS.get();
    }

    public static void setBypass(boolean bypass) {
        BYPASS.set(bypass);
    }

    public static boolean isLocalPassenger(Entity entity) {
        if (entity == null || mc.player == null) return false;
        return mc.player.hasPassengerDeep(entity)
                || entity.getRootVehicle() == mc.player
                || entity.getVehicle() == mc.player
                || mc.player.getPassengerList().contains(entity);
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public SkinChanger() {
        instance = this;
        EventManager.register(this);
        loadConfig();
    }

    public static ItemStack createSkinStack(String skinModelId) {
        ItemStack stack = new ItemStack(Items.STICK);
        if (skinModelId != null && !skinModelId.isEmpty()) {
            stack.set(DataComponentTypes.ITEM_MODEL, Identifier.of("minecraft", skinModelId));
        }
        return stack;
    }

    public CMData.Team getCurrentTeam() {
        try {
            if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null) {
                CMData cmData = Initialization.getInstance().getManager().getCmData();
                if (cmData != null) {
                    return cmData.getTeam();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public String getEquippedSkin(String gunKey) {
        if (gunKey == null) return null;
        String k = gunKey.toLowerCase(Locale.ROOT);

        CMData.Team currentTeam = getCurrentTeam();

        if (separateTeams && currentTeam != null) {
            if (currentTeam == CMData.Team.T) {
                String skin = equippedSkinsT.get(k);
                if (skin != null && !skin.isEmpty()) return skin;
            } else if (currentTeam == CMData.Team.CT) {
                String skin = equippedSkinsCT.get(k);
                if (skin != null && !skin.isEmpty()) return skin;
            }
        }

        return equippedSkins.get(k);
    }

    public String getEquippedSkin(String gunKey, CMData.Team team) {
        if (gunKey == null) return null;
        String k = gunKey.toLowerCase(Locale.ROOT);
        if (team == CMData.Team.T) {
            String skin = equippedSkinsT.get(k);
            if (skin != null && !skin.isEmpty()) return skin;
        } else if (team == CMData.Team.CT) {
            String skin = equippedSkinsCT.get(k);
            if (skin != null && !skin.isEmpty()) return skin;
        }
        return equippedSkins.get(k);
    }

    public String getEquippedSkinExact(String gunKey, CMData.Team team) {
        if (gunKey == null) return null;
        String k = gunKey.toLowerCase(Locale.ROOT);
        if (team == CMData.Team.T) {
            return equippedSkinsT.get(k);
        } else if (team == CMData.Team.CT) {
            return equippedSkinsCT.get(k);
        }
        return equippedSkins.get(k);
    }

    public void equipSkin(String gunKey, String skinModelId) {
        equipSkin(gunKey, skinModelId, null);
    }

    public void equipSkin(String gunKey, String skinModelId, CMData.Team team) {
        if (gunKey == null || skinModelId == null) return;
        String k = gunKey.toLowerCase(Locale.ROOT);
        if (team == CMData.Team.T) {
            equippedSkinsT.put(k, skinModelId);
        } else if (team == CMData.Team.CT) {
            equippedSkinsCT.put(k, skinModelId);
        } else {
            equippedSkins.put(k, skinModelId);
        }
        skinQuadCache.clear();
        saveConfig();
    }

    public void resetSkin(String gunKey) {
        resetSkin(gunKey, null);
    }

    public void resetSkin(String gunKey, CMData.Team team) {
        if (gunKey == null) return;
        String k = gunKey.toLowerCase(Locale.ROOT);
        if (team == CMData.Team.T) {
            equippedSkinsT.remove(k);
        } else if (team == CMData.Team.CT) {
            equippedSkinsCT.remove(k);
        } else {
            equippedSkins.remove(k);
        }
        skinQuadCache.clear();
        saveConfig();
    }

    public void resetAll() {
        equippedSkins.clear();
        equippedSkinsT.clear();
        equippedSkinsCT.clear();
        skinQuadCache.clear();
        saveConfig();
    }

    public void resetAll(CMData.Team team) {
        if (team == CMData.Team.T) {
            equippedSkinsT.clear();
        } else if (team == CMData.Team.CT) {
            equippedSkinsCT.clear();
        } else {
            equippedSkins.clear();
        }
        skinQuadCache.clear();
        saveConfig();
    }

    public boolean hasCustomSkin(String gunKey) {
        return getEquippedSkin(gunKey) != null;
    }

    public boolean hasCustomSkin(String gunKey, CMData.Team team) {
        return getEquippedSkinExact(gunKey, team) != null;
    }

    public static String getCleanModelId(String modelId) {
        if (modelId == null) return "";
        String clean = modelId.replace("minecraft:", "").replace("bcs:", "");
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

    public static boolean isGloveEntity(String modelId) {
        if (modelId == null || modelId.isEmpty()) return false;
        String clean = getCleanModelId(modelId);

        GunSkinData gloveGun = SkinDatabase.getInstance().getGunByModelId(clean);
        if (gloveGun != null && "gloves".equalsIgnoreCase(gloveGun.getKey())) return true;

        String modelJson = ModelUtil.findResolvedModelJson(clean);

        return modelJson != null && modelJson.contains("gloves");
    }

    public static boolean isArmOrBody(String modelId) {
        if (modelId == null || modelId.isEmpty()) return false;
        String clean = getCleanModelId(modelId);
        if (isGloveEntity(clean)) {
            return false;
        }
        String lower = clean.toLowerCase(Locale.ROOT);
        if (lower.contains("arms") || lower.contains("arm_") || lower.contains("sleeve")
                || lower.contains("player_skin") || lower.contains("body") || lower.contains("head")) {
            return true;
        }
        String modelJson = ModelUtil.findResolvedModelJson(clean);
        if (modelJson != null) {
            String jsonLower = modelJson.toLowerCase(Locale.ROOT);
            if (jsonLower.contains("arms") || jsonLower.contains("arm_") || jsonLower.contains("player_skin")) {
                return true;
            }
            String compact = modelJson.replace(" ", "");
            if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                    && Initialization.getInstance().getManager().getServerManager() != null) {
                Set<String> patterns = Initialization.getInstance().getManager().getServerManager().getActiveServer().getBodyPartPatterns();
                if (patterns != null) {
                    for (String pattern : patterns) {
                        if (compact.contains(pattern.replace(" ", ""))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public static boolean isMuzzleFlash(String modelId) {
        if (modelId == null || modelId.isEmpty()) return false;
        String clean = getCleanModelId(modelId);
        String lower = clean.toLowerCase(Locale.ROOT);
        if (lower.contains("fire_muzzle") || lower.contains("muzzle") || lower.contains("flash_muzzle")
                || lower.contains("firemuzzle") || lower.contains("muzzleflash") || lower.contains("muzzle_flash")) {
            return true;
        }
        String modelJson = ModelUtil.findResolvedModelJson(clean);
        if (modelJson != null) {
            String jsonLower = modelJson.toLowerCase(Locale.ROOT);
            return jsonLower.contains("fire_muzzle") || jsonLower.contains("muzzle") || jsonLower.contains("flash_muzzle")
                    || jsonLower.contains("firemuzzle") || jsonLower.contains("muzzle_flash");
        }
        return false;
    }

    public GunType resolveHeldGunType() {
        if (mc == null || mc.player == null) return null;

        ItemStack mainHand = mc.player.getMainHandStack();
        if (mainHand != null && !mainHand.isEmpty()) {
            GunSkinData gun = SkinDatabase.getInstance().getGunByItemStack(mainHand);
            if (gun != null && gun.getMappedGunType() != null) {
                return gun.getMappedGunType();
            }
            String modelId = ModelUtil.getModelIdFromNbt(mainHand, mc.player.getRegistryManager());
            if (modelId == null) {
                var comp = mainHand.get(DataComponentTypes.ITEM_MODEL);
                if (comp != null) modelId = comp.toString();
            }
            if (modelId != null && !isGloveEntity(modelId) && !isArmOrBody(modelId) && !isMuzzleFlash(modelId)) {
                GunType gt = detectGunType(modelId);
                if (gt != null && gt.isWeapon()) return gt;
            }
        }

        try {
            if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null) {
                GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
                if (detector != null && detector.getCurrentGun() != null) {
                    return detector.getCurrentGun();
                }
            }
        } catch (Exception ignored) {
        }

        List<Entity> passengers = mc.player.getPassengerList();
        if (passengers != null) {
            for (Entity entity : passengers) {
                if (entity instanceof DisplayEntity.ItemDisplayEntity display) {
                    DisplayEntity.ItemDisplayEntity.Data data = display.getData();
                    if (data != null && data.itemStack() != null && !data.itemStack().isEmpty()) {
                        GunSkinData pGun = SkinDatabase.getInstance().getGunByItemStack(data.itemStack());
                        if (pGun != null && pGun.getMappedGunType() != null) {
                            return pGun.getMappedGunType();
                        }
                        String modelId = ModelUtil.getModelIdFromNbt(data.itemStack(), mc.player.getRegistryManager());
                        if (modelId == null) {
                            var comp = data.itemStack().get(DataComponentTypes.ITEM_MODEL);
                            if (comp != null) modelId = comp.toString();
                        }
                        if (modelId != null && !isGloveEntity(modelId) && !isArmOrBody(modelId) && !isMuzzleFlash(modelId)) {
                            GunType gt = detectGunType(modelId);
                            if (gt != null && gt.isWeapon()) return gt;
                        }
                    }
                }
            }
        }

        return null;
    }

    private String resolveParentJson(String modelJson) {
        return resolveParentJson(modelJson, 0);
    }

    private String resolveParentJson(String modelJson, int depth) {
        if (depth > 5 || modelJson == null || !modelJson.contains("\"parent\"")) {
            return null;
        }
        try {
            JsonObject obj = JsonParser.parseString(modelJson).getAsJsonObject();
            JsonElement parentEl = obj.get("parent");
            if (parentEl == null) {
                return null;
            }
            String parentStr = parentEl.getAsString();
            String parentJson = ModelUtil.findParentModelJson(parentStr);
            if (parentJson == null) {
                return null;
            }
            String grandParent = resolveParentJson(parentJson, depth + 1);
            if (grandParent != null) {
                return parentJson + "\n" + grandParent;
            }
            return parentJson;
        } catch (Exception ignored) {
            return null;
        }
    }

    public GunType detectGunType(String modelId) {
        if (modelId == null) {
            return null;
        }
        String clean = getCleanModelId(modelId);
        if (clean.isEmpty() || nonGunCache.contains(clean)) {
            return null;
        }

        GunType cached = gunTypeCache.get(clean);
        if (cached != null) {
            return cached;
        }

        if (isGloveEntity(clean)) {
            gunTypeCache.put(clean, GunType.GLOVES);
            return GunType.GLOVES;
        }

        if (isArmOrBody(clean) || isMuzzleFlash(clean)) {
            nonGunCache.add(clean);
            return null;
        }

        GunSkinData directGun = SkinDatabase.getInstance().getGunByModelId(clean);
        if (directGun != null && directGun.getMappedGunType() != null) {
            GunType gt = directGun.getMappedGunType();
            gunTypeCache.put(clean, gt);
            return gt;
        }

        String modelJson = ModelUtil.findHashedModel(clean);
        if (modelJson == null) {
            modelJson = ModelUtil.findParentModelJson(clean);
        }
        if (modelJson == null) {
            nonGunCache.add(clean);
            return null;
        }

        try {
            JsonObject obj = JsonParser.parseString(modelJson).getAsJsonObject();
            JsonElement parentEl = obj.get("parent");
            if (parentEl != null && !parentEl.isJsonNull()) {
                String parentClean = getCleanModelId(parentEl.getAsString());
                GunSkinData parentGun = SkinDatabase.getInstance().getGunByModelId(parentClean);
                if (parentGun != null && parentGun.getMappedGunType() != null) {
                    GunType gt = parentGun.getMappedGunType();
                    gunTypeCache.put(clean, gt);
                    return gt;
                }
            }
        } catch (Exception ignored) {
        }

        String parentJson = resolveParentJson(modelJson);
        GunType type = GunType.getByJson(modelJson, parentJson);

        if (type != null) {
            gunTypeCache.put(clean, type);
            return type;
        }

        nonGunCache.add(clean);
        return null;
    }

    public String transformModelId(String originalModelId) {
        if (!enabled || originalModelId == null) return null;
        String clean = getCleanModelId(originalModelId);
        if (isMuzzleFlash(clean) || isArmOrBody(clean)) {
            return null;
        }
        GunType gunType = detectGunType(originalModelId);
        if (gunType == null) {
            gunType = resolveHeldGunType();
        }
        if (gunType != null) {
            GunSkinData gun = SkinDatabase.getInstance().getGunByModelId(clean);
            if (gun == null) {
                gun = SkinDatabase.getInstance().getGunByType(gunType);
            }
            if (gun != null) {
                String customSkin = getEquippedSkin(gun.getKey());
                if (customSkin == null && gunType == GunType.DUAL_BERETTAS) {
                    customSkin = getEquippedSkin("berettas_one");
                }
                if (customSkin != null && !customSkin.isEmpty()) {
                    return customSkin;
                }
            }
        }
        return null;
    }

    public ItemStack transformItemStack(ItemStack stack) {
        if (!enabled || isBypass() || stack == null || stack.isEmpty()) return stack;
        var modelComponent = stack.get(DataComponentTypes.ITEM_MODEL);
        if (modelComponent != null) {
            String modelStr = modelComponent.toString();
            String customSkin = transformModelId(modelStr);
            if (customSkin != null) {
                String clean = getCleanModelId(modelStr);
                if (customSkin.equalsIgnoreCase(clean)) {
                    return stack;
                }
                ItemStack modified = stack.copy();
                modified.set(DataComponentTypes.ITEM_MODEL, Identifier.of("minecraft", customSkin));
                return modified;
            }
        }
        return stack;
    }

    public ItemStack transformPassengerStack(ItemStack stack, DisplayEntity.ItemDisplayEntity entity) {
        return stack;
    }

    public static BakedQuad remapQuad(BakedQuad quad, Sprite targetSprite) {
        if (quad == null || targetSprite == null) {
            return quad;
        }
        Sprite oldSprite = quad.sprite();
        if (oldSprite == null || oldSprite == targetSprite) {
            return quad;
        }

        long uv0 = remapUV(quad.packedUV0(), oldSprite, targetSprite);
        long uv1 = remapUV(quad.packedUV1(), oldSprite, targetSprite);
        long uv2 = remapUV(quad.packedUV2(), oldSprite, targetSprite);
        long uv3 = remapUV(quad.packedUV3(), oldSprite, targetSprite);

        return new BakedQuad(
                quad.position0(),
                quad.position1(),
                quad.position2(),
                quad.position3(),
                uv0,
                uv1,
                uv2,
                uv3,
                quad.tintIndex(),
                quad.face(),
                targetSprite,
                quad.shade(),
                quad.lightEmission()
        );
    }

    private static long remapUV(long packedUV, Sprite oldSprite, Sprite newSprite) {
        float u = Vector2f.getX(packedUV);
        float v = Vector2f.getY(packedUV);

        float oldDeltaU = oldSprite.getMaxU() - oldSprite.getMinU();
        float oldDeltaV = oldSprite.getMaxV() - oldSprite.getMinV();
        if (oldDeltaU == 0f || oldDeltaV == 0f) {
            return packedUV;
        }

        float uNorm = (u - oldSprite.getMinU()) / oldDeltaU;
        float vNorm = (v - oldSprite.getMinV()) / oldDeltaV;

        if (Float.isNaN(uNorm) || Float.isInfinite(uNorm) || Float.isNaN(vNorm) || Float.isInfinite(vNorm)) {
            return packedUV;
        }

        float newU = newSprite.getFrameU(uNorm);
        float newV = newSprite.getFrameV(vNorm);

        return Vector2f.toLong(newU, newV);
    }

    public static SpriteAtlasTexture getAtlas(Identifier atlasId) {
        if (atlasId == null || mc.getAtlasManager() == null) {
            return null;
        }
        try {
            SpriteAtlasTexture atlas = mc.getAtlasManager().getAtlasTexture(atlasId);
            if (atlas != null) {
                return atlas;
            }
        } catch (Throwable ignored) {
        }
        SpriteAtlasTexture[] result = new SpriteAtlasTexture[1];
        try {
            mc.getAtlasManager().acceptAtlasTextures((defId, atlas) -> {
                if (result[0] == null && atlas != null) {
                    if (atlasId.equals(defId) || atlasId.equals(atlas.getId())) {
                        result[0] = atlas;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        return result[0];
    }

    public static Sprite getSprite(Identifier spriteId, Identifier preferredAtlasId) {
        if (spriteId == null || mc.getAtlasManager() == null) {
            return null;
        }
        if (SkinAtlas.isSkinTexture(spriteId)) {
            SpriteAtlasTexture skinAtlas = getAtlas(SkinAtlas.ATLAS_ID);
            if (skinAtlas != null) {
                try {
                    Sprite sprite = skinAtlas.getSprite(spriteId);
                    if (sprite != null && sprite != skinAtlas.getMissingSprite()) {
                        return sprite;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        if (preferredAtlasId != null) {
            SpriteAtlasTexture atlas = getAtlas(preferredAtlasId);
            if (atlas != null) {
                try {
                    Sprite sprite = atlas.getSprite(spriteId);
                    if (sprite != null && sprite != atlas.getMissingSprite()) {
                        return sprite;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        SpriteAtlasTexture blocksAtlas = getAtlas(Atlases.BLOCKS);
        if (blocksAtlas != null) {
            try {
                Sprite sprite = blocksAtlas.getSprite(spriteId);
                if (sprite != null && sprite != blocksAtlas.getMissingSprite()) {
                    return sprite;
                }
            } catch (Throwable ignored) {
            }
        }
        SpriteAtlasTexture itemsAtlas = getAtlas(Atlases.ITEMS);
        if (itemsAtlas != null) {
            try {
                Sprite sprite = itemsAtlas.getSprite(spriteId);
                if (sprite != null && sprite != itemsAtlas.getMissingSprite()) {
                    return sprite;
                }
            } catch (Throwable ignored) {
            }
        }
        Sprite[] found = new Sprite[1];
        try {
            mc.getAtlasManager().acceptAtlasTextures((defId, atlas) -> {
                if (found[0] == null && atlas != null) {
                    try {
                        Sprite sprite = atlas.getSprite(spriteId);
                        if (sprite != null && sprite != atlas.getMissingSprite()) {
                            found[0] = sprite;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        return found[0];
    }

    private void applySkinToRenderState(ItemDisplayEntityRenderState state, String skinId, String texturePath) {
        if (state == null || state.itemRenderState == null || skinId == null || texturePath == null) return;
        Map<BakedQuad, BakedQuad> skinCache = skinQuadCache.computeIfAbsent(skinId, k -> Collections.synchronizedMap(new IdentityHashMap<>()));
        Identifier spriteId = texturePath.contains(":") ? Identifier.of(texturePath) : Identifier.of("minecraft", texturePath);

        ItemRenderStateAccessor stateAccessor = (ItemRenderStateAccessor) state.itemRenderState;
        int layerCount = stateAccessor.getLayerCount();
        ItemRenderState.LayerRenderState[] layers = stateAccessor.getLayers();
        if (layers == null || layerCount <= 0) {
            return;
        }

        for (int l = 0; l < layerCount; l++) {
            ItemRenderState.LayerRenderState layer = layers[l];
            List<BakedQuad> quads = layer.getQuads();
            if (quads == null || quads.isEmpty()) {
                continue;
            }

            Identifier preferredAtlas = null;
            for (BakedQuad q : quads) {
                if (q != null && q.sprite() != null) {
                    preferredAtlas = q.sprite().getAtlasId();
                    break;
                }
            }

            Sprite targetSprite = getSprite(spriteId, preferredAtlas);
            if (targetSprite == null) {
                continue;
            }
            if (SkinAtlas.ATLAS_TEXTURE.equals(targetSprite.getAtlasId())) {
                layer.setRenderLayer(SkinAtlas.getRenderLayer());
            }

            for (int i = 0; i < quads.size(); i++) {
                BakedQuad quad = quads.get(i);
                BakedQuad cached = skinCache.get(quad);
                if (cached != null) {
                    quads.set(i, cached);
                } else {
                    BakedQuad remapped = remapQuad(quad, targetSprite);
                    if (remapped != quad) {
                        skinCache.put(quad, remapped);
                        quads.set(i, remapped);
                    }
                }
            }
            layer.setParticle(targetSprite);
        }
    }

    public boolean isSupported() {
        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getServerManager() != null
                && Initialization.getInstance().getManager().getServerManager().getActiveServer() != null) {
            return Initialization.getInstance().getManager().getServerManager().getActiveServer().supportsSkinChanger();
        }
        return true;
    }

    public void toggleEnabled() {
        if (!isSupported()) {
            return;
        }
        this.enabled = !this.enabled;
        saveConfig();
    }

    public void applyCustomSkin(DisplayEntity.ItemDisplayEntity entity, ItemDisplayEntityRenderState state) {
        if (!enabled || isBypass() || entity == null || state == null || mc.player == null) {
            return;
        }
        if (!isSupported()) {
            return;
        }
        if (!isLocalPassenger(entity)) {
            return;
        }

        DisplayEntity.ItemDisplayEntity.Data data = entity.getData();
        if (data == null) {
            return;
        }
        ItemStack stack = data.itemStack();
        if (stack == null || stack.isEmpty()) {
            return;
        }

        String modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
        if (modelId == null) {
            var comp = stack.get(DataComponentTypes.ITEM_MODEL);
            if (comp != null) {
                modelId = comp.toString();
            }
        }
        if (modelId == null) {
            return;
        }

        if (isGloveEntity(modelId)) {
            String customGloveSkin = getEquippedSkin("gloves");
            if (customGloveSkin == null || customGloveSkin.isEmpty()) {
                return;
            }
            SkinEntry skinEntry = SkinDatabase.getInstance().getSkinById(customGloveSkin);
            if (skinEntry == null || skinEntry.getTexture() == null || skinEntry.getTexture().isEmpty()) {
                return;
            }
            applySkinToRenderState(state, customGloveSkin, skinEntry.getTexture());
            return;
        }

        if (isArmOrBody(modelId) || isMuzzleFlash(modelId)) {
            return;
        }

        String clean = getCleanModelId(modelId);
        if (isMuzzleFlash(clean)) {
            return;
        }
        GunType gunType = detectGunType(modelId);
        if (gunType == null) {
            gunType = resolveHeldGunType();
        }
        if (gunType == null || gunType == GunType.GLOVES) {
            return;
        }

        GunSkinData gun = SkinDatabase.getInstance().getGunByModelId(clean);
        if (gun == null) {
            gun = SkinDatabase.getInstance().getGunByType(gunType);
        }
        if (gun == null) {
            return;
        }

        String customSkinId = getEquippedSkin(gun.getKey());
        if (customSkinId == null && gunType == GunType.DUAL_BERETTAS) {
            customSkinId = getEquippedSkin("berettas_one");
        }
        if (customSkinId == null || customSkinId.isEmpty()) {
            return;
        }

        SkinEntry skinEntry = SkinDatabase.getInstance().getSkinById(customSkinId);
        if (skinEntry == null || skinEntry.getTexture() == null || skinEntry.getTexture().isEmpty()) {
            return;
        }

        applySkinToRenderState(state, customSkinId, skinEntry.getTexture());
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        clearModelCache();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clearModelCache();
    }

    public void clearModelCache() {
        gunTypeCache.clear();
        nonGunCache.clear();
        skinQuadCache.clear();
    }

    @EventHandler
    public void onRenderItem(ItemRendererEvent e) {
        if (!enabled || e.getStack() == null) return;

        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getServerManager() != null
                && !Initialization.getInstance().getManager().getServerManager().getActiveServer().supportsSkinChanger()) {
            return;
        }

        e.setStack(ItemStack.EMPTY);

        if (e.getHand() == Hand.OFF_HAND) {
            GunType gt = resolveHeldGunType();
            if (gt != GunType.DUAL_BERETTAS) {
                e.setStack(ItemStack.EMPTY);
                return;
            }
        }

        ItemStack transformed = transformItemStack(e.getStack());
        if (transformed != e.getStack()) {
            e.setStack(transformed);
        }
    }

    public void loadConfig() {
        try {
            java.nio.file.Path configDir = ConfigPath.getRootDirectory().resolve("configs");
            if (!java.nio.file.Files.exists(configDir)) {
                java.nio.file.Files.createDirectories(configDir);
            }
            java.nio.file.Path configPath = configDir.resolve("skins.json");
            if (!java.nio.file.Files.exists(configPath)) {
                java.nio.file.Path legacyPath = ConfigPath.getConfigDirectory().resolve("skins.json");
                if (java.nio.file.Files.exists(legacyPath)) {
                    configPath = legacyPath;
                }
            }
            if (java.nio.file.Files.exists(configPath)) {
                String json = java.nio.file.Files.readString(configPath, StandardCharsets.UTF_8);
                JsonElement rootEl = JsonParser.parseString(json);
                if (rootEl != null && rootEl.isJsonObject()) {
                    JsonObject obj = rootEl.getAsJsonObject();
                    if (obj.has("enabled") || obj.has("shared") || obj.has("t") || obj.has("ct") || obj.has("separateTeams")) {
                        if (obj.has("enabled")) {
                            enabled = obj.get("enabled").getAsBoolean();
                        }
                        if (obj.has("separateTeams")) {
                            separateTeams = obj.get("separateTeams").getAsBoolean();
                        }
                        equippedSkins.clear();
                        if (obj.has("shared") && obj.get("shared").isJsonObject()) {
                            JsonObject sharedObj = obj.getAsJsonObject("shared");
                            for (String k : sharedObj.keySet()) {
                                if (k != null && sharedObj.get(k).isJsonPrimitive()) {
                                    equippedSkins.put(k.toLowerCase(Locale.ROOT), sharedObj.get(k).getAsString());
                                }
                            }
                        }
                        equippedSkinsT.clear();
                        if (obj.has("t") && obj.get("t").isJsonObject()) {
                            JsonObject tObj = obj.getAsJsonObject("t");
                            for (String k : tObj.keySet()) {
                                if (k != null && tObj.get(k).isJsonPrimitive()) {
                                    equippedSkinsT.put(k.toLowerCase(Locale.ROOT), tObj.get(k).getAsString());
                                }
                            }
                        }
                        equippedSkinsCT.clear();
                        if (obj.has("ct") && obj.get("ct").isJsonObject()) {
                            JsonObject ctObj = obj.getAsJsonObject("ct");
                            for (String k : ctObj.keySet()) {
                                if (k != null && ctObj.get(k).isJsonPrimitive()) {
                                    equippedSkinsCT.put(k.toLowerCase(Locale.ROOT), ctObj.get(k).getAsString());
                                }
                            }
                        }
                        return;
                    }
                }
                Type type = new TypeToken<Map<String, String>>(){}.getType();
                Map<String, String> map = gson.fromJson(json, type);
                if (map != null) {
                    equippedSkins.clear();
                    for (Map.Entry<String, String> entry : map.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null) {
                            equippedSkins.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void saveConfig() {
        try {
            java.nio.file.Path configDir = ConfigPath.getRootDirectory().resolve("configs");
            if (!java.nio.file.Files.exists(configDir)) {
                java.nio.file.Files.createDirectories(configDir);
            }
            java.nio.file.Path configPath = configDir.resolve("skins.json");
            JsonObject root = new JsonObject();
            root.addProperty("enabled", enabled);
            root.addProperty("separateTeams", separateTeams);
            root.add("shared", gson.toJsonTree(equippedSkins));
            root.add("t", gson.toJsonTree(equippedSkinsT));
            root.add("ct", gson.toJsonTree(equippedSkinsCT));
            String json = gson.toJson(root);
            java.nio.file.Files.writeString(configPath, json, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
