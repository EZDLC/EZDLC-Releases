package ezdlc.countermine.skinchanger;

import ezdlc.countermine.trackers.gun.GunType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class GunSkinData {
    private String key;
    private String gunType;
    private String name;
    private String category;
    private String baseModelId;
    private int skinsCount;
    private List<SkinEntry> skins = new ArrayList<>();

    public GunType getMappedGunType() {
        if (gunType == null || gunType.isEmpty()) return null;
        try {
            return GunType.valueOf(gunType);
        } catch (Exception e) {
            return null;
        }
    }
}
