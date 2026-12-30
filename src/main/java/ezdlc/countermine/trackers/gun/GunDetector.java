package ezdlc.countermine.trackers.gun;

import ezdlc.countermine.model.ModelUtil;
import com.google.gson.*;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.trackers.item.ItemType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.*;
import lombok.Getter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.TimeUnit;

public final class GunDetector implements IMinecraft {
    private static final long CACHE_DURATION_MS = TimeUnit.SECONDS.toMillis(5);
    private static final long NEGATIVE_CACHE_DURATION_MS = TimeUnit.SECONDS.toMillis(3);
    @Getter
    private @Nullable GunType currentGun = null;
    private @Nullable GunType lastNonNullGun = null;
    private long lastGunSwitchTime = 0L;
    @Getter
    private @NotNull ScopeType scopeType = ScopeType.NONE;
    @Getter
    private @Nullable ScopeType scopeTypeBeforeAttack = null;
    private ScopeStep step = ScopeStep.NONE;

    private final Map<String, CachedModelData> modelCache = new HashMap<>();
    private final Map<String, Long> negativeCache = new HashMap<>();

    private enum ScopeStep {
        NONE,
        FIRST,
        SECOND;
    }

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

    public GunDetector() {
        EventManager.register(this);
    }

    @EventHandler
    public void on(ClickEvent e) {
        if (e.getType() == ClickEvent.ClickType.USE) {
            if (currentGun == null) return;

            if (currentGun.isSniper()) {
                switch (scopeType) {
                    case NONE -> scopeType = ScopeType.FIRST;
                    case FIRST -> scopeType = ScopeType.SECOND;
                    case SECOND -> scopeType = ScopeType.NONE;
                }
                scopeTypeBeforeAttack = null;
            } else if (currentGun.hasScope()) {
                if (scopeType == ScopeType.NONE) {
                    scopeType = ScopeType.FIRST;
                } else {
                    scopeType = ScopeType.NONE;
                }

                scopeTypeBeforeAttack = null;
            }
        }
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        resetState();
    }

    @EventHandler(value = Priority.HIGH)
    public void on(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        if (mc.player.getGameMode() == GameMode.SPECTATOR) {
            resetState();
            return;
        }

        updateScopeState();

        List<Entity> passengers = mc.player.getPassengerList();
        if (passengers == null || passengers.isEmpty()) return;

        DisplayEntity.ItemDisplayEntity detectedEntity = null;
        GunType type = null;

        for (Entity entity : passengers) {
            if (entity instanceof DisplayEntity.ItemDisplayEntity display) {
                CachedModelData data = getModelData(display);
                if (data != null) {
                    type = GunType.getByJson(data.getModelJson(), data.getParentJson());
                    if (type == GunType.GLOVES || type == GunType.DEFUSE_KITS) continue;

                    if (type != null) {
                        detectedEntity = display;
                        break;
                    }
                }
            }
        }

        if (type != null && type != lastNonNullGun) {
            lastGunSwitchTime = System.currentTimeMillis();
            lastNonNullGun = type;
        }

        if (type != null && currentGun != null && type != currentGun) {
            scopeType = ScopeType.NONE;
            scopeTypeBeforeAttack = null;
        }

        if (type == GunType.CT_MOLOTOV || type == GunType.SMOKE) {
            ItemType itemType = ItemDetector.detect(detectedEntity);
            if (itemType != null) {
                type = itemType == ItemType.CT_MOLOTOV ? GunType.CT_MOLOTOV : GunType.SMOKE;
            }
        }

        if (type == null && this.currentGun != null && (this.currentGun.isSniper()
                || (ezdlc.modules.impl.rage.autoshoot.AutoShoot.getInstance() != null && ezdlc.modules.impl.rage.autoshoot.AutoShoot.getInstance().isSpraying())
                || (ezdlc.modules.impl.legit.TriggerBot.getInstance() != null && ezdlc.modules.impl.legit.TriggerBot.getInstance().isSpraying()))) {
            return;
        }

        this.currentGun = type;
    }

    public boolean isSwitchDelayActive(long delayMs) {
        return System.currentTimeMillis() - lastGunSwitchTime < delayMs;
    }

    public void preShoot() {
        if (scopeType == ScopeType.NONE) {
            scopeTypeBeforeAttack = null;
            step = ScopeStep.NONE;
            return;
        }

        scopeTypeBeforeAttack = scopeType;
    }

    private void updateScopeState() {
        if (scopeTypeBeforeAttack != null && step == ScopeStep.NONE) {
            step = ScopeStep.FIRST;
            return;
        }

        boolean lastScope = scopeType.inScope();
        boolean scope = detectScope() && currentGun != null && currentGun.hasScope();

        if (lastScope && !scope) {
            scopeType = ScopeType.NONE;
            if (step == ScopeStep.FIRST) step = ScopeStep.SECOND;
            return;
        }

        if (!lastScope && scope) {
            scopeType = ScopeType.FIRST;

            if (step == ScopeStep.SECOND && scopeTypeBeforeAttack != null) {
                scopeType = scopeTypeBeforeAttack;
                scopeTypeBeforeAttack = null;
                step = ScopeStep.NONE;
            }
        }
    }

    private boolean detectScope() {
        for (Entity entity : mc.world.getEntities()) {
            if (mc.player.getPassengerList().contains(entity) && entity instanceof DisplayEntity.ItemDisplayEntity) {
                return false;
            }
        }

        return true;
    }

    private @Nullable CachedModelData getModelData(DisplayEntity.ItemDisplayEntity entity) {
        try {
            String modelId = ModelUtil.getModelIdFromNbt(entity.getItemStack(), mc.player.getRegistryManager());
            if (modelId == null || modelId.contains("gloves") || modelId.contains("arms")) return null;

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

    private void resetState() {
        this.scopeType = ScopeType.NONE;
        this.scopeTypeBeforeAttack = null;
        this.currentGun = null;
        this.modelCache.clear();
        this.negativeCache.clear();
    }

    public enum ScopeType {
        NONE,
        FIRST,
        SECOND;

        public boolean inScope() {
            GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
            if (currentGun == null) return false;

            if (currentGun.isSniper()) {
                return this != NONE;
            }

            if (currentGun.hasScope()) {
                return this == FIRST;
            }

            return false;
        }

        public boolean isFirstScope() {
            return this == FIRST && inScope();
        }

        public boolean isDoubleScope() {
            return this == SECOND && inScope();
        }
    }

    public record Pair<A, B>(A getA, B getB) {
    }
}