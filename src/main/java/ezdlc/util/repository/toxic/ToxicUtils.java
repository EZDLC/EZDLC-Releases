package ezdlc.util.repository.toxic;

import ezdlc.util.config.impl.toxic.ToxicConfig;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

@Getter
@UtilityClass
public class ToxicUtils {
    @Getter
    private final List<ToxicTarget> targets = new CopyOnWriteArrayList<>();

    public void addTarget(String name) {
        if (!isTarget(name)) {
            targets.add(new ToxicTarget(name));
        }
    }

    public void addTargetAndSave(String name) {
        addTarget(name);
        ToxicConfig.getInstance().save();
    }

    public void removeTarget(String name) {
        targets.removeIf(target -> target.getName().equalsIgnoreCase(name));
    }

    public void removeTargetAndSave(String name) {
        removeTarget(name);
        ToxicConfig.getInstance().save();
    }

    public boolean isTarget(Entity entity) {
        if (entity instanceof PlayerEntity player) {
            return isTarget(player.getName().getString());
        }
        return false;
    }

    public boolean isTarget(String name) {
        if (name == null || name.isBlank()) return false;
        return targets.stream().anyMatch(target -> target.getName().equalsIgnoreCase(name.trim()));
    }

    public void clear() {
        targets.clear();
    }

    public void clearAndSave() {
        clear();
        ToxicConfig.getInstance().save();
    }

    public List<String> getTargetNames() {
        return targets.stream().map(ToxicTarget::getName).collect(Collectors.toList());
    }

    public int size() {
        return targets.size();
    }

    public void setTargets(List<String> names) {
        targets.clear();
        for (String name : names) {
            targets.add(new ToxicTarget(name));
        }
    }
}
