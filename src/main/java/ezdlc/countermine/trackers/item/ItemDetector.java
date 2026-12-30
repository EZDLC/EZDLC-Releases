package ezdlc.countermine.trackers.item;

import ezdlc.countermine.model.ModelUtil;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.mixin.ItemRenderStateAccessor;
import ezdlc.mixin.LayerRenderStateAccessor;
import ezdlc.mixin.SpriteContentsAccessor;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.util.image.ImageFingerprint;
import lombok.Getter;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Getter
public final class ItemDetector implements IMinecraft {
    private static final long CACHE_DURATION_MS = TimeUnit.MINUTES.toMillis(5);
    private static final long NEGATIVE_CACHE_DURATION_MS = TimeUnit.MINUTES.toMillis(5);
    private static final int MAX_MODEL_CACHE_SIZE = 1000;

    private int tickCounter = 0;

    private final Map<DisplayEntity.ItemDisplayEntity, ItemType> detectedItems = new ConcurrentHashMap<>();
    private final Map<DisplayEntity.ItemDisplayEntity, ezdlc.countermine.trackers.gun.GunType> detectedGuns = new ConcurrentHashMap<>();

    private final Map<String, CachedModelData> modelCache = new ConcurrentHashMap<>();
    private final Map<String, Long> negativeCache = new ConcurrentHashMap<>();
    private final Map<String, GunClassification> classificationCache = new ConcurrentHashMap<>();
    private final Set<String> nonTargetModelIds = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<UUID, String> fingerprintCache = new ConcurrentHashMap<>();
    private final Map<UUID, ItemType> grenadeItemTypeCache = new ConcurrentHashMap<>();
    private static final Map<String, ItemType> SIGNATURE_CACHE = new ConcurrentHashMap<>();

    private record GunClassification(@Nullable ezdlc.countermine.trackers.gun.GunType gun, @Nullable ItemType item) {}

    @Getter
    private static class CachedModelData {
        private final @NotNull String modelJson;
        private final @Nullable String parentJson;
        private final long cacheTime;

        private CachedModelData(@NotNull String modelJson, @Nullable String parentJson) {
            this.modelJson = modelJson;
            this.parentJson = parentJson;
            this.cacheTime = System.currentTimeMillis();
        }

        public boolean isValid() {
            return System.currentTimeMillis() - cacheTime < CACHE_DURATION_MS;
        }
    }

    public ItemDetector() {
        EventManager.register(this);
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        clearCaches();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clearCaches();
    }

    private void clearCaches() {
        detectedItems.clear();
        detectedGuns.clear();
        modelCache.clear();
        negativeCache.clear();
        classificationCache.clear();
        nonTargetModelIds.clear();
        fingerprintCache.clear();
        grenadeItemTypeCache.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        if (mc.player.getGameMode() == GameMode.SPECTATOR) {
            detectedItems.clear();
            detectedGuns.clear();
            return;
        }

        tickCounter++;
        if (tickCounter % 2 != 0) return;

        Box area = new Box(mc.player.getBlockPos()).expand(96);
        List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(DisplayEntity.ItemDisplayEntity.class, area);
        if (displays == null || displays.isEmpty()) {
            detectedItems.clear();
            detectedGuns.clear();
            return;
        }

        Map<DisplayEntity.ItemDisplayEntity, ItemType> newDetectedItems = new HashMap<>();
        Map<DisplayEntity.ItemDisplayEntity, ezdlc.countermine.trackers.gun.GunType> newDetectedGuns = new HashMap<>();

        for (DisplayEntity.ItemDisplayEntity display : displays) {
            if (display == null || mc.player.getPassengerList().contains(display)) continue;

            ItemStack stack = display.getItemStack();
            if (stack == null || stack.isEmpty()) continue;

            String modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
            if (modelId == null || isQuickReject(modelId)) continue;

            GunClassification classification = classificationCache.get(modelId);
            if (classification != null) {
                if (classification.gun() != null) {
                    newDetectedGuns.put(display, classification.gun());
                }
                if (classification.item() != null) {
                    newDetectedItems.put(display, classification.item());
                }
                continue;
            }

            if (nonTargetModelIds.contains(modelId)) continue;

            CachedModelData modelData = getModelData(display);
            if (modelData != null) {
                if (modelData.getModelJson().contains(Initialization.getInstance().getManager().getServerManager().getActiveServer().getBloodFingerprint())) {
                    nonTargetModelIds.add(modelId);
                    continue;
                }

                GunType gun = GunType.getByJson(modelData.getModelJson(), modelData.getParentJson());
                if (gun != null) {
                    if (gun.isGrenade()) {
                        ItemType itemType;

                        if (gun == GunType.SMOKE || gun == GunType.CT_MOLOTOV) {
                            itemType = getGrenadeItemType(display, modelId, gun);
                            if (itemType == ItemType.CT_MOLOTOV) {
                                gun = GunType.CT_MOLOTOV;
                            } else if (itemType == ItemType.SMOKE) {
                                gun = GunType.SMOKE;
                            }
                        } else {
                            itemType = toItemType(gun);
                        }

                        if (itemType != null) {
                            if (gun != GunType.SMOKE && gun != GunType.CT_MOLOTOV) {
                                classificationCache.put(modelId, new GunClassification(gun, itemType));
                            }
                            newDetectedGuns.put(display, gun);
                            newDetectedItems.put(display, itemType);
                            continue;
                        }
                    } else if (gun.isWeapon()
                            || gun == GunType.DEFUSE_KITS
                            || gun.getCategory() == GunType.Category.KNIFE
                            || gun == GunType.ZEUS_X27) {
                        classificationCache.put(modelId, new GunClassification(gun, null));
                        newDetectedGuns.put(display, gun);
                        continue;
                    }
                }

                ItemType itemByJson = ItemType.getByJson(modelData.getModelJson(), modelData.getParentJson());
                if (itemByJson != null) {
                    classificationCache.put(modelId, new GunClassification(null, itemByJson));
                    newDetectedItems.put(display, itemByJson);
                    continue;
                }
            }

            Box box = ModelUtil.getVisualBBox(display);
            if (box != null) {
                float len = Math.round(box.getAverageSideLength() * 1000000F) / 1000000F;
                if (Math.abs(len - 0.490479) <= 1e-4) {
                    classificationCache.put(modelId, new GunClassification(null, ItemType.BOMB));
                    newDetectedItems.put(display, ItemType.BOMB);
                    continue;
                }
            }

            nonTargetModelIds.add(modelId);
        }

        detectedItems.clear();
        detectedItems.putAll(newDetectedItems);

        detectedGuns.clear();
        detectedGuns.putAll(newDetectedGuns);

        Set<UUID> currentUuids = new HashSet<>();
        for (DisplayEntity.ItemDisplayEntity d : displays) {
            if (d != null) currentUuids.add(d.getUuid());
        }
        fingerprintCache.keySet().retainAll(currentUuids);
        grenadeItemTypeCache.keySet().retainAll(currentUuids);

        cleanCache();
    }

    public @Nullable String getFingerprintCached(DisplayEntity.ItemDisplayEntity display) {
        if (display == null) return null;
        UUID uuid = display.getUuid();
        String cached = fingerprintCache.get(uuid);
        if (cached != null) return cached;

        String fp = getFingerprint(display, false);
        if (fp != null) {
            fingerprintCache.put(uuid, fp);
        }
        return fp;
    }

    public static @Nullable ItemType getItemTypeBySignatureCached(String signature) {
        if (signature == null) return null;
        return SIGNATURE_CACHE.computeIfAbsent(signature, ItemType::getBySignature);
    }

    public @Nullable ItemType getGrenadeItemType(DisplayEntity.ItemDisplayEntity display, @Nullable String modelId, ezdlc.countermine.trackers.gun.GunType gun) {
        if (display == null) return null;
        if (gun != GunType.SMOKE && gun != GunType.CT_MOLOTOV) {
            return toItemType(gun);
        }

        if (modelId != null) {
            String lower = modelId.toLowerCase(Locale.ROOT);
            if (lower.contains("smoke")) return ItemType.SMOKE;
            if (lower.contains("molotov") || lower.contains("incendiary") || lower.contains("fire")) return ItemType.CT_MOLOTOV;
        }

        UUID uuid = display.getUuid();
        ItemType cached = grenadeItemTypeCache.get(uuid);
        if (cached != null) return cached;

        String fp = getFingerprintCached(display);
        ItemType resolved = getItemTypeBySignatureCached(fp);
        if (resolved != null) {
            grenadeItemTypeCache.put(uuid, resolved);
            return resolved;
        }
        return toItemType(gun);
    }

    public static @Nullable ItemType toItemType(@Nullable ezdlc.countermine.trackers.gun.GunType gun) {
        if (gun == null) return null;
        return switch (gun) {
            case HE_GRENADE -> ItemType.HE_GRENADE;
            case SMOKE -> ItemType.SMOKE;
            case T_MOLOTOV -> ItemType.T_MOLOTOV;
            case CT_MOLOTOV -> ItemType.CT_MOLOTOV;
            case FLASHBANG -> ItemType.FLASHBANG;
            case DECOY -> ItemType.DECOY;
            default -> null;
        };
    }

    private static boolean isQuickReject(String modelId) {
        String lower = modelId.toLowerCase(Locale.ROOT);
        return lower.contains("smoke_sprite")
                || lower.contains("blood")
                || lower.contains("particle")
                || lower.contains("gloves")
                || lower.contains("arms")
                || lower.contains("arm_")
                || lower.contains("sleeve")
                || lower.contains("player_skin")
                || lower.contains("muzzle")
                || lower.contains("bullet");
    }

    public static @Nullable ItemType detect(DisplayEntity.ItemDisplayEntity entity) {
        ItemDetector detector = Initialization.getInstance().getManager().getItemDetector();
        if (detector == null || entity == null) return null;

        ItemType cached = detector.detectedItems.get(entity);
        if (cached != null) return cached;

        return detector.detectByJson(entity);
    }

    public static @Nullable ezdlc.countermine.trackers.gun.GunType detectGun(DisplayEntity.ItemDisplayEntity entity) {
        ItemDetector detector = Initialization.getInstance().getManager().getItemDetector();
        if (detector == null || entity == null) return null;

        ezdlc.countermine.trackers.gun.GunType cached = detector.detectedGuns.get(entity);
        if (cached != null) return cached;

        CachedModelData modelData = detector.getModelData(entity);
        if (modelData == null) return null;

        return ezdlc.countermine.trackers.gun.GunType.getByJson(modelData.getModelJson(), modelData.getParentJson());
    }

    public @Nullable ItemType detectByJson(DisplayEntity.ItemDisplayEntity entity) {
        CachedModelData data = getModelData(entity);
        if (data == null) return null;

        ezdlc.countermine.trackers.gun.GunType gun = ezdlc.countermine.trackers.gun.GunType.getByJson(data.getModelJson(), data.getParentJson());
        if (gun != null && gun.isGrenade()) {
            String modelId = mc.player != null ? ModelUtil.getModelIdFromNbt(entity.getItemStack(), mc.player.getRegistryManager()) : null;
            ItemType converted = getGrenadeItemType(entity, modelId, gun);
            if (converted != null) return converted;
        }

        return ItemType.getByJson(data.getModelJson(), data.getParentJson());
    }

    private @Nullable CachedModelData getModelData(DisplayEntity.ItemDisplayEntity entity) {
        try {
            if (mc.player == null) return null;
            String modelId = ModelUtil.getModelIdFromNbt(entity.getItemStack(), mc.player.getRegistryManager());
            if (modelId == null || isQuickReject(modelId)) return null;

            Long negativeTime = negativeCache.get(modelId);
            if (negativeTime != null && System.currentTimeMillis() - negativeTime < NEGATIVE_CACHE_DURATION_MS) {
                return null;
            }

            CachedModelData cached = modelCache.get(modelId);
            if (cached != null && cached.isValid()) {
                return cached;
            }

            String modelJson = ModelUtil.findHashedModel(modelId);
            if (modelJson == null) {
                negativeCache.put(modelId, System.currentTimeMillis());
                return null;
            }

            String parentJson = resolveParentJson(modelJson);

            CachedModelData data = new CachedModelData(modelJson, parentJson);
            modelCache.put(modelId, data);
            negativeCache.remove(modelId);

            return data;
        } catch (Exception e) {
            return null;
        }
    }

    private @Nullable String resolveParentJson(@NotNull String modelJson) {
        if (!modelJson.contains("\"parent\"")) return null;

        try {
            JsonObject obj = JsonParser.parseString(modelJson).getAsJsonObject();
            JsonElement parentEl = obj.get("parent");
            if (parentEl == null) return null;

            return ModelUtil.findParentModelJson(parentEl.getAsString());
        } catch (Exception ignored) {
            return null;
        }
    }

    private void cleanCache() {
        if (modelCache.size() > MAX_MODEL_CACHE_SIZE) {
            long now = System.currentTimeMillis();
            modelCache.entrySet().removeIf(entry -> now - entry.getValue().getCacheTime() >= CACHE_DURATION_MS);
            negativeCache.entrySet().removeIf(entry -> now - entry.getValue() >= NEGATIVE_CACHE_DURATION_MS);
        }
        if (fingerprintCache.size() > 500) {
            fingerprintCache.clear();
        }
        if (grenadeItemTypeCache.size() > 500) {
            grenadeItemTypeCache.clear();
        }
        if (SIGNATURE_CACHE.size() > 200) {
            SIGNATURE_CACHE.clear();
        }
    }

    public static @Nullable String getFingerprint(DisplayEntity.ItemDisplayEntity entity, boolean shape) {
        if (mc == null || mc.getItemModelManager() == null || entity == null) return null;

        try {
            ItemStack stack = entity.getData().itemStack();
            ItemDisplayContext mode = entity.getData().itemTransform();

            ItemRenderState renderState = new ItemRenderState();
            mc.getItemModelManager().updateForNonLivingEntity(renderState, stack, mode, entity);

            int layerCount = ((ItemRenderStateAccessor) renderState).getLayerCount();
            ItemRenderState.LayerRenderState[] layers = ((ItemRenderStateAccessor) renderState).getLayers();

            if (layers == null) return null;

            Set<String> uniqueFingerprints = new LinkedHashSet<>();

            for (int i = 0; i < layerCount; ++i) {
                ItemRenderState.LayerRenderState layer = layers[i];
                if (layer == null) continue;

                for (BakedQuad quad : ((LayerRenderStateAccessor) layer).getQuads()) {
                    if (quad == null) continue;

                    Sprite sprite = quad.sprite();
                    if (sprite == null) continue;

                    NativeImage nativeImage = ((SpriteContentsAccessor) sprite.getContents()).getImage();
                    uniqueFingerprints.add(shape ? ImageFingerprint.getShapeFingerprint(nativeImage) : ImageFingerprint.getFingerprint(nativeImage));
                }
            }

            return !uniqueFingerprints.isEmpty()
                    ? String.join("|", uniqueFingerprints)
                    : null;
        } catch (Exception e) {
            return null;
        }
    }
}