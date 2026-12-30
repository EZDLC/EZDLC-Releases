package ezdlc.countermine.trackers;

import ezdlc.countermine.model.ModelUtil;
import ezdlc.IMinecraft;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.server.CMServer;
import ezdlc.countermine.server.ServerManager;
import ezdlc.countermine.model.ModelHitboxCalculator;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RequiredArgsConstructor
public class PlayerTracker implements IMinecraft {
    private static final double SCAN_RADIUS = 100;
    private static final int MAX_CACHE_SIZE = 500;

    @Getter
    private final Map<UUID, CMPlayer> playersMap;
    @Getter
    private final Map<UUID, List<DisplayEntity.ItemDisplayEntity>> playerParts;
    private final ServerManager serverManager;

    @Getter
    private final Map<UUID, Boolean> headCache = new ConcurrentHashMap<>();
    @Getter
    private final Map<UUID, Boolean> bodyPartCache = new ConcurrentHashMap<>();
    @Getter
    private final Map<String, String> modelCache = new ConcurrentHashMap<>();
    @Getter
    private final Map<UUID, UUID> partOwners = new ConcurrentHashMap<>();
    @Getter
    private final Map<UUID, String> partPatterns = new ConcurrentHashMap<>();

    public Map<UUID, CMPlayer> snapshot() {
        Map<UUID, CMPlayer> copy = new HashMap<>();
        for (CMPlayer p : playersMap.values()) {
            if (p != null) copy.put(p.getUuid(), p.clone());
        }
        return copy;
    }

    public void updateLerpedPositions(float tickDelta) {
        for (CMPlayer player : playersMap.values()) {
            player.updateLerped(tickDelta);
        }
    }

    public void refreshAll() {
        detectPlayers();
        if (!playersMap.isEmpty()) detectParts();
    }

    public void detectPlayers() {
        CMServer server = serverManager.getActiveServer();
        server.detectPlayers(this, playersMap);
    }

    private void detectParts() {
        playerParts.clear();

        if (mc.world == null || mc.player == null) return;

        CMServer server = serverManager.getActiveServer();
        if (server.getBodyPartPatterns() == null || server.getBodyPartPatterns().isEmpty()) return;

        partOwners.values().removeIf(ownerUuid -> !playersMap.containsKey(ownerUuid));

        for (CMPlayer player : playersMap.values()) {
            if (player == null) continue;

            Vec3d playerPos = player.getLerpedPos();
            if (playerPos == null) continue;

            Box searchArea = new Box(
                    playerPos.x - 1.8, playerPos.y - 1.8, playerPos.z - 1.8,
                    playerPos.x + 1.8, playerPos.y + 1.8, playerPos.z + 1.8
            );

            List<DisplayEntity.ItemDisplayEntity> nearbyDisplays = mc.world.getNonSpectatingEntities(
                    DisplayEntity.ItemDisplayEntity.class, searchArea
            );

            List<DisplayEntity.ItemDisplayEntity> parts = new ArrayList<>();

            for (DisplayEntity.ItemDisplayEntity display : nearbyDisplays) {
                if (display == null || mc.player.getPassengerList().contains(display) || server.isBot(display)) continue;

                ItemStack stack = display.getItemStack();
                if (stack == null || stack.isEmpty()) continue;

                UUID displayUuid = display.getUuid();
                Boolean isBodyPart = bodyPartCache.get(displayUuid);

                if (isBodyPart == null) {
                    String modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
                    if (modelId == null) {
                        bodyPartCache.put(displayUuid, false);
                        continue;
                    }

                    String modelJson = getModelFromCache(modelId);
                    if (modelJson == null) {
                        bodyPartCache.put(displayUuid, false);
                        continue;
                    }

                    String matched = server.getMatchedPattern(modelJson);
                    boolean found = matched != null || server.isBodyPart(modelJson, modelId, display);
                    bodyPartCache.put(displayUuid, found);
                    isBodyPart = found;
                    if (found && matched != null) {
                        partPatterns.put(displayUuid, matched);
                    }
                }

                if (isBodyPart) {
                    Vec3d displayPos = CMPlayer.getPos(display);
                    UUID owner = partOwners.get(displayUuid);
                    if (owner != null) {
                        CMPlayer ownerPlayer = playersMap.get(owner);
                        if (ownerPlayer == null || ownerPlayer.getPos() == null || ownerPlayer.getPos().squaredDistanceTo(displayPos) > 4.0) {
                            owner = null;
                            partOwners.remove(displayUuid);
                        }
                    }

                    if (owner == null) {
                        CMPlayer closestPlayer = null;
                        double closestDistSq = Double.MAX_VALUE;

                        for (CMPlayer p : playersMap.values()) {
                            if (p == null || p.getPos() == null) continue;
                            double distSq = p.getPos().squaredDistanceTo(displayPos);
                            if (distSq < closestDistSq) {
                                closestDistSq = distSq;
                                closestPlayer = p;
                            }
                        }

                        if (closestPlayer != null && closestDistSq <= 4.0) {
                            owner = closestPlayer.getUuid();
                            partOwners.put(displayUuid, owner);
                        }
                    }

                    if (player.getUuid().equals(owner)) {
                        parts.add(display);
                    }
                }
            }

            if (!parts.isEmpty()) {
                playerParts.put(player.getUuid(), parts);
            }
        }
    }

    public String getModelFromCache(String modelId) {
        String modelJson = modelCache.get(modelId);

        if (modelJson == null) {
            modelJson = ModelUtil.findResolvedModelJson(modelId);
            if (modelJson != null) {
                if (modelCache.size() >= MAX_CACHE_SIZE) {
                    String firstKey = modelCache.keySet().iterator().next();
                    modelCache.remove(firstKey);
                }
                modelCache.put(modelId, modelJson);
            }
        }

        return modelJson;
    }

    public void clear() {
        playersMap.clear();
        playerParts.clear();
        headCache.clear();
        bodyPartCache.clear();
        modelCache.clear();
        partOwners.clear();
        partPatterns.clear();
        ModelHitboxCalculator.clearCache();
    }

    public void resetRound() {
        partOwners.clear();
        partPatterns.clear();
        ModelHitboxCalculator.clearCache();
    }

    public String getPartPattern(UUID uuid) {
        return partPatterns.get(uuid);
    }

    public record HeadData(DisplayEntity.ItemDisplayEntity display, Vec3d pos, UUID uuid, boolean teammate, boolean alive) {
    }
}