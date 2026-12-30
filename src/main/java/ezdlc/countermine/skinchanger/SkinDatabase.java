package ezdlc.countermine.skinchanger;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import ezdlc.countermine.trackers.gun.GunType;
import lombok.Getter;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class SkinDatabase {

    private static final SkinDatabase INSTANCE = new SkinDatabase();

    public static SkinDatabase getInstance() {
        return INSTANCE;
    }

    @Getter
    private final List<GunSkinData> guns = new ArrayList<>();
    private final Map<String, GunSkinData> gunByKey = new HashMap<>();
    private final Map<String, GunSkinData> gunByModelId = new HashMap<>();
    private final Map<GunType, GunSkinData> gunByType = new EnumMap<>(GunType.class);
    private final Map<String, List<GunSkinData>> gunsByCategory = new HashMap<>();
    private final Map<String, SkinEntry> skinById = new HashMap<>();

    private final Map<String, GunSkinData> gunByName = new HashMap<>();

    private boolean loaded = false;

    private SkinDatabase() {
        load();
    }

    public synchronized void load() {
        if (loaded) return;
        guns.clear();
        gunByKey.clear();
        gunByModelId.clear();
        gunByType.clear();
        gunsByCategory.clear();
        skinById.clear();
        gunByName.clear();

        try (InputStream is = SkinDatabase.class.getResourceAsStream("/assets/ezdlc/skinchanger/skins_manifest.json")) {
            if (is != null) {
                Gson gson = new Gson();
                Type listType = new TypeToken<List<GunSkinData>>(){}.getType();
                List<GunSkinData> loadedList = gson.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), listType);
                if (loadedList != null) {
                    guns.addAll(loadedList);
                    for (GunSkinData g : guns) {
                        gunByKey.put(g.getKey().toLowerCase(Locale.ROOT), g);
                        if (g.getName() != null) {
                            gunByName.put(g.getName().toLowerCase(Locale.ROOT), g);
                        }
                        if (g.getBaseModelId() != null && !g.getBaseModelId().isEmpty()) {
                            gunByModelId.put(g.getBaseModelId(), g);
                        }
                        for (SkinEntry s : g.getSkins()) {
                            if (s.getId() != null && !s.getId().isEmpty()) {
                                gunByModelId.put(s.getId(), g);
                                skinById.put(s.getId(), s);
                            }
                        }
                        GunType gt = g.getMappedGunType();
                        if (gt != null && !gunByType.containsKey(gt)) {
                            gunByType.put(gt, g);
                        }
                        String cat = g.getCategory() != null ? g.getCategory().toUpperCase(Locale.ROOT) : "OTHER";
                        gunsByCategory.computeIfAbsent(cat, k -> new ArrayList<>()).add(g);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        loaded = true;
    }

    public GunSkinData getGunByKey(String key) {
        if (key == null) return null;
        return gunByKey.get(key.toLowerCase(Locale.ROOT));
    }

    public GunSkinData getGunByName(String name) {
        if (name == null || name.isEmpty()) return null;
        String clean = name.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim().toLowerCase(Locale.ROOT);
        GunSkinData direct = gunByName.get(clean);
        if (direct != null) return direct;
        if (clean.equals("перчатки") || clean.equals("перчатка") || clean.equals("gloves") || clean.equals("glove")) {
            GunSkinData glove = gunByKey.get("gloves");
            if (glove != null) return glove;
        }
        for (GunSkinData g : guns) {
            if (g.getName() == null) continue;
            String gName = g.getName().toLowerCase(Locale.ROOT);
            if (clean.equals(gName) || clean.contains(gName) || gName.contains(clean)) {
                return g;
            }
            String gKey = g.getKey().toLowerCase(Locale.ROOT);
            String normalizedClean = clean.replace(" ", "").replace("-", "").replace("_", "");
            String normalizedKey = gKey.replace("_", "");
            if (normalizedClean.contains(normalizedKey) || normalizedKey.contains(normalizedClean)) {
                return g;
            }
        }
        return null;
    }

    public GunSkinData getGunByItemStack(net.minecraft.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String name = stack.getName().getString();
        GunSkinData gun = getGunByName(name);
        if (gun != null) return gun;
        var customName = stack.get(net.minecraft.component.DataComponentTypes.CUSTOM_NAME);
        if (customName != null) {
            gun = getGunByName(customName.getString());
            if (gun != null) return gun;
        }
        var itemName = stack.get(net.minecraft.component.DataComponentTypes.ITEM_NAME);
        if (itemName != null) {
            gun = getGunByName(itemName.getString());
            if (gun != null) return gun;
        }
        return null;
    }

    public GunSkinData getGunByModelId(String modelId) {
        if (modelId == null) return null;
        String clean = modelId.replace("minecraft:", "").replace("models/item/", "").replace("item/", "");
        if (clean.endsWith(".json")) {
            clean = clean.substring(0, clean.length() - 5);
        }
        return gunByModelId.get(clean);
    }

    public GunSkinData getGunByType(GunType gunType) {
        if (gunType == null) return null;
        return gunByType.get(gunType);
    }

    public List<GunSkinData> getGunsByCategory(String category) {
        if (category == null || category.equalsIgnoreCase("ALL")) return guns;
        String key = category.toUpperCase(Locale.ROOT);
        if (key.equals("PISTOLS")) key = "PISTOL";
        if (key.equals("RIFLES")) key = "RIFLE";
        if (key.equals("SNIPERS")) key = "SNIPER";
        if (key.equals("SHOTGUNS")) key = "SHOTGUN";
        if (key.equals("HEAVY") || key.equals("MACHINE_GUNS")) key = "MACHINE_GUN";
        if (key.equals("GRENADES")) key = "GRENADE";
        if (key.equals("KNIVES")) key = "KNIFE";
        if (key.equals("GLOVES") || key.equals("GLOVE")) key = "GLOVES";
        return gunsByCategory.getOrDefault(key, Collections.emptyList());
    }

    public SkinEntry getSkinById(String id) {
        if (id == null) return null;
        return skinById.get(id);
    }
}
