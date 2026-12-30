package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import lombok.Getter;
import net.minecraft.client.render.entity.state.DisplayEntityRenderState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

import java.util.Objects;
import java.util.UUID;

@Getter
public class SmoothAnimations extends ModuleStructure {
    private static final long STALE_RESET_NANOS = 250_000_000L;
    private static final long STALE_PRUNE_NANOS = 5_000_000_000L;
    private static final long SAME_FRAME_THRESHOLD_NANOS = 100_000L;
    private static final float ZERO_SCALE_EPSILON_SQ = 1.0e-5F;
    private static final float MAX_TRANSLATION_STEP_SQ = 4.0F;
    private static final float ITEM_MODEL_SWAP_DIST_SQ = 0.04F;

    private static SmoothAnimations instance;

    public static SmoothAnimations getInstance() {
        return instance != null ? instance : (instance = Instance.get(SmoothAnimations.class));
    }

    SelectSetting targets = new SelectSetting("Targets", "Which passenger entities to smooth")
            .value("All", "Own Hands", "Others")
            .selected("All");

    BooleanSetting smoothPose = new BooleanSetting("Smooth Pose", "Interpolate display transformation")
            .setValue(true);

    BooleanSetting smoothRotation = new BooleanSetting("Smooth Rotation", "Interpolate passenger yaw and pitch")
            .setValue(true);

    SliderSettings smoothTime = new SliderSettings("Smooth Time", "Interpolation window in ms")
            .range(10, 120)
            .setValue(35);

    private final Int2ObjectOpenHashMap<InterpEntry> entries = new Int2ObjectOpenHashMap<>();
    private int cleanupCounter;

    public SmoothAnimations() {
        super("SmoothAnimations", "Smoothly interpolates passenger display entity animations", ModuleCategory.RENDER);
        settings(targets, smoothPose, smoothRotation, smoothTime);
        instance = this;
    }

    @Override
    public void activate() {
        entries.clear();
    }

    @Override
    public void deactivate() {
        entries.clear();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        entries.clear();
    }

    public void apply(DisplayEntity entity, DisplayEntityRenderState state) {
        if (!isState() || entity == null || state == null || mc.player == null) {
            return;
        }
        if (!entity.hasVehicle()) {
            return;
        }
        if (!smoothPose.isValue() && !smoothRotation.isValue()) {
            return;
        }
        if (!matchesTargetFilter(entity)) {
            return;
        }

        DisplayEntity.RenderState rawRenderState = state.displayRenderState;
        AffineTransformation targetTransform = null;
        if (smoothPose.isValue() && rawRenderState != null) {
            targetTransform = rawRenderState.transformation().interpolate(state.lerpProgress);
            if (!isFinite(targetTransform)) {
                targetTransform = null;
            }
        }

        float targetYaw = state.yaw;
        float targetPitch = state.pitch;
        Entity vehicle = entity.getVehicle();
        int vehicleId = vehicle != null ? vehicle.getId() : -1;
        Object contentKey = extractContentKey(entity);
        long now = System.nanoTime();

        maybePrune(now);

        int entityId = entity.getId();
        InterpEntry entry = entries.get(entityId);
        if (shouldSnap(entry, entity, vehicleId, contentKey, targetTransform, now)) {
            if (entry == null) {
                entry = new InterpEntry(entity.getUuid());
                entries.put(entityId, entry);
            }
            entry.reset(entity.getUuid(), entity.age, vehicleId, contentKey, targetTransform, targetYaw, targetPitch, now);
            return;
        }

        long dtNanos = now - entry.lastNanos;
        if (dtNanos >= SAME_FRAME_THRESHOLD_NANOS) {
            double dtSec = Math.min(0.1, dtNanos / 1_000_000_000.0);
            double tauSec = Math.max(0.005, smoothTime.getValue() / 1000.0);
            float alpha = MathHelper.clamp((float) (1.0 - Math.exp(-dtSec / tauSec)), 0.0F, 1.0F);

            if (targetTransform != null) {
                if (entry.smoothedTransform == null) {
                    entry.smoothedTransform = targetTransform;
                } else {
                    AffineTransformation lerped = entry.smoothedTransform.interpolate(targetTransform, alpha);
                    entry.smoothedTransform = isFinite(lerped) ? lerped : targetTransform;
                }
                entry.lastTargetTransform = targetTransform;
            } else {
                entry.smoothedTransform = null;
                entry.lastTargetTransform = null;
            }

            if (smoothRotation.isValue()) {
                entry.smoothedYaw = MathHelper.lerpAngleDegrees(alpha, entry.smoothedYaw, targetYaw);
                entry.smoothedPitch = MathHelper.lerp(alpha, entry.smoothedPitch, targetPitch);
            } else {
                entry.smoothedYaw = targetYaw;
                entry.smoothedPitch = targetPitch;
            }

            entry.lastNanos = now;
            entry.lastEntityAge = entity.age;
            entry.lastVehicleId = vehicleId;
            entry.lastContentKey = contentKey;
        }

        if (smoothPose.isValue() && rawRenderState != null && entry.smoothedTransform != null) {
            state.displayRenderState = new DisplayEntity.RenderState(
                    DisplayEntity.AbstractInterpolator.constant(entry.smoothedTransform),
                    rawRenderState.billboardConstraints(),
                    rawRenderState.brightnessOverride(),
                    rawRenderState.shadowRadius(),
                    rawRenderState.shadowStrength(),
                    rawRenderState.glowColorOverride()
            );
        }

        if (smoothRotation.isValue()) {
            state.yaw = entry.smoothedYaw;
            state.pitch = entry.smoothedPitch;
        }
    }

    private boolean matchesTargetFilter(DisplayEntity entity) {
        boolean own = entity.getVehicle() == mc.player || entity.getRootVehicle() == mc.player;
        if (targets.isSelected("Own Hands")) {
            return own;
        }
        if (targets.isSelected("Others")) {
            return !own;
        }
        return true;
    }

    private boolean shouldSnap(
            @Nullable InterpEntry entry,
            DisplayEntity entity,
            int vehicleId,
            @Nullable Object contentKey,
            @Nullable AffineTransformation targetTransform,
            long now
    ) {
        if (entry == null) {
            return true;
        }
        if (!entry.uuid.equals(entity.getUuid())) {
            return true;
        }
        if (entity.age < entry.lastEntityAge || entry.lastVehicleId != vehicleId) {
            return true;
        }
        if (now - entry.lastNanos > STALE_RESET_NANOS) {
            return true;
        }
        float distSq = 0.0F;
        if (targetTransform != null && entry.lastTargetTransform != null) {
            if (isScaleZero(entry.lastTargetTransform) != isScaleZero(targetTransform)) {
                return true;
            }
            distSq = entry.lastTargetTransform.getTranslation().distanceSquared(targetTransform.getTranslation());
            if (distSq > MAX_TRANSLATION_STEP_SQ) {
                return true;
            }
        }
        if (!Objects.equals(entry.lastContentKey, contentKey)) {
            if (entry.lastContentKey instanceof ItemKey prev && contentKey instanceof ItemKey curr) {
                if (prev.item() != curr.item() || distSq > ITEM_MODEL_SWAP_DIST_SQ) {
                    return true;
                }
            } else {
                return true;
            }
        }
        return false;
    }

    private void maybePrune(long now) {
        if (++cleanupCounter < 120 && entries.size() <= 256) {
            return;
        }
        cleanupCounter = 0;
        ObjectIterator<InterpEntry> it = entries.values().iterator();
        while (it.hasNext()) {
            InterpEntry entry = it.next();
            if (now - entry.lastNanos > STALE_PRUNE_NANOS) {
                it.remove();
            }
        }
    }

    @Nullable
    private static Object extractContentKey(DisplayEntity entity) {
        if (entity instanceof DisplayEntity.ItemDisplayEntity itemDisplay) {
            DisplayEntity.ItemDisplayEntity.Data data = itemDisplay.getData();
            ItemStack stack = data != null ? data.itemStack() : itemDisplay.getItemStack();
            if (stack == null || stack.isEmpty()) {
                return null;
            }
            return new ItemKey(
                    stack.getItem(),
                    stack.get(DataComponentTypes.ITEM_MODEL),
                    stack.get(DataComponentTypes.CUSTOM_MODEL_DATA)
            );
        }
        if (entity instanceof DisplayEntity.BlockDisplayEntity blockDisplay) {
            DisplayEntity.BlockDisplayEntity.Data data = blockDisplay.getData();
            return data != null ? data.blockState() : null;
        }
        return null;
    }

    private static boolean isScaleZero(AffineTransformation transform) {
        Vector3fc scale = transform.getScale();
        return scale.lengthSquared() < ZERO_SCALE_EPSILON_SQ;
    }

    private static boolean isFinite(AffineTransformation transform) {
        Vector3fc t = transform.getTranslation();
        Vector3fc s = transform.getScale();
        Quaternionfc lr = transform.getLeftRotation();
        Quaternionfc rr = transform.getRightRotation();
        return Float.isFinite(t.x()) && Float.isFinite(t.y()) && Float.isFinite(t.z())
                && Float.isFinite(s.x()) && Float.isFinite(s.y()) && Float.isFinite(s.z())
                && Float.isFinite(lr.x()) && Float.isFinite(lr.y()) && Float.isFinite(lr.z()) && Float.isFinite(lr.w())
                && Float.isFinite(rr.x()) && Float.isFinite(rr.y()) && Float.isFinite(rr.z()) && Float.isFinite(rr.w());
    }

    private record ItemKey(Item item, @Nullable Object itemModel, @Nullable Object customModelData) {
    }

    private static final class InterpEntry {
        UUID uuid;
        int lastEntityAge;
        int lastVehicleId;
        @Nullable Object lastContentKey;
        @Nullable AffineTransformation smoothedTransform;
        @Nullable AffineTransformation lastTargetTransform;
        float smoothedYaw;
        float smoothedPitch;
        long lastNanos;

        InterpEntry(UUID uuid) {
            this.uuid = uuid;
        }

        void reset(
                UUID uuid,
                int entityAge,
                int vehicleId,
                @Nullable Object contentKey,
                @Nullable AffineTransformation transform,
                float yaw,
                float pitch,
                long now
        ) {
            this.uuid = uuid;
            this.lastEntityAge = entityAge;
            this.lastVehicleId = vehicleId;
            this.lastContentKey = contentKey;
            this.smoothedTransform = transform;
            this.lastTargetTransform = transform;
            this.smoothedYaw = yaw;
            this.smoothedPitch = pitch;
            this.lastNanos = now;
        }
    }
}
