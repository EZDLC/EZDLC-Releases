package ezdlc.countermine.server.impl;

import ezdlc.command.impl.DebugCommand;
import ezdlc.countermine.model.ModelUtil;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.PlayerTracker;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.server.AbstractCMServer;
import ezdlc.modules.impl.misc.Settings;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class CherryPizzaServer extends AbstractCMServer {
    public static final String HEAD_PATTERN = "\"from\":[7.765625,8.0,7.765625],\"to\":[8.234375,8.46875,8.234375]";
    public static final Map<String, String> PATTERN_TYPES = Map.ofEntries(
            Map.entry(HEAD_PATTERN, "Head"),

            Map.entry("gloves", "Arms"),
            Map.entry("\"from\":[7.90625,7.7421875,7.8828125],\"to\":[8.078125,8.09375,8.1171875]", "Arms"),
            Map.entry("\"from\":[7.9453125,7.6484375,7.8828125],\"to\":[8.1171875,8.0,8.1171875]", "Arms"),
            Map.entry("\"from\":[7.921875,7.7421875,7.8828125],\"to\":[8.09375,8.09375,8.1171875]", "Arms"),
            Map.entry("\"from\":[7.8828125,7.6484375,7.8828125],\"to\":[8.0546875,8.0,8.1171875]", "Arms"),

            Map.entry("\"from\":[7.765625,8.0,7.8828125],\"to\":[8.234375,8.234375,8.1171875]", "Body"),
            Map.entry("\"from\":[8.0157995,7.7960615,7.9569836],\"to\":[8.2032995,8.0148115,8.113234]", "Body"),
            Map.entry("\"from\":[7.8126745,7.819499,7.9726086],\"to\":[8.1876745,8.006999,8.097609]", "Body"),
            Map.entry("\"from\":[7.826514,7.764346,7.9990892],\"to\":[7.994281,7.993119,8.166856]", "Body"),
            Map.entry("\"from\":[7.8091846,8.073627,7.883125],\"to\":[7.8677783,8.258918,8.116875]", "Body"),
            Map.entry("\"from\":[7.765625,8.0,7.8828125],\"to\":[8.234375,8.058594,8.1171875]", "Body"),

            Map.entry("\"from\":[7.8828125,7.6484375,7.8828125],\"to\":[8.1171875,8.0,8.1171875]", "Legs")
    );
    public static final Set<String> BODY_PART_PATTERNS = PATTERN_TYPES.keySet();

    public static final String CT_FINGERPRINT = "32x32_RGBA:1c4ce2b1262e90bb:ffffffffffffffff";
    public static final String T_FINGERPRINT = "32x32_RGBA:254a0ff4ce22bdd9:ffffffffffffffff";
    public static final String SCOPE_FINGERPRINT = "128x128_RGBA:df7bd89760110848:ffe3c1808080c1e3";
    public static final String NO_AMMO_FINGERPRINT = "32x2_RGBA:7d0e271674199fb4:ff";

    public static final Set<String> BOMB_PLANTED_FINGERPRINTS = Set.of();

    @Override
    public void detectPlayers(PlayerTracker tracker, Map<UUID, CMPlayer> playerMap) {
        if (mc == null || mc.player == null || mc.world == null) {
            tracker.clear();
            return;
        }

        Box area = new Box(mc.player.getBlockPos()).expand(100);
        List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(
                DisplayEntity.ItemDisplayEntity.class, area
        );

        if (displays == null || displays.isEmpty()) {
            tracker.clear();
            return;
        }

        var passengers = mc.player.getPassengerList();
        List<PlayerTracker.HeadData> heads = new ArrayList<>();

        for (DisplayEntity.ItemDisplayEntity display : displays) {
            if (display == null || passengers.contains(display)) continue;

            ItemStack stack = display.getItemStack();
            if (stack == null || stack.isEmpty()) continue;

            Vec3d pos = display.getEntityPos();
            if (pos == null) continue;

            UUID uuid = display.getUuid();
            Boolean isCached = tracker.getHeadCache().get(uuid);

            if (isCached == null) {
                String modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
                if (modelId == null) {
                    tracker.getHeadCache().put(uuid, false);
                    continue;
                }

                String modelJson = tracker.getModelFromCache(modelId);
                if (modelJson == null) {
                    tracker.getHeadCache().put(uuid, false);
                    continue;
                }

                boolean headFound = isHead(modelJson, modelId, display);
                tracker.getHeadCache().put(uuid, headFound);

                if (headFound) {
                    tracker.getPartPatterns().put(uuid, getHeadPattern());
                    boolean teammate = !Settings.getInstance().getMode().isSelected("DeathMatch")
                            && isTeammate(pos);
                    boolean alive = isAlive(uuid, pos, teammate);
                    heads.add(new PlayerTracker.HeadData(display, pos, uuid, teammate, alive));
                }
            } else if (isCached) {
                tracker.getPartPatterns().put(uuid, getHeadPattern());
                boolean teammate = !Settings.getInstance().getMode().isSelected("DeathMatch")
                        && isTeammate(pos);
                boolean alive = isAlive(uuid, pos, teammate);
                heads.add(new PlayerTracker.HeadData(display, pos, uuid, teammate, alive));
            }
        }

        //long lastRound = Initialization.getInstance().getManager().getCmData().getLastRound();

        Set<UUID> currentIds = new HashSet<>();
        for (PlayerTracker.HeadData head : heads) {
            currentIds.add(head.uuid());
            playerMap.computeIfAbsent(head.uuid(), k -> new CMPlayer(head.display(), head.teammate(), head.alive()))
                    .update(
                            head.teammate(),
                            head.alive()
                    );
        }

        playerMap.keySet().retainAll(currentIds);
    }

    @Override
    public String getName() {
        return "CherryPizza";
    }

    @Override
    public boolean matches(String address) {
        return address != null && address.toLowerCase().contains("cherry.pizza");
    }

    @Override
    public String getHeadPattern() {
        return HEAD_PATTERN;
    }

    @Override
    public Set<String> getBodyPartPatterns() {
        return BODY_PART_PATTERNS;
    }

    @Override
    public String getPartTypeByPattern(String pattern) {
        if (pattern == null) return null;
        String type = PATTERN_TYPES.get(pattern);
        if (type != null) return type;
        for (Map.Entry<String, String> entry : PATTERN_TYPES.entrySet()) {
            if (pattern.contains(entry.getKey()) || entry.getKey().contains(pattern)) {
                return entry.getValue();
            }
        }
        return null;
    }

    @Override
    public String getCtFingerprint() {
        return CT_FINGERPRINT;
    }

    @Override
    public String getTFingerprint() {
        return T_FINGERPRINT;
    }

    @Override
    public String getScopeFingerprint() {
        return SCOPE_FINGERPRINT;
    }

    @Override
    public String getNoAmmoFingerprint() {
        return NO_AMMO_FINGERPRINT;
    }

    @Override
    public Set<String> getBombPlantedFingerprints() {
        return BOMB_PLANTED_FINGERPRINTS;
    }

    @Override
    public String getBloodFingerprint() {
        return "\"from\":[0.0,0.0,8.0],\"to\":[16.0,16.0,8.0],\"faces\":{\"north\":{\"texture\":\"#hole\"";
    }

    @Override
    public String getBombDefusedFingerprint() {
        return null;
    }

    @Override
    public float getRecoilFactor() {
        return DebugCommand.RECOIL_FACTOR == Integer.MIN_VALUE ? 0.35f : DebugCommand.RECOIL_FACTOR;
    }
}
