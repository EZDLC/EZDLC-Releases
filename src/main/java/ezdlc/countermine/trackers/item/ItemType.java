package ezdlc.countermine.trackers.item;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

@Getter
public enum ItemType {
    HE_GRENADE("64x64_RGBA:b1a9060817e9624a:fefefefefefefe00", "64x64_RGBA:40895479c8d9a71d:fefefefefefefe00"),
    T_MOLOTOV("128x128_RGBA:618eaa3031287659:f0f0f0f020000000", "128x128_RGBA:7e9ee4d7feeb8e04:f0f0f0f020000000"),
    CT_MOLOTOV("64x64_RGBA:b9aef7378f9d7ba0:fefefefefafefc00", "64x64_RGBA:84076eb262b666c6:fefefefefafefc00"),
    SMOKE("64x64_RGBA:addb92879df844cb:fefefefefafefc00", "64x64_RGBA:3b44f7aeab3f2569:fefefefefafefc00"),
    FLASHBANG("64x64_RGBA:f3068c9508070f2a:fefefefafefefe00", "64x64_RGBA:acf6d7ea03a2e334:fefefefafefefe00"),
    DECOY("64x64_RGBA:3b7cbd06a8f57cc5:fefefefafefefe00", "64x64_RGBA:8a63713921d25a01:fefefefafefefe00"),
    BOMB("0.490479");

    private final String[] fingerprints;

    ItemType(String... signature) {
        this.fingerprints = signature;
    }

    public static @Nullable ItemType getBySignature(String signature) {
        for (ItemType value : values()) {
            if (Arrays.asList(value.fingerprints).contains(signature))
                return value;
        }
        return null;
    }

    public static @Nullable ItemType getByJson(@Nullable String modelJson, @Nullable String parentJson) {
        if (modelJson == null && parentJson == null) return null;

        String compactModel = modelJson != null ? modelJson.replace(" ", "") : null;
        String compactParent = parentJson != null ? parentJson.replace(" ", "") : null;

        for (ItemType value : values()) {
            if (value.fingerprints == null) continue;

            for (String sig : value.fingerprints) {
                if (sig == null || sig.contains("x") || sig.contains("_RGBA:")) continue;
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
}