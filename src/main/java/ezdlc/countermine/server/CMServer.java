package ezdlc.countermine.server;

import ezdlc.command.impl.DebugCommand;
import ezdlc.countermine.trackers.PlayerTracker;
import ezdlc.countermine.core.CMPlayer;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface CMServer {
    void detectPlayers(PlayerTracker tracker, Map<UUID, CMPlayer> playerMap);

    String getName();

    boolean matches(String address);

    String getHeadPattern();

    Set<String> getBodyPartPatterns();

    boolean isHead(String modelJson, String modelId, DisplayEntity.ItemDisplayEntity display);

    boolean isBodyPart(String modelJson, String modelId, DisplayEntity.ItemDisplayEntity display);

    default String getMatchedPattern(String modelJson) {
        if (modelJson == null) return null;
        String head = getHeadPattern();

        if (head != null && modelJson.contains(head)) return head;
        Set<String> body = getBodyPartPatterns();

        if (body != null) {
            for (String p : body)
                if (p != null && modelJson.contains(p)) return p;
        }

        return null;
    }

    default String getPartTypeByPattern(String pattern) {
        return null;
    }

    boolean isAlive(UUID uuid, Vec3d pos, boolean teammate);

    boolean isTeammate(Vec3d pos);

    Identifier getFontIdentifier();

    String getCtFingerprint();

    String getTFingerprint();

    String getScopeFingerprint();

    String getNoAmmoFingerprint();

    String getBloodFingerprint();

    Set<String> getBombPlantedFingerprints();

    String getBombDefusedFingerprint();

    boolean isKillChatMessage(String message);

    default boolean isBot(DisplayEntity.ItemDisplayEntity display) {
        return false;
    }

    default boolean ignoreInvalidIdentifiers() {
        return false;
    }

    default boolean supportsSkinChanger() {
        return true;
    }

    default float getRecoilFactor() {
        return DebugCommand.RECOIL_FACTOR == Integer.MIN_VALUE ? 1.0f : DebugCommand.RECOIL_FACTOR;
    }

    default Identifier parseBitmapPath(String file) {
        return file.contains(":") ? Identifier.of(file)
                : Identifier.of("minecraft", "textures/" + file);
    }
}
