package ezdlc.countermine.server;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.PlayerTracker;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.combat.PenetrationUtil;
import net.minecraft.block.BlockState;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public abstract class AbstractCMServer implements CMServer, IMinecraft {

    @Override
    public boolean isHead(String modelJson, String modelId, DisplayEntity.ItemDisplayEntity display) {
        if (modelJson == null) return false;

        String headPattern = getHeadPattern();
        return headPattern != null && modelJson.contains(headPattern);
    }

    @Override
    public boolean isBodyPart(String modelJson, String modelId, DisplayEntity.ItemDisplayEntity display) {
        if (modelJson == null) return false;

        Set<String> patterns = getBodyPartPatterns();
        if (patterns == null || patterns.isEmpty()) return false;

        for (String pattern : patterns) {
            if (modelJson.contains(pattern)) {
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean isTeammate(Vec3d pos) {
        if (mc == null || mc.world == null || pos == null) return false;

        Box checkArea = new Box(
                pos.getX() - 0.8, pos.getY(), pos.getZ() - 0.8,
                pos.getX() + 0.8, pos.getY() + 2.5, pos.getZ() + 0.8
        );

        List<DisplayEntity.TextDisplayEntity> texts = mc.world.getNonSpectatingEntities(
                DisplayEntity.TextDisplayEntity.class, checkArea
        );

        if (texts == null || texts.isEmpty()) return false;

        for (DisplayEntity.TextDisplayEntity display : texts) {
            if (display == null) continue;

            var data = display.getData();
            if (data == null || data.text() == null) continue;

            String text = data.text().getString();
            if (text != null && !text.trim().isEmpty()) return true;
        }

        return false;
    }

    @Override
    public boolean isAlive(UUID uuid, Vec3d pos, boolean teammate) {
        if (Settings.getInstance().getMode().isSelected("DeathMatch")) {
            return isAliveByParts(uuid);
        }
        return teammate ? checkTextDisplayExistsWithText(pos) : checkTextDisplayExistsWithoutText(pos);
    }

    private boolean isAliveByParts(UUID uuid) {
        CMData cmData = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                ? Initialization.getInstance().getManager().getCmData()
                : null;
        if (cmData == null) return true;

        PlayerTracker tracker = cmData.getPlayerTracker();
        CMPlayer player = tracker.getPlayersMap().get(uuid);
        if (player != null) {
            ModelHitbox legs = player.getLegsHitbox();
            ModelHitbox head = player.getHeadHitbox();
            if (legs != null && head != null) {
                double headY = head.getCenter().y;
                double legsY = legs.getCenter().y;
                if (legsY > headY || Math.abs(headY - legsY) <= 0.4) {
                    return false;
                }
            }
        }

        List<DisplayEntity.ItemDisplayEntity> list = tracker.getPlayerParts().get(uuid);
        if (list == null || list.isEmpty()) {
            return player == null || player.isAlive();
        }

        double maxY = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (DisplayEntity.ItemDisplayEntity entity : list) {
            double y = CMPlayer.getPos(entity).getY();
            if (y > maxY) maxY = y;
            if (y < minY) minY = y;
        }

        return (maxY - minY) > 0.4;
    }

    @Override
    public boolean isKillChatMessage(String message) {
        return message != null && message.startsWith("+$");
    }

    @Override
    public float getRecoilFactor() {
        return 1.0f;
    }

    @Override
    public Identifier getFontIdentifier() {
        return Identifier.of("glyphs", "font/font.json");
    }

    public static boolean isBoxNotInBlocks(Box box) {
        if (mc.world == null || box == null) return true;

        BlockPos min = BlockPos.ofFloored(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ);

        for (BlockPos blockPos : BlockPos.iterate(min, max)) {
            BlockState state = mc.world.getBlockState(blockPos);
            VoxelShape shape = state.getCollisionShape(mc.world, blockPos);

            if (shape.isEmpty() || !PenetrationUtil.isSolidBlockSimple(state) ) continue;

            for (Box blockBox : shape.getBoundingBoxes()) {
                Box worldBlockBox = blockBox.offset(blockPos);
                if (worldBlockBox.intersects(box)) {
                    return false;
                }
            }
        }

        return true;
    }

    private static boolean checkTextDisplayExistsWithText(Vec3d pos) {
        if (mc == null || mc.world == null || pos == null) return false;

        Box checkArea = new Box(
                pos.getX() - 0.8, pos.getY(), pos.getZ() - 0.8,
                pos.getX() + 0.8, pos.getY() + 2.5, pos.getZ() + 0.8
        );

        List<DisplayEntity.TextDisplayEntity> textDisplays = mc.world.getNonSpectatingEntities(
                DisplayEntity.TextDisplayEntity.class,
                checkArea
        );

        if (textDisplays == null || textDisplays.isEmpty()) return false;

        for (DisplayEntity.TextDisplayEntity display : textDisplays) {
            if (display == null || display.getData() == null) continue;

            String text = display.getData().text().getString();
            if (text != null && !text.trim().isEmpty()) return true;
        }

        return false;
    }

    private static boolean checkTextDisplayExistsWithoutText(Vec3d pos) {
        if (mc == null || mc.world == null || pos == null) return false;

        Box checkArea = new Box(
                pos.getX() - 0.8, pos.getY(), pos.getZ() - 0.8,
                pos.getX() + 0.8, pos.getY() + 2.5, pos.getZ() + 0.8
        );

        List<DisplayEntity.TextDisplayEntity> textDisplays = mc.world.getNonSpectatingEntities(
                DisplayEntity.TextDisplayEntity.class,
                checkArea
        );

        if (textDisplays == null || textDisplays.isEmpty()) return false;

        for (DisplayEntity.TextDisplayEntity display : textDisplays) {
            if (display == null || display.getData() == null) continue;

            String text = display.getData().text().getLiteralString();
            if (text == null || text.trim().isEmpty()) return true;
        }

        return false;
    }
}
