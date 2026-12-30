package ezdlc.countermine.server.impl;

import ezdlc.command.impl.DebugCommand;
import ezdlc.countermine.model.ModelUtil;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.PlayerTracker;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.server.AbstractCMServer;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Listener;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.RoundEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.countermine.model.ModelHitbox;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BigCraftServer extends AbstractCMServer implements Listener {
    public static final String HEAD_PATTERN = "\"from\":[7.78906,8.0,7.78906],\"to\":[8.21094,8.42188,8.21094]";
    public static final Map<String, String> PATTERN_TYPES = Map.ofEntries(
            Map.entry(HEAD_PATTERN, "Head"),

            Map.entry("\"from\":[7.8125,7.9375,7.8828125],\"to\":[8.1875,8.234375,8.1171875]", "Body"),
            Map.entry("\"from\":[7.750977,7.985352,7.8681645],\"to\":[8.249023,8.249023,8.131836]", "Body"),
            Map.entry("\"from\":[7.9813,7.92519,8.0],\"to\":[8.0187,8.07481,8.0]", "Body"),
            Map.entry("\"from\":[7.75977,8.0,7.87695],\"to\":[8.24023,8.23438,8.12305]", "Body"),
            Map.entry("\"from\":[7.75684,8.0,7.87109],\"to\":[8.24316,8.23438,8.12305]", "Body"),
            Map.entry("\"from\":[7.73926,8.0,7.85059],\"to\":[8.26074,8.23438,8.13477]", "Body"),
            Map.entry("\"from\":[7.765625,8.0,7.8828125],\"to\":[8.234375,8.058594,8.1171875]", "Body"),
            Map.entry("\"from\":[7.8091846,8.073627,7.883125],\"to\":[7.8677783,8.258918,8.116875]", "Body"),
            Map.entry("\"from\":[7.8222656,7.7585754,7.999067],\"to\":[7.9941406,7.9929504,8.170942]", "Body"), // breast

            Map.entry("gloves", "Arms"),
            Map.entry("\"from\":[7.87988,7.82422,7.87109],\"to\":[8.06934,8.0,8.12891]", "Arms"),
            Map.entry("\"from\":[7.91602,7.97656,7.86523],\"to\":[8.12598,8.09961,8.13477]", "Arms"),
            Map.entry("\"from\":[7.93066,7.82422,7.87109],\"to\":[8.12012,8.0,8.12891]", "Arms"),
            Map.entry("\"from\":[7.87402,7.97656,7.86523],\"to\":[8.08398,8.09961,8.13477]", "Arms"),
            Map.entry("\"from\":[7.8623,7.64844,7.86816],\"to\":[8.12012,8.0,8.13477]", "Legs"),
            Map.entry("\"from\":[7.87695,7.76562,7.88281],\"to\":[8.12012,8.0,8.13477]", "Legs"),
            Map.entry("\"from\":[7.87988,7.76562,7.88281],\"to\":[8.12305,8.0,8.13477]", "Legs"),
            Map.entry("\"from\":[7.87988,7.64844,7.86816],\"to\":[8.1377,8.0,8.13477]", "Legs")
    );
    public static final Set<String> BODY_PART_PATTERNS = PATTERN_TYPES.keySet();

    public static final String CT_FINGERPRINT = "32x32_RGBA:1c4ce2b1262e90bb:ffffffffffffffff";
    public static final String T_FINGERPRINT = "32x32_RGBA:254a0ff4ce22bdd9:ffffffffffffffff";
    public static final String SCOPE_FINGERPRINT = "128x128_RGBA:63d097e7f26d66fa:ffe3c1808080c1e3";
    public static final String NO_AMMO_FINGERPRINT = "32x2_RGBA:7d0e271674199fb4:ff";

    public static final Set<String> BOMB_PLANTED_FINGERPRINTS = Set.of(
            "42x42_RGBA:5ff3e7da293eec:1cce77e3f04800", // 100
            "42x42_RGBA:47e3d842911136b2:1cce77e3f04800", // 88
            "42x42_RGBA:ef8ab77871f9c01a:1cce77e3f04800", // 75
            "42x42_RGBA:ebe6e6b8599b9b1:1cce77e3e04800", // 62
            "42x42_RGBA:c715bfb208d516d0:1cce77e3e04800" // 50
    );
    public static final String BOMB_DEFUSED_FINGERPRINT = "42x42_RGBA:566348ccbcc89749:1c8e47e3f00000";

    private final Set<UUID> deadPlayers = ConcurrentHashMap.newKeySet();
    private int maxIdEntity = Integer.MIN_VALUE;

    public BigCraftServer() {
        EventManager.register(this);
    }

    @EventHandler
    public void on(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        // commented for public version
        /*
        if (!Initialization.getInstance().getManager().getCmData().isRoundStarted()) {
            deadPlayers.clear();
            int maxId = Integer.MIN_VALUE;
            for (Entity entity : mc.world.getEntities()) {
                int id = entity.getId();
                if (id > maxId) {
                    maxId = id;
                }
            }

            maxIdEntity = maxId;
        }
         */
    }

    @EventHandler
    public void on(RoundEvent e) {
        deadPlayers.clear();
        maxIdEntity = Integer.MIN_VALUE;
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        deadPlayers.clear();
        maxIdEntity = Integer.MIN_VALUE;
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        deadPlayers.clear();
        maxIdEntity = Integer.MIN_VALUE;
    }

    @Override
    public boolean isBot(DisplayEntity.ItemDisplayEntity display) {
        if (display == null) return false;

        return false;
        // commented for public version
        //return maxIdEntity != Integer.MIN_VALUE && display.getId() > maxIdEntity;
    }

    @Override
    public boolean isHead(String modelJson, String modelId, DisplayEntity.ItemDisplayEntity display) {
        if (modelId == null || modelJson == null) return false;

        if (modelId.startsWith("cos_head_")) return true;

        String headPattern = getHeadPattern();
        return headPattern != null && modelJson.contains(headPattern);
    }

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
            if (display == null || passengers.contains(display) || isBot(display)) continue;

            ItemStack stack = display.getItemStack();
            if (stack == null || stack.isEmpty()) continue;

            Vec3d pos = display.getEntityPos();
            if (pos == null) continue;

            UUID uuid = display.getUuid();
            Boolean isHead = tracker.getHeadCache().get(uuid);

            if (isHead == null) {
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
                    boolean teammate = !Settings.getInstance().getMode().isSelected("DeathMatch") && isTeammate(pos);
                    boolean alive = isAlive(uuid, pos, teammate);
                    heads.add(new PlayerTracker.HeadData(display, pos, uuid, teammate, alive));
                }
            } else if (isHead) {
                tracker.getPartPatterns().put(uuid, getHeadPattern());
                boolean teammate = !Settings.getInstance().getMode().isSelected("DeathMatch") && isTeammate(pos);
                boolean alive = isAlive(uuid, pos, teammate);
                heads.add(new PlayerTracker.HeadData(display, pos, uuid, teammate, alive));
            }
        }

        Set<UUID> currentIds = new HashSet<>();
        for (PlayerTracker.HeadData head : heads) {
            currentIds.add(head.uuid());

            CMPlayer player = playerMap.get(head.uuid());
            if (player != null && player.isAlive() && !head.alive()) deadPlayers.add(head.uuid());

            boolean alive = !deadPlayers.contains(head.uuid()) && head.alive();

            playerMap.computeIfAbsent(head.uuid(), k -> new CMPlayer(head.display(), head.teammate(), alive))
                    .update(
                            head.teammate(),
                            alive
                    );
        }

        playerMap.keySet().retainAll(currentIds);
    }

    @Override
    public String getName() {
        return "BigCraft";
    }

    @Override
    public boolean matches(String address) {
        return address != null && address.toLowerCase().contains("bigcraft.pro");
    }

    @Override
    public boolean isAlive(UUID uuid, Vec3d pos, boolean teammate) {
        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (!cmData.isRoundStarted()) {
            deadPlayers.remove(uuid);
            return true;
        }

        if (deadPlayers.contains(uuid)) {
            return false;
        }

        PlayerTracker tracker = cmData.getPlayerTracker();

        CMPlayer player = tracker.getPlayersMap().get(uuid);
        if (player != null) {
            ModelHitbox legs = player.getLegsHitbox();
            ModelHitbox head = player.getHeadHitbox();

            if (legs != null && head != null && legs.getCenter().y > head.getCenter().y) {
                deadPlayers.add(uuid);
                return false;
            }
        }

        List<DisplayEntity.ItemDisplayEntity> list = tracker.getPlayerParts().get(uuid);
        if (list == null || list.isEmpty()) {
            return player == null || player.isAlive();
        }

        double maxY = Double.MIN_VALUE;
        double minY = Double.MAX_VALUE;

        for (var entity : list) {
            double y = CMPlayer.getPos(entity).getY();

            if (y > maxY) maxY = y;
            if (y < minY) minY = y;
        }

        boolean alive = (maxY - minY) > 0.4;
        if (!alive) deadPlayers.add(uuid);

        return alive;
    }

    @Override
    public Identifier getFontIdentifier() {
        return Identifier.of("bcs", "font/font.json");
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
    public String getBloodFingerprint() {
        return "\"from\":[0.0,0.0,8.0],\"to\":[16.0,16.0,8.0],\"faces\":{\"north\":{\"texture\":\"#hole\"";
    }

    @Override
    public Set<String> getBombPlantedFingerprints() {
        return BOMB_PLANTED_FINGERPRINTS;
    }

    @Override
    public String getBombDefusedFingerprint() {
        return BOMB_DEFUSED_FINGERPRINT;
    }

    @Override
    public Identifier parseBitmapPath(String file) {
        return Identifier.of(file).withPrefixedPath("textures/");
    }

    @Override
    public boolean supportsSkinChanger() {
        return false;
    }

    @Override
    public float getRecoilFactor() {
        return DebugCommand.RECOIL_FACTOR == Integer.MIN_VALUE ? 0.4f : DebugCommand.RECOIL_FACTOR;
    }
}
