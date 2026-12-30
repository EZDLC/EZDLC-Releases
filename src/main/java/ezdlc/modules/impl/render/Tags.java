package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.trackers.item.ItemType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.legit.aimassist.AimAssist;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.util.Instance;
import ezdlc.util.math.Projection;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4d;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Tags extends ModuleStructure {
    private static final Box TAGS_BOX = new Box(0, 0, 0, 0, 0.6, 0);
    private static final Box PLAYER_BOTTOM_BOX = new Box(-0.33, -1.4, -0.33, 0.33, 0.5, 0.33);
    private static final Box ITEM_BOX = new Box(0, 0, 0, 0, 0.3, 0);
    private static final Identifier BOMB_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/bomb.png");
    private final Map<UUID, List<GunType>> playerGunsMap = new HashMap<>();
    private final Map<UUID, RayCacheEntry> rayCache = new HashMap<>();
    private static final long RAY_CACHE_TTL_MS = 50L;
    private static final Set<String> TAGS_POINTS = Set.of("Head");

    private static final class RayCacheEntry {
        boolean canSee;
        long canSeeTime;
        double blocks;
        long blocksTime;
    }

    public record GunTexture(Identifier id, float width, float height) {}
    public static final Map<GunType, GunTexture> GUN_TEXTURES = new EnumMap<>(GunType.class);

    static {
        registerGunTexture(GunType.ZEUS_X27, "eq_taser.png", 24, 18);
        registerGunTexture(GunType.GLOCK_18, "eq_glock.png", 25, 18);
        registerGunTexture(GunType.DUAL_BERETTAS, "eq_elite.png", 39, 18);
        registerGunTexture(GunType.TEC_9, "eq_tec9.png", 30, 18);
        registerGunTexture(GunType.REVOLVER_R8, "eq_revolver.png", 30, 18);
        registerGunTexture(GunType.DESERT_EAGLE, "eq_deagle.png", 29, 18);
        registerGunTexture(GunType.P2000, "eq_hkp2000.png", 19, 18);
        registerGunTexture(GunType.P250, "eq_p250.png", 21, 18);
        registerGunTexture(GunType.CZ75_AUTO, "eq_cz75a.png", 27, 18);
        registerGunTexture(GunType.USP_S, "eq_usp_silencer.png", 39, 18);
        registerGunTexture(GunType.FIVE_SEVEN, "eq_fiveseven.png", 22, 18);
        registerGunTexture(GunType.NOVA, "eq_nova.png", 57, 18);
        registerGunTexture(GunType.XM1014, "eq_xm1014.png", 55, 18);
        registerGunTexture(GunType.SAWED_OFF, "eq_sawedoff.png", 48, 18);
        registerGunTexture(GunType.MAG_7, "eq_mag7.png", 38, 18);
        registerGunTexture(GunType.P90, "eq_p90.png", 39, 18);
        registerGunTexture(GunType.MP7, "eq_mp7.png", 28, 18);
        registerGunTexture(GunType.MP9, "eq_mp9.png", 42, 18);
        registerGunTexture(GunType.UMP_45, "eq_ump45.png", 47, 18);
        registerGunTexture(GunType.MP5_SD, "eq_mp5sd.png", 42, 18);
        registerGunTexture(GunType.BISON, "eq_bizon.png", 51, 18);
        registerGunTexture(GunType.MAC_10, "eq_mac10.png", 25, 18);
        registerGunTexture(GunType.M249, "eq_m249.png", 55, 18);
        registerGunTexture(GunType.NEGEV, "eq_negev.png", 46, 18);
        registerGunTexture(GunType.GALIL, "eq_galilar.png", 50, 18);
        registerGunTexture(GunType.AK_47, "eq_ak47.png", 50, 18);
        registerGunTexture(GunType.SG_553, "eq_sg556.png", 50, 18);
        registerGunTexture(GunType.FAMAS, "eq_famas.png", 44, 18);
        registerGunTexture(GunType.M4A1_S, "eq_m4a1_silencer.png", 55, 18);
        registerGunTexture(GunType.M4A4, "eq_m4a1.png", 45, 18);
        registerGunTexture(GunType.AUG, "eq_aug.png", 43, 18);
        registerGunTexture(GunType.SSG_08, "eq_ssg08.png", 57, 18);
        registerGunTexture(GunType.AWP, "eq_awp.png", 62, 18);
        registerGunTexture(GunType.SCAR_20, "eq_scar20.png", 55, 18);
        registerGunTexture(GunType.G3SG1, "eq_g3sg1.png", 52, 18);

        registerGunTexture(GunType.T_MOLOTOV, "eq_molotov.png", 13, 18);
        registerGunTexture(GunType.CT_MOLOTOV, "eq_incgrenade.png", 9, 18);
        registerGunTexture(GunType.HE_GRENADE, "eq_hegrenade.png", 14, 18);
        registerGunTexture(GunType.SMOKE, "eq_smokegrenade.png", 9, 18);
        registerGunTexture(GunType.FLASHBANG, "eq_flashbang.png", 17, 18);
        registerGunTexture(GunType.DECOY, "eq_decoy.png", 16, 18);

        registerGunTexture(GunType.DEFUSE_KITS, "w_defuse_kits.png", 45, 40);
    }

    private static void registerGunTexture(GunType gun, String file, int width, int height) {
        float targetH = 10.0F;
        float targetW = Math.round((width * targetH / height) * 10.0F) / 10.0F;
        GUN_TEXTURES.put(gun, new GunTexture(Identifier.of("ezdlc", "textures/cm/guns/" + file), targetW, targetH));
    }

    private final Map<UUID, float[]> smoothTagColors = new ConcurrentHashMap<>();
    private final Map<UUID, float[]> smoothDistanceColor = new ConcurrentHashMap<>();
    private final long[] lastRenderTime = {System.currentTimeMillis()};
    private static final float[] TARGET_RED_COLOR = {1.0f, 0.0f, 0.0f};
    private static final float[] TARGET_WHITE_COLOR = {1.0f, 1.0f, 1.0f};
    private final float[] targetColorScratch = new float[3];

    BooleanSetting playerTags = new BooleanSetting("Player Tags", "Show distance and wall penetration info above enemies")
            .setValue(true);

    BooleanSetting onlyVisible = new BooleanSetting("Only Visible", "Show tags only when player is visible")
            .setValue(false).visible(playerTags::isValue);

    BooleanSetting weapons = new BooleanSetting("Weapons", "Show 2D weapon icons on ground and under players")
            .setValue(true);

    BooleanSetting bomb = new BooleanSetting("Bomb", "Show 2D icon for C4 bomb")
            .setValue(true);

    SliderSettings weaponScale = new SliderSettings("Weapon Size", "Scale multiplier for weapon icons")
            .setValue(1.0F).range(0.5F, 2.5F).visible(weapons::isValue);

    ColorSetting weaponColor = new ColorSetting("Weapon Color", "Color for weapon icons")
            .value(0xFFFFFFFF).visible(weapons::isValue);

    MultiSelectSetting pistolsFilter = new MultiSelectSetting("Pistols", "Select visible pistols")
            .value("ZEUS_X27", "GLOCK_18", "DUAL_BERETTAS", "TEC_9", "REVOLVER_R8", "DESERT_EAGLE", "P2000", "P250", "CZ75_AUTO", "USP_S", "FIVE_SEVEN")
            .selected("ZEUS_X27", "GLOCK_18", "DUAL_BERETTAS", "TEC_9", "REVOLVER_R8", "DESERT_EAGLE", "P2000", "P250", "CZ75_AUTO", "USP_S", "FIVE_SEVEN")
            .visible(weapons::isValue);

    MultiSelectSetting heavyFilter = new MultiSelectSetting("Heavy", "Select visible shotguns and machine guns")
            .value("NOVA", "XM1014", "SAWED_OFF", "MAG_7", "M249", "NEGEV")
            .selected("NOVA", "XM1014", "SAWED_OFF", "MAG_7", "M249", "NEGEV")
            .visible(weapons::isValue);

    MultiSelectSetting smgsFilter = new MultiSelectSetting("SMGs", "Select visible submachine guns")
            .value("MAC_10", "MP9", "MP7", "MP5_SD", "UMP_45", "P90", "BISON")
            .selected("MAC_10", "MP9", "MP7", "MP5_SD", "UMP_45", "P90", "BISON")
            .visible(weapons::isValue);

    MultiSelectSetting riflesFilter = new MultiSelectSetting("Rifles", "Select visible assault rifles")
            .value("GALIL", "FAMAS", "AK_47", "M4A4", "M4A1_S", "AUG", "SG_553")
            .selected("GALIL", "FAMAS", "AK_47", "M4A4", "M4A1_S", "AUG", "SG_553")
            .visible(weapons::isValue);

    MultiSelectSetting snipersFilter = new MultiSelectSetting("Snipers", "Select visible sniper rifles")
            .value("SSG_08", "AWP", "SCAR_20", "G3SG1")
            .selected("SSG_08", "AWP", "SCAR_20", "G3SG1")
            .visible(weapons::isValue);

    public static Tags getInstance() {
        return Instance.get(Tags.class);
    }

    public Tags() {
        super("Tags", "Renders player info tags and weapon icons", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("Player Tags"),
                playerTags, onlyVisible,
                new SeparatorSetting("Weapons"),
                weapons, bomb, weaponScale, weaponColor,
                pistolsFilter, heavyFilter, smgsFilter, riflesFilter, snipersFilter
        );
    }

    @Override
    public void deactivate() {
        smoothTagColors.clear();
        smoothDistanceColor.clear();
        rayCache.clear();
        playerGunsMap.clear();
    }

    private boolean isWeaponAllowed(GunType gun) {
        if (!weapons.isValue() || gun == null) return false;
        String name = gun.name();
        return switch (gun.getCategory()) {
            case PISTOL -> pistolsFilter.isSelected(name);
            case SHOTGUN, MACHINE_GUN -> heavyFilter.isSelected(name);
            case SMG -> smgsFilter.isSelected(name);
            case RIFLE -> riflesFilter.isSelected(name);
            case SNIPER -> snipersFilter.isSelected(name);
            case GRENADE -> true;
            case OTHER -> gun == GunType.DEFUSE_KITS;
            default -> false;
        };
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null || mc.world == null) return;

        float tickDelta = e.getPartialTicks();

        if (playerTags.isValue()) {
            renderPlayerTags();
        }

        if (weapons.isValue()) {
            renderWeapons(tickDelta);
        }

        if (bomb.isValue()) {
            renderBomb(tickDelta);
        }
    }

    private void renderBomb(float tickDelta) {
        ItemDetector itemDetector = Initialization.getInstance().getManager().getItemDetector();
        if (itemDetector == null) return;

        Map<DisplayEntity.ItemDisplayEntity, ItemType> items = itemDetector.getDetectedItems();
        if (items.isEmpty()) return;

        int espColor = weaponColor.getColor();
        float scale = weaponScale.getValue();

        for (Map.Entry<DisplayEntity.ItemDisplayEntity, ItemType> entry : items.entrySet()) {
            if (entry.getValue() != ItemType.BOMB) continue;
            DisplayEntity.ItemDisplayEntity entity = entry.getKey();
            if (entity == null || entity.isRemoved()) continue;

            Vec3d interpolatedPos = CMPlayer.getLerpedPos(entity, tickDelta);
            if (interpolatedPos == null) continue;

            Vector4d projected = Projection.getVector4D(interpolatedPos, ITEM_BOX);
            if (projected == null || Projection.cantSee(projected)) continue;

            float screenX = (float) projected.x;
            float screenY = (float) projected.y;
            float size = 10.0F * scale;
            float drawX = screenX - size / 2.0F;
            float drawY = screenY - size / 2.0F;

            drawLinearIconWithOutline(BOMB_TEXTURE, drawX, drawY, size, size, espColor);
        }
    }

    private void renderPlayerTags() {
        CMPlayer potentialTarget = getPotentialTarget();
        if (potentialTarget == null || !potentialTarget.isAlive() || potentialTarget.isTeammate()) return;

        boolean canSee = getCachedCanSee(potentialTarget);
        if (onlyVisible.isValue() && !canSee) return;

        Vec3d interpolatedPos = potentialTarget.getLerpedPos();
        if (interpolatedPos == null) return;

        Vector4d tag4d = Projection.getVector4D(interpolatedPos, TAGS_BOX);
        if (tag4d == null || Projection.cantSee(tag4d)) return;

        long now = System.currentTimeMillis();
        float delta = Math.min(0.1f, Math.max(0.0f, (now - lastRenderTime[0]) / 1000.0f));
        lastRenderTime[0] = now;
        drawTags(potentialTarget, Projection.centerX(tag4d), tag4d.y - 2, 5.5f, delta);
    }

    private void renderWeapons(float tickDelta) {
        ItemDetector itemDetector = Initialization.getInstance().getManager().getItemDetector();
        if (itemDetector == null) return;

        Map<DisplayEntity.ItemDisplayEntity, GunType> guns = itemDetector.getDetectedGuns();
        if (guns.isEmpty()) return;

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        List<CMPlayer> players = (cmData != null && cmData.getPlayers() != null)
                ? cmData.getPlayers()
                : Collections.emptyList();

        int espColor = weaponColor.getColor();
        float scale = weaponScale.getValue();

        if (playerGunsMap.size() > 64) {
            playerGunsMap.clear();
        } else {
            for (List<GunType> list : playerGunsMap.values()) {
                list.clear();
            }
        }

        for (Map.Entry<DisplayEntity.ItemDisplayEntity, GunType> entry : guns.entrySet()) {
            DisplayEntity.ItemDisplayEntity entity = entry.getKey();
            GunType gun = entry.getValue();

            if (entity == null || entity.isRemoved() || !isWeaponAllowed(gun)) continue;

            GunTexture gunTex = GUN_TEXTURES.get(gun);
            if (gunTex == null) continue;

            Vec3d entityPos = CMPlayer.getLerpedPos(entity, tickDelta);
            if (entityPos == null) continue;

            CMPlayer nearbyPlayer = null;
            double minPlayerDistSq = 1.0;

            for (CMPlayer player : players) {
                if (player == null || !player.isAlive()) continue;

                Vec3d pPos = player.getLerpedPos();
                if (pPos == null) continue;

                double xDiff = pPos.x - entityPos.x;
                double yDiff = pPos.y - entityPos.y;
                double zDiff = pPos.z - entityPos.z;
                double dist2d = xDiff * xDiff + zDiff * zDiff;

                if (dist2d < minPlayerDistSq && Math.abs(yDiff) < 1.5) {
                    minPlayerDistSq = dist2d;
                    nearbyPlayer = player;
                }
            }

            if (nearbyPlayer != null && !gun.isGrenade()) {
                if (!nearbyPlayer.isTeammate())
                    playerGunsMap.computeIfAbsent(nearbyPlayer.getUuid(), k -> new ArrayList<>(4)).add(gun);
            } else {
                Vector4d projected = Projection.getVector4D(entityPos, ITEM_BOX);
                if (projected == null || Projection.cantSee(projected)) continue;

                float screenX = (float) projected.x;
                float screenY = (float) projected.y;

                float width = gunTex.width() * scale;
                float height = gunTex.height() * scale;
                float drawX = screenX - width / 2.0F;
                float drawY = screenY - height / 2.0F;

                drawLinearIconWithOutline(gunTex.id(), drawX, drawY, width, height, espColor);
            }
        }

        if (!playerGunsMap.isEmpty()) {
            for (CMPlayer player : players) {
                if (player == null || !player.isAlive()) continue;

                List<GunType> attachedGuns = playerGunsMap.get(player.getUuid());
                if (attachedGuns == null || attachedGuns.isEmpty()) continue;

                Vec3d pPos = player.getLerpedPos();
                if (pPos == null) continue;

                Vector4d bottom4d = Projection.getVector4D(pPos, PLAYER_BOTTOM_BOX);
                if (bottom4d == null || Projection.cantSee(bottom4d)) continue;

                float centerX = (float) Projection.centerX(bottom4d);
                float startY = (float) bottom4d.w + 3.0F;
                float bottomY = startY;

                boolean hasKit = attachedGuns.contains(GunType.DEFUSE_KITS);
                GunTexture kitTex = hasKit ? GUN_TEXTURES.get(GunType.DEFUSE_KITS) : null;
                float kitWidth = kitTex != null ? kitTex.width() * scale : 0.0F;
                float gap = 3.0F;
                boolean kitDrawn = false;

                for (GunType gun : attachedGuns) {
                    if (gun == GunType.DEFUSE_KITS) continue;

                    GunTexture gunTex = GUN_TEXTURES.get(gun);
                    if (gunTex == null) continue;

                    float width = gunTex.width() * scale;
                    float height = gunTex.height() * scale;

                    if (kitTex != null && !kitDrawn) {
                        float totalWidth = width + gap + kitWidth;
                        float drawX = centerX - totalWidth / 2.0F;
                        drawGunTexture(gunTex, drawX, bottomY, width, height, espColor);
                        drawGunTexture(kitTex, drawX + width + gap, startY, kitWidth, kitTex.height() * scale, espColor);
                        kitDrawn = true;
                    } else {
                        float drawX = centerX - width / 2.0F;
                        drawGunTexture(gunTex, drawX, bottomY, width, height, espColor);
                    }

                    bottomY += height + 2.0F;
                }

                if (kitTex != null && !kitDrawn) {
                    float drawX = centerX - kitWidth / 2.0F;
                    drawGunTexture(kitTex, drawX, startY, kitWidth, kitTex.height() * scale, espColor);
                }
            }
        }
    }

    private void drawGunTexture(GunTexture gunTex, float drawX, float drawY, float width, float height, int color) {
        drawLinearIconWithOutline(gunTex.id(), drawX, drawY, width, height, color);
    }

    private void drawLinearIconWithOutline(Identifier id, float drawX, float drawY, float width, float height, int color) {
        int shadowCol = ColorMath.rgba(0, 0, 0, 145);
        Render2D.textureLinear(id, drawX - 0.5F, drawY, width, height, shadowCol);
        Render2D.textureLinear(id, drawX + 0.5F, drawY, width, height, shadowCol);
        Render2D.textureLinear(id, drawX, drawY - 0.5F, width, height, shadowCol);
        Render2D.textureLinear(id, drawX, drawY + 0.5F, width, height, shadowCol);
        Render2D.textureLinear(id, drawX, drawY + 0.75F, width, height, ColorMath.rgba(0, 0, 0, 85));
        Render2D.textureLinear(id, drawX, drawY, width, height, color);
    }

    private void drawTags(CMPlayer player, double centerX, double startY, float size, float deltaTime) {
        if (mc.player == null) return;

        boolean reachedMaxDistance = false;
        double distance = mc.player.getEntityPos().distanceTo(player.getPos());
        GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
        GunType heldGun = detector != null ? detector.getCurrentGun() : null;

        if (distance > Settings.getInstance().getRange(heldGun)) {
            reachedMaxDistance = true;
        }

        float[] targetDistanceColor = reachedMaxDistance
                ? TARGET_RED_COLOR
                : TARGET_WHITE_COLOR;

        float[] currentDistanceColor = smoothDistanceColor.computeIfAbsent(player.getUuid(),
                k -> new float[]{targetDistanceColor[0], targetDistanceColor[1], targetDistanceColor[2]});
        float speed = 5.0f;
        float t = 1.0f - (float) Math.exp(-speed * deltaTime);
        currentDistanceColor[0] += (targetDistanceColor[0] - currentDistanceColor[0]) * t;
        currentDistanceColor[1] += (targetDistanceColor[1] - currentDistanceColor[1]) * t;
        currentDistanceColor[2] += (targetDistanceColor[2] - currentDistanceColor[2]) * t;

        int distanceColor = (0xFF << 24) |
                ((int) (currentDistanceColor[0] * 255) << 16) |
                ((int) (currentDistanceColor[1] * 255) << 8) |
                (int) (currentDistanceColor[2] * 255);

        String distanceStr = String.format(Locale.US, "%.1fm", distance);

        double blocks = getCachedBlocksThickness(player);
        if (blocks <= 0.1) blocks = 0.1;
        String blocksStr = String.format(Locale.US, "%.1f", blocks);
        String restText = " blocks | ";

        float blocksWidth = Fonts.TEST.getWidth(blocksStr, size);
        float restWidth = Fonts.TEST.getWidth(restText, size);
        float distanceWidth = Fonts.TEST.getWidth(distanceStr, size);
        float totalWidth = blocksWidth + restWidth + distanceWidth;
        float textH = Fonts.TEST.getHeight(size);

        float padX = 5.0F;
        float padY = 2.0F;
        float pillW = totalWidth + padX * 2.0F;
        float pillH = textH + padY * 2.0F;
        float pillX = (float) centerX - pillW / 2.0F;
        float pillY = (float) startY - pillH;
        float radius = 4.0F;

        Render2D.blur(pillX, pillY, pillW, pillH, 16.0F, radius, ColorMath.rgba(0, 0, 0, 0));
        Render2D.shadow(pillX, pillY, pillW, pillH, radius, 2.5F, ColorMath.rgba(0, 0, 0, 50));
        Render2D.rect(pillX, pillY, pillW, pillH, UiColorUtils.withAlpha(UiColorUtils.getWindowBackground(), 0.48F), radius);
        Render2D.outline(pillX, pillY, pillW, pillH, 0.5F, UiColorUtils.withAlpha(UiColorUtils.getCardBorder(), 0.38F), radius);

        float posX = pillX + padX;
        float posY = pillY + padY + 0.5F;

        int targetColor = getTargetTagColor(blocks);
        int smoothColor = getSmoothedColor(player.getUuid(), targetColor, deltaTime);

        Fonts.TEST.draw(blocksStr, posX, posY, size, smoothColor);
        Fonts.TEST.draw(restText, posX + blocksWidth, posY, size, 0xFFFFFFFF);
        Fonts.TEST.draw(distanceStr, posX + blocksWidth + restWidth, posY, size, distanceColor);
    }

    private boolean getCachedCanSee(CMPlayer player) {
        long now = System.currentTimeMillis();
        RayCacheEntry entry = rayCache.computeIfAbsent(player.getUuid(), k -> new RayCacheEntry());
        if (now - entry.canSeeTime >= RAY_CACHE_TTL_MS) {
            entry.canSee = PenetrationUtil.canSeeFast(player, 0.15);
            entry.canSeeTime = now;
        }
        return entry.canSee;
    }

    private double getCachedBlocksThickness(CMPlayer player) {
        long now = System.currentTimeMillis();
        RayCacheEntry entry = rayCache.computeIfAbsent(player.getUuid(), k -> new RayCacheEntry());
        if (now - entry.blocksTime >= RAY_CACHE_TTL_MS) {
            entry.blocks = PenetrationUtil.getBlocksThickness(player, TAGS_POINTS, 0.1);
            entry.blocksTime = now;
        }
        return entry.blocks;
    }

    private int getTargetTagColor(double thickness) {
        if (thickness <= 0.1) {
            double t = thickness / 0.1;
            int r = (int) (255 * (1 - t) + 0.5);
            int g = (int) (255 * (1 - t) + 255 * t + 0.5);
            int b = (int) (255 * (1 - t) + 0.5);
            return (0xFF << 24) | (r << 16) | (g << 8) | b;
        } else if (thickness <= 1.0) {
            return 0xFF00FF00;
        } else if (thickness <= 2.0) {
            double t = thickness - 1.0;
            int r = (int) (255 * t + 0.5);
            int g = (int) (255 - 90 * t + 0.5);
            int b = 0;
            return (0xFF << 24) | (r << 16) | (g << 8) | b;
        } else if (thickness <= 3.0) {
            double t = thickness - 2.0;
            int r = 255;
            int g = (int) (165 * (1 - t) + 0.5);
            int b = 0;
            return (0xFF << 24) | (r << 16) | (g << 8) | b;
        } else {
            return 0xFFFF0000;
        }
    }

    private int getSmoothedColor(UUID uuid, int targetColor, float deltaTime) {
        float[] target = targetColorScratch;
        target[0] = ((targetColor >> 16) & 0xFF) / 255.0f;
        target[1] = ((targetColor >> 8) & 0xFF) / 255.0f;
        target[2] = (targetColor & 0xFF) / 255.0f;

        float[] current = smoothTagColors.computeIfAbsent(uuid, k -> new float[]{target[0], target[1], target[2]});
        float speed = 5.0f;
        float t = 1.0f - (float) Math.exp(-speed * deltaTime);

        current[0] += (target[0] - current[0]) * t;
        current[1] += (target[1] - current[1]) * t;
        current[2] += (target[2] - current[2]) * t;

        int r = Math.round(current[0] * 255);
        int g = Math.round(current[1] * 255);
        int b = Math.round(current[2] * 255);

        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private @Nullable CMPlayer getPotentialTarget() {
        AutoShoot autoShoot = AutoShoot.getInstance();
        AimAssist aimBot = AimAssist.getInstance();

        CMPlayer potentialTarget = null;
        if (autoShoot != null && autoShoot.isState()) {
            if (autoShoot.getCurrentTarget() != null)
                potentialTarget = autoShoot.getCurrentTarget();
            else
                potentialTarget = autoShoot.getPotentialTarget();
        }
        if (potentialTarget == null && aimBot != null && aimBot.isState()) {
            potentialTarget = aimBot.getCurrentTarget();
        }

        return potentialTarget;
    }
}
