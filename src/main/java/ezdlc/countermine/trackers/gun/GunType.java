package ezdlc.countermine.trackers.gun;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;

@Getter
public enum GunType {
    ZEUS_X27(Category.PISTOL, "[7.8710938, 8.120313, 7.750781]", "[7.8710938,8.120313,7.750781]"),
    GLOCK_18(Category.PISTOL, "[7.125, 9.0, 1.875]", "[7.890625,8.625,7.5390625]", /* bigcraft */ "[7.941406,7.957031,8.046875]"),
    DUAL_BERETTAS(Category.PISTOL, "[7.25, 9.0, 9.625]", "[7.25, 10.0, 11.625]", "[7.9921875,8.035295,7.947069]"),
    TEC_9(Category.PISTOL, "[7.39216, 8.6672, 5.678]", "[7.9014006,7.9313436,7.4655375]"),
    REVOLVER_R8(Category.PISTOL, "[7.5, 11.65625, 6.28125]", "[7.9828124,8.306997,7.858203]"),
    DESERT_EAGLE(Category.PISTOL, "[7.125, 9.75, 0.0]", "[7.964078,7.910195,7.9068274]"),
    P2000(Category.PISTOL, "[7.8875, 8.05625, 7.521875]", "[7.8875,8.05625,7.521875]"),
    P250(Category.PISTOL, "[7.375, 10.0, 0.875]", "[7.90625,8.7265625,7.4765625]"),
    CZ75_AUTO(Category.PISTOL, "[7.5, 9.75, 5.25]", "[7.9609375,7.8171563,7.846677]"),
    USP_S(Category.PISTOL, "[7.375, 9.0, 3.75]", "[7.9609375,7.8632812,7.2109375]"),
    FIVE_SEVEN(Category.PISTOL, "[7.2, 9.06449, 6.57695]", "[7.8332725,8.16243,8.289425]"),

    NOVA(Category.SHOTGUN, "[7.8125, 8.5625, 7.375]", "[7.876953,8.8671875,7.2031245]"),
    XM1014(Category.SHOTGUN, "[7.53125, 9.0, 7.0]", "[8.035156,7.982422,7.765625]"),
    SAWED_OFF(Category.SHOTGUN, "[7.5625, 8.0, 9.0]", "[7.9589844,7.9281445,8.558795]"),
    MAG_7(Category.SHOTGUN, "[7.2, 9.21639, 5.43644]", "[7.95,7.820902,7.2091093]"),

    P90(Category.SMG, "[7.34375, 7.71875, 8.6875]", "[7.979536,7.9806643,7.695694]"),
    MP7(Category.SMG, "[7.375, 4.5, 9.125]", "[7.8903127,7.9634376,7.9360156]"),
    MP9(Category.SMG, "[7.5, 10.0, -0.84375]", "[7.5,10.0,-0.84375]", "[8.0,7.9726562,7.9453125]"),
    UMP_45(Category.SMG, "[7.4375, 9.125, 0.0]", "[7.9635477,7.848195,7.835368]"),
    MP5_SD(Category.SMG, "[7.25, 9.75, -6.0]", "[8.270114,7.8639474,7.7379684]"),
    BISON(Category.SMG, "[7.5, 7.0, 10.25]", "[7.8375783,8.205734,7.9675155]"),
    MAC_10(Category.SMG, "[7.625, 8.0, 8.75]", "[7.9671874,7.900976,7.7196875]"),

    M249(Category.MACHINE_GUN, "[7.5, 7.0, 11.875]", "[7.95875,8.009085,7.86578]"),
    NEGEV(Category.MACHINE_GUN, "[7.25, 7.25, 8.625]", "[8.0,7.9994755,7.798379]"),

    GALIL(Category.RIFLE, "[7.375, 9.0, 5.375]", "[7.9557033,8.013922,7.6004844]"),
    AK_47(Category.RIFLE, "[7.375, 7.875, 5.25]", "[7.9427032,8.098794,7.774212]"),
    SG_553(Category.RIFLE, "[7.625, 6.625, 12.375]", "[7.963838,7.986906,7.90086]"),
    FAMAS(Category.RIFLE, "[7.25, 7.0, -0.375]", "[7.964626,7.909974,7.924533]"),
    M4A1_S(Category.RIFLE, "[7.4375, 7.25, 9.25]", "[7.876953,8.905273,6.5351562]"),
    M4A4(Category.RIFLE, "[7.25, 7.625, 6.75]", "[7.9441404,8.008214,7.868614]"),
    AUG(Category.RIFLE, "[7.5, 8.0, 4.375]", "[7.8666706,7.997482,6.9617968]"),

    SSG_08(Category.SNIPER, "[7.4375, 8.0, 0.0]", "[7.9546523,7.9372106,7.874422]"),
    AWP(Category.SNIPER, "[7.375, 7.0, 3.5]", "[7.8212094,8.770175,6.8447375]"),
    SCAR_20(Category.SNIPER, "[7.5, 8.625, 2.375]", "[7.9648438,7.976748,7.928454]"),
    G3SG1(Category.SNIPER, "[7.625, 9.0, -3.2475]", "[7.967656,7.973047,7.617481]"),

    HE_GRENADE(Category.GRENADE, "[4.5, 4.0, 4.75]", "[7.8841467,7.8239713,7.9240227]"),
    SMOKE(Category.GRENADE, "[5.25, 0.0, 5.5]", "[7.9067655,7.5739365,7.9586043]"),
    T_MOLOTOV(Category.GRENADE, "[6.75, 20.0, 4.0]", "[7.8818755,7.4881277,7.8818727]"),
    CT_MOLOTOV(Category.GRENADE, "[5.25, 0.0, 5.5]", "[7.9067655,7.5739365,7.9586043]"),
    FLASHBANG(Category.GRENADE, "[5.5, 0.0, 5.75]", "[7.9163337,7.6648617,7.965962]"),
    DECOY(Category.GRENADE, "[5.5, 0.0, 5.75]", "[7.9163337,7.6648617,7.965962]"),

    T_KNIFE(Category.KNIFE, "[7.9921875,7.8046875,7.936262]"),
    CT_KNIFE(Category.KNIFE, "[7.992189,7.8019433,7.9378347]"),
    BUTTERFLY(Category.KNIFE, "[7.999919,8.466893,8.245419]"),
    KERAMBIT(Category.KNIFE, "[7.9640546,7.3886566,7.935692]"),
    M9(Category.KNIFE, "[7.9853992,8.280779,8.017008]"),
    SKELETON(Category.KNIFE, "[7.9996877,8.072762,8.03125]"),

    BOMB(Category.OTHER, "[7.9433594,8.0625,7.857422]"),
    GRAFFITI(Category.OTHER, "[7.899379,7.5975137,7.899379]"),

    DEFUSE_KITS(Category.OTHER, "[2.5,6.0,6.5]"),

    GLOVES(Category.GLOVES, "[7.8945312, 7.8632812, 7.8320312]", "[7.890625, 7.859375, 7.828125]", "[7.8945312,7.8632812,7.8320312]", "[7.890625,7.859375,7.828125]");

    private final Category category;
    private final String[] signatures;

    GunType(Category category, String... signatures) {
        this.category = category;
        this.signatures = signatures;
    }

    public @Nullable String getFrom() {
        return signatures != null && signatures.length > 0 ? signatures[0] : null;
    }

    public boolean isPistol() { return category == Category.PISTOL; }
    public boolean isShotgun() { return category == Category.SHOTGUN; }
    public boolean isSmg() { return category == Category.SMG; }
    public boolean isMachineGun() { return category == Category.MACHINE_GUN; }
    public boolean isRifle() { return category == Category.RIFLE; }
    public boolean isSniper() { return category == Category.SNIPER; }
    public boolean isKnife() { return category == Category.KNIFE; }
    public boolean isGrenade() { return category == Category.GRENADE; }
    public boolean isGloves() { return category == Category.GLOVES; }
    public boolean isOther() { return category == Category.OTHER; }
    public boolean isAutomatic() {
        return category == Category.MACHINE_GUN || category == Category.RIFLE || category == Category.SMG || this == CZ75_AUTO;
    }
    public boolean hasScope() {
        return category == Category.SNIPER || this == AUG || this == SG_553;
    }

    public boolean isWeapon() {
        return category == Category.PISTOL
                || category == Category.SHOTGUN
                || category == Category.SMG
                || category == Category.MACHINE_GUN
                || category == Category.RIFLE
                || category == Category.SNIPER;
    }

    public static @Nullable GunType getByJson(@Nullable String modelJson, @Nullable String parentJson) {
        if (modelJson == null && parentJson == null) return null;

        String compactModel = modelJson != null ? modelJson.replace(" ", "") : null;
        String compactParent = parentJson != null ? parentJson.replace(" ", "") : null;

        for (GunType value : values()) {
            if (value.signatures == null) continue;

            for (String sig : value.signatures) {
                if (sig == null) continue;
                String compactSig = sig.replace(" ", "");

                if (compactModel != null && (modelJson.contains(sig) || compactModel.contains(compactSig))) {
                    return value;
                }
                if (compactParent != null && (parentJson.contains(sig) || compactParent.contains(compactSig))) {
                    return value;
                }
            }
        }

        return null;
    }

    public static Set<GunType> getByCategory(Category category) {
        Set<GunType> result = EnumSet.noneOf(GunType.class);

        for (GunType value : values()) {
            if (value.category == category) result.add(value);
        }

        return result;
    }

    public static Set<GunType> getSnipers() { return getByCategory(Category.SNIPER); }
    public static Set<GunType> getPistols() { return getByCategory(Category.PISTOL); }
    public static Set<GunType> getRifles() { return getByCategory(Category.RIFLE); }
    public static Set<GunType> getGrenades() { return getByCategory(Category.GRENADE); }

    public enum Category {
        PISTOL,
        SHOTGUN,
        SMG,
        MACHINE_GUN,
        RIFLE,
        SNIPER,
        KNIFE,
        GRENADE,
        GLOVES,
        OTHER
    }
}