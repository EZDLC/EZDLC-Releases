package ezdlc.countermine.core;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.mixin.DisplayEntityAccessor;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.model.ModelHitboxCalculator;
import ezdlc.countermine.combat.PenetrationUtil;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public final class CMPlayer implements IMinecraft {
    private final UUID uuid;
    private final DisplayEntity.ItemDisplayEntity itemDisplay;

    private Vec3d pos;
    private Vec3d prevPos;
    private Vec3d lerpedPos;

    private Quaternionfc rotation;
    private Quaternionfc prevRotation;
    private Quaternionfc lerpedRotation;

    private Box lerpedHeadBox;
    private Box lerpedBodyBox;
    private Box lerpedArmsBox;
    private Box lerpedLegsBox;
    private Box lerpedFullBodyBox;

    private List<ModelHitbox> lerpedHitboxes = new ArrayList<>();
    private List<ModelHitbox> headHitboxes = new ArrayList<>();
    private List<ModelHitbox> bodyHitboxes = new ArrayList<>();
    private List<ModelHitbox> armsHitboxes = new ArrayList<>();
    private List<ModelHitbox> legsHitboxes = new ArrayList<>();

    private boolean teammate;
    private boolean alive;
    private boolean wasAlive;
    private boolean bot;

    public CMPlayer(DisplayEntity.ItemDisplayEntity itemDisplay, boolean teammate, boolean alive) {
        this.uuid = itemDisplay.getUuid();
        this.itemDisplay = itemDisplay;
        this.pos = getPos(itemDisplay);
        this.prevPos = this.pos;
        this.lerpedPos = this.pos;
        this.teammate = teammate;
        this.alive = alive;
        this.wasAlive = alive;
        updateRotation();
        this.prevRotation = this.rotation;
        this.lerpedRotation = this.rotation != null ? new Quaternionf(this.rotation) : null;
        updateLerpedBoxes();
    }

    public CMPlayer clone() {
        CMPlayer clone = new CMPlayer(this.itemDisplay, this.teammate, this.alive);
        clone.pos = this.pos;
        clone.prevPos = this.prevPos;
        clone.lerpedPos = this.lerpedPos;
        clone.rotation = this.rotation;
        clone.prevRotation = this.prevRotation;
        clone.lerpedRotation = this.lerpedRotation;
        clone.lerpedHeadBox = this.lerpedHeadBox;
        clone.lerpedBodyBox = this.lerpedBodyBox;
        clone.lerpedArmsBox = this.lerpedArmsBox;
        clone.lerpedLegsBox = this.lerpedLegsBox;
        clone.lerpedFullBodyBox = this.lerpedFullBodyBox;
        clone.lerpedHitboxes = new ArrayList<>(this.lerpedHitboxes);
        clone.headHitboxes = new ArrayList<>(this.headHitboxes);
        clone.bodyHitboxes = new ArrayList<>(this.bodyHitboxes);
        clone.armsHitboxes = new ArrayList<>(this.armsHitboxes);
        clone.legsHitboxes = new ArrayList<>(this.legsHitboxes);
        clone.teammate = this.teammate;
        clone.alive = this.alive;
        clone.wasAlive = this.wasAlive;
        clone.bot = this.bot;
        return clone;
    }

    public Vec3d getCleanPos() {
        return pos;
    }

    public Vec3d getPos() {
        return getPos(itemDisplay);
    }

    public Box getLerpedHeadBox() {
        return getRealHeadBox();
    }

    public Box getRealHeadBox() {
        if (lerpedHeadBox == null && headHitboxes.isEmpty()) updateLerpedBoxes();

        if (lerpedHeadBox != null) return lerpedHeadBox;

        if (!headHitboxes.isEmpty()) return headHitboxes.getFirst().getAabb();

        return null;
    }

    public ModelHitbox getRealHeadHitbox(boolean lerped) {
        return getHeadHitbox();
    }

    public List<ModelHitbox> getHitboxes(boolean lerped) {
        return lerpedHitboxes;
    }

    public List<ModelHitbox> getHitboxes() {
        return lerpedHitboxes;
    }

    public List<ModelHitbox> getHitboxes(String partType) {
        if ("Head".equalsIgnoreCase(partType)) return headHitboxes;
        if ("Body".equalsIgnoreCase(partType)) return bodyHitboxes;
        if ("Arms".equalsIgnoreCase(partType)) return armsHitboxes;
        if ("Legs".equalsIgnoreCase(partType)) return legsHitboxes;
        return List.of();
    }

    public ModelHitbox getHeadHitbox() {
        return headHitboxes.isEmpty() ? null : headHitboxes.get(0);
    }

    public ModelHitbox getBodyHitbox() {
        return bodyHitboxes.isEmpty() ? null : bodyHitboxes.get(0);
    }

    public ModelHitbox getTorsoHitbox() {
        return getBodyHitbox();
    }

    public ModelHitbox getArmsHitbox() {
        return armsHitboxes.isEmpty() ? null : armsHitboxes.get(0);
    }

    public ModelHitbox getLegsHitbox() {
        return legsHitboxes.isEmpty() ? null : legsHitboxes.get(0);
    }

    public Box getBodyBox() {
        return getLerpedBodyBox();
    }

    public Box getLerpedBodyBox() {
        if (lerpedBodyBox == null) updateLerpedBoxes();
        return lerpedBodyBox;
    }

    public Box getTorsoBox() {
        return getLerpedBodyBox();
    }

    public Box getArmsBox() {
        return getLerpedArmsBox();
    }

    public Box getLerpedArmsBox() {
        if (lerpedArmsBox == null) updateLerpedBoxes();
        return lerpedArmsBox;
    }

    public Box getLegsBox() {
        return getLerpedLegsBox();
    }

    public Box getLerpedLegsBox() {
        if (lerpedLegsBox == null) updateLerpedBoxes();
        return lerpedLegsBox;
    }

    public Box getFullBodyBox() {
        return getLerpedFullBodyBox();
    }

    public Box getLerpedFullBodyBox() {
        if (lerpedFullBodyBox == null) updateLerpedBoxes();
        return lerpedFullBodyBox;
    }

    public static Vec3d getPos(DisplayEntity.ItemDisplayEntity entity) {
        Vector3fc translation = ((DisplayEntityAccessor) entity).invokeGetTransformation(entity.getDataTracker()).getTranslation();
        return entity.getEntityPos().add(translation.x(), translation.y(), translation.z());
    }

    public static Vec3d getLerpedPos(DisplayEntity.ItemDisplayEntity entity, float tickDelta) {
        Vector3fc translation = ((DisplayEntityAccessor) entity).invokeGetTransformation(entity.getDataTracker()).getTranslation();
        return entity.getLerpedPos(tickDelta).add(translation.x(), translation.y(), translation.z());
    }

    public void updateLerped(float tickDelta) {
        if (itemDisplay != null) {
            this.lerpedPos = getLerpedPos(itemDisplay, tickDelta);
        } else if (prevPos != null && pos != null) {
            this.lerpedPos = new Vec3d(
                    net.minecraft.util.math.MathHelper.lerp(tickDelta, prevPos.x, pos.x),
                    net.minecraft.util.math.MathHelper.lerp(tickDelta, prevPos.y, pos.y),
                    net.minecraft.util.math.MathHelper.lerp(tickDelta, prevPos.z, pos.z)
            );
        } else if (pos != null) {
            this.lerpedPos = pos;
        }

        if (prevRotation != null && rotation != null) {
            Quaternionf q = new Quaternionf(prevRotation);
            q.slerp(rotation, tickDelta);
            this.lerpedRotation = q;
        } else if (rotation != null) {
            this.lerpedRotation = new Quaternionf(rotation);
        }

        updateLerpedBoxes();
    }

    public void updateRotation() {
        this.prevRotation = this.rotation;
        this.rotation = ((DisplayEntityAccessor) itemDisplay).invokeGetTransformation(itemDisplay.getDataTracker()).getLeftRotation();
        if (this.prevRotation == null) {
            this.prevRotation = this.rotation;
        }
    }

    public void updateLerpedBoxes() {
        List<ModelHitbox> boxes = ModelHitboxCalculator.calculateHitboxes(this, PenetrationUtil.ALL_POINTS, true);
        if (boxes.isEmpty()) return;

        this.lerpedHitboxes = boxes;

        List<ModelHitbox> heads = new ArrayList<>();
        List<ModelHitbox> bodies = new ArrayList<>();
        List<ModelHitbox> arms = new ArrayList<>();
        List<ModelHitbox> legs = new ArrayList<>();

        for (ModelHitbox h : boxes) {
            String type = h.getHitboxType();
            if ("Head".equalsIgnoreCase(type)) {
                heads.add(h);
            } else if ("Body".equalsIgnoreCase(type)) {
                bodies.add(h);
            } else if ("Arms".equalsIgnoreCase(type)) {
                arms.add(h);
            } else if ("Legs".equalsIgnoreCase(type)) {
                legs.add(h);
            }
        }

        this.headHitboxes = heads;
        this.bodyHitboxes = bodies;
        this.armsHitboxes = arms;
        this.legsHitboxes = legs;

        this.lerpedHeadBox = computeBoundingBox(heads);
        this.lerpedBodyBox = computeBoundingBox(bodies);
        this.lerpedArmsBox = computeBoundingBox(arms);
        this.lerpedLegsBox = computeBoundingBox(legs);
        this.lerpedFullBodyBox = computeBoundingBox(boxes);
    }

    private static Box computeBoundingBox(List<ModelHitbox> hitboxes) {
        if (hitboxes == null || hitboxes.isEmpty()) {
            return null;
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        boolean found = false;

        for (ModelHitbox h : hitboxes) {
            Box aabb = h.getAabb();
            if (aabb != null) {
                minX = Math.min(minX, aabb.minX);
                minY = Math.min(minY, aabb.minY);
                minZ = Math.min(minZ, aabb.minZ);
                maxX = Math.max(maxX, aabb.maxX);
                maxY = Math.max(maxY, aabb.maxY);
                maxZ = Math.max(maxZ, aabb.maxZ);
                found = true;
            }
        }
        return found ? new Box(minX, minY, minZ, maxX, maxY, maxZ) : null;
    }

    public void update(boolean newTeammate, boolean alive) {
        this.prevPos = this.pos != null ? this.pos : getPos();
        this.pos = getPos();

        var manager = Initialization.getInstance().getManager();
        boolean useNew = !manager.getServerManager().isBigCraft() || !manager.getCmData().isRoundStarted();
        this.teammate = useNew ? newTeammate : teammate;

        this.wasAlive = this.alive;
        this.alive = alive;

        updateRotation();
    }
}