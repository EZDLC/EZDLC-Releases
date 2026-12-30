package ezdlc.countermine.trackers;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.model.ModelHitboxCalculator;
import ezdlc.countermine.model.ModelUtil;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.mixin.DisplayEntityAccessor;
import ezdlc.mixin.InGameHudAccessor;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.util.render.SmokeShellMesh;
import lombok.Getter;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.network.packet.s2c.play.ClearTitleS2CPacket;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;

@Getter
public final class EffectTracker implements IMinecraft {
    private static final long FIRE_PARTICLE_TTL_MS = 7100L;
    private static final int FLASH_REMAINING_OFFSET_TICKS = 5;
    private static final int DEFAULT_TITLE_FADE_IN_TICKS = 10;
    private static final int DEFAULT_TITLE_STAY_TICKS = 70;
    private static final int DEFAULT_TITLE_FADE_OUT_TICKS = 20;

    public static @Nullable EffectTracker getInstance() {
        Initialization init = Initialization.getInstance();
        return init != null && init.getManager() != null ? init.getManager().getEffectTracker() : null;
    }

    private final Map<UUID, SmokeCluster> smokeClusters = new HashMap<>();
    private final Map<UUID, Boolean> smokeEntityCache = new HashMap<>();
    private final Map<UUID, CachedSmokeHitbox> smokeHitboxCache = new HashMap<>();
    private final Set<UUID> outerSmokeEntityIds = new HashSet<>();

    private final Map<UUID, Boolean> bloodEntityCache = new HashMap<>();
    private final Map<UUID, Boolean> armsEntityCache = new HashMap<>();

    private final Map<UUID, FireCluster> fireClusters = new HashMap<>();
    private final Map<Vec3d, FireParticleEntry> fireParticleCache = new LinkedHashMap<>();

    private int tickCounter = 0;
    private long flashTime = 0L;
    private long flashEndTimeMs = 0L;
    private int flashDurationTicks = 0;
    private int titleFadeInTicks = DEFAULT_TITLE_FADE_IN_TICKS;
    private int titleStayTicks = DEFAULT_TITLE_STAY_TICKS;
    private int titleFadeOutTicks = DEFAULT_TITLE_FADE_OUT_TICKS;

    public enum FireType {
        FIRE, SOUL_FIRE
    }

    private record CachedSmokeHitbox(
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            int transformHash,
            List<ModelHitbox> hitboxes
    ) {
    }

    private record FireParticleEntry(FireType type, long timestamp) {
    }

    public EffectTracker() {
        EventManager.register(this);
    }

    public boolean isFlashed() {
        return getFlashRemainingMs() > 0L;
    }

    public long getFlashRemainingMs() {
        if (mc.inGameHud instanceof InGameHudAccessor hudAcc) {
            int titleRemainTicks = hudAcc.getTitleRemainTicks();
            if (titleRemainTicks > 0) {
                return Math.max(0, titleRemainTicks - FLASH_REMAINING_OFFSET_TICKS) * 50L;
            }
        }
        return Math.max(0L, flashEndTimeMs - System.currentTimeMillis());
    }

    public long getFlashTotalMs() {
        return Math.max(0L, flashDurationTicks * 50L);
    }

    public float getFlashProgress() {
        long total = getFlashTotalMs();
        if (total <= 0L) return 0.0f;
        return Math.max(0.0f, Math.min(1.0f, (float) getFlashRemainingMs() / (float) total));
    }

    public boolean isOuterSmokeEntity(DisplayEntity.ItemDisplayEntity entity) {
        return entity != null && outerSmokeEntityIds.contains(entity.getUuid());
    }

    public boolean isSmokeEntity(DisplayEntity.ItemDisplayEntity entity) {
        return checkDisplayModel(entity, smokeEntityCache, json -> json.contains("smoke_sprite_transparent"));
    }

    public boolean isBloodEntity(DisplayEntity.ItemDisplayEntity entity) {
        return checkDisplayModel(entity, bloodEntityCache, json -> {
            String fp = Initialization.getInstance().getManager().getServerManager().getActiveServer().getBloodFingerprint();
            return fp != null && json.contains(fp);
        });
    }

    public boolean isArmsEntity(DisplayEntity.ItemDisplayEntity entity) {
        return checkDisplayModel(entity, armsEntityCache, json -> json.contains("arms"));
    }

    private boolean checkDisplayModel(DisplayEntity.ItemDisplayEntity entity, Map<UUID, Boolean> cache, Predicate<String> matcher) {
        if (mc.player == null || entity == null) return false;

        UUID uuid = entity.getUuid();
        Boolean cached = cache.get(uuid);
        if (cached != null) return cached;

        String modelId = ModelUtil.getModelIdFromNbt(entity.getItemStack(), mc.player.getRegistryManager());
        if (modelId == null) {
            cache.put(uuid, false);
            return false;
        }

        String modelJson = ModelUtil.findHashedModel(modelId);
        if (modelJson == null) {
            cache.put(uuid, false);
            return false;
        }

        boolean matched = matcher.test(modelJson);
        cache.put(uuid, matched);
        return matched;
    }

    @EventHandler(value = Priority.HIGH)
    public void onPacket(PacketEvent e) {
        if (e.getPacket() instanceof TitleFadeS2CPacket fade) {
            titleFadeInTicks = fade.getFadeInTicks();
            titleStayTicks = fade.getStayTicks();
            titleFadeOutTicks = fade.getFadeOutTicks();
            return;
        }

        if (e.getPacket() instanceof ClearTitleS2CPacket clear) {
            flashDurationTicks = 0;
            flashEndTimeMs = 0L;
            if (clear.shouldReset()) {
                titleFadeInTicks = DEFAULT_TITLE_FADE_IN_TICKS;
                titleStayTicks = DEFAULT_TITLE_STAY_TICKS;
                titleFadeOutTicks = DEFAULT_TITLE_FADE_OUT_TICKS;
            }
            return;
        }

        if (e.getPacket() instanceof TitleS2CPacket) {
            long now = System.currentTimeMillis();
            flashTime = now;
            int totalTitleTicks = Math.max(0, titleFadeInTicks + titleStayTicks + titleFadeOutTicks);
            flashDurationTicks = Math.max(0, totalTitleTicks - FLASH_REMAINING_OFFSET_TICKS);
            flashEndTimeMs = now + flashDurationTicks * 50L;
            return;
        }

        if (!(e.getPacket() instanceof ParticleS2CPacket p)) return;

        ParticleEffect parameters = p.getParameters();
        FireType type = null;
        if (parameters.getType() == ParticleTypes.FLAME) {
            type = FireType.FIRE;
        } else if (parameters.getType() == ParticleTypes.SOUL_FIRE_FLAME) {
            type = FireType.SOUL_FIRE;
        }

        if (type == null) return;

        fireParticleCache.put(new Vec3d(p.getX(), p.getY(), p.getZ()), new FireParticleEntry(type, System.currentTimeMillis()));
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        tickCounter++;
        if (mc.inGameHud instanceof InGameHudAccessor hudAcc && hudAcc.getTitleRemainTicks() > 0) {
            int effectiveRemainTicks = Math.max(0, hudAcc.getTitleRemainTicks() - FLASH_REMAINING_OFFSET_TICKS);
            flashEndTimeMs = System.currentTimeMillis() + effectiveRemainTicks * 50L;
            if (flashDurationTicks < effectiveRemainTicks) {
                flashDurationTicks = effectiveRemainTicks;
            }
        }
        if (tickCounter % 3 == 0) {
            updateSmokeClusters();
        }
        pruneFadedSmokesWhenNotDrawing();
        updateFireClusters();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clear();
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        clear();
    }

    public void clear() {
        smokeClusters.clear();
        smokeEntityCache.clear();
        smokeHitboxCache.clear();
        outerSmokeEntityIds.clear();
        bloodEntityCache.clear();
        armsEntityCache.clear();
        fireClusters.clear();
        fireParticleCache.clear();
        tickCounter = 0;
        flashTime = 0L;
        flashEndTimeMs = 0L;
        flashDurationTicks = 0;
        titleFadeInTicks = DEFAULT_TITLE_FADE_IN_TICKS;
        titleStayTicks = DEFAULT_TITLE_STAY_TICKS;
        titleFadeOutTicks = DEFAULT_TITLE_FADE_OUT_TICKS;
    }

    private void pruneFadedSmokesWhenNotDrawing() {
        NoRender noRender = NoRender.getInstance();
        boolean drawingSmoke = noRender != null
                && noRender.isState()
                && noRender.getRemoveSmoke().isValue()
                && noRender.getDrawSmoke().isValue();
        if (!drawingSmoke) {
            smokeClusters.entrySet().removeIf(entry -> entry.getValue().isFading());
        }
    }

    private List<ModelHitbox> getCachedSmokeHitboxes(DisplayEntity.ItemDisplayEntity entity) {
        UUID id = entity.getUuid();
        Vec3d pos = entity.getEntityPos();
        float yaw = entity.getYaw();
        float pitch = entity.getPitch();
        AffineTransformation transform = ((DisplayEntityAccessor) entity).invokeGetTransformation(entity.getDataTracker());
        int transformHash = transform != null ? transform.hashCode() : 0;

        CachedSmokeHitbox cached = smokeHitboxCache.get(id);
        if (cached != null
                && Math.abs(cached.x() - pos.x) < 1e-4
                && Math.abs(cached.y() - pos.y) < 1e-4
                && Math.abs(cached.z() - pos.z) < 1e-4
                && Math.abs(cached.yaw() - yaw) < 1e-3f
                && Math.abs(cached.pitch() - pitch) < 1e-3f
                && cached.transformHash() == transformHash) {
            return cached.hitboxes();
        }

        List<ModelHitbox> computed = ModelHitboxCalculator.calculateHitboxesForDisplay(entity, false);
        List<ModelHitbox> safe = computed != null ? computed : List.of();
        smokeHitboxCache.put(id, new CachedSmokeHitbox(pos.x, pos.y, pos.z, yaw, pitch, transformHash, safe));
        return safe;
    }

    private void updateSmokeClusters() {
        var center = mc.player.getBlockPos();
        Box area = new Box(center).expand(100);

        List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(
                DisplayEntity.ItemDisplayEntity.class, area
        );

        List<DisplayEntity.ItemDisplayEntity> allSmokes = new ArrayList<>();
        Set<UUID> aliveSmokeIds = new HashSet<>();
        for (DisplayEntity.ItemDisplayEntity display : displays) {
            if (isSmokeEntity(display)) {
                allSmokes.add(display);
                aliveSmokeIds.add(display.getUuid());
            }
        }

        if (allSmokes.isEmpty()) {
            smokeHitboxCache.clear();
            outerSmokeEntityIds.clear();
            for (SmokeCluster cluster : smokeClusters.values()) {
                cluster.startFading();
            }
            return;
        }

        smokeHitboxCache.keySet().retainAll(aliveSmokeIds);

        Map<UUID, List<ModelHitbox>> frameHitboxes = new HashMap<>(allSmokes.size());
        for (DisplayEntity.ItemDisplayEntity smoke : allSmokes) {
            frameHitboxes.put(smoke.getUuid(), getCachedSmokeHitboxes(smoke));
        }

        Set<DisplayEntity.ItemDisplayEntity> processedEntities = new HashSet<>();
        Set<UUID> activeClusterIds = new HashSet<>();
        outerSmokeEntityIds.clear();

        for (DisplayEntity.ItemDisplayEntity smoke : allSmokes) {
            if (processedEntities.contains(smoke)) continue;

            List<DisplayEntity.ItemDisplayEntity> clusterEntities = findConnectedSmokes(smoke, allSmokes);
            if (clusterEntities.isEmpty()) continue;

            processedEntities.addAll(clusterEntities);

            Vec3d clusterCenter = calculateCenter(clusterEntities);
            UUID clusterId = findMatchingClusterId(clusterEntities, clusterCenter);

            SmokeCluster existing = smokeClusters.get(clusterId);
            if (existing != null) {
                existing.update(clusterCenter, clusterEntities, frameHitboxes);
                activeClusterIds.add(clusterId);
                outerSmokeEntityIds.addAll(existing.getOuterEntityIds());
            } else {
                SmokeCluster newCluster = new SmokeCluster(clusterId, clusterCenter, clusterEntities, frameHitboxes);
                smokeClusters.put(clusterId, newCluster);
                activeClusterIds.add(clusterId);
                outerSmokeEntityIds.addAll(newCluster.getOuterEntityIds());
            }
        }

        for (var entry : smokeClusters.entrySet()) {
            if (!activeClusterIds.contains(entry.getKey())) {
                entry.getValue().startFading();
            }
        }
    }

    private UUID findMatchingClusterId(List<DisplayEntity.ItemDisplayEntity> clusterEntities, Vec3d clusterCenter) {
        Set<UUID> entityUuids = new HashSet<>();
        for (DisplayEntity.ItemDisplayEntity ent : clusterEntities) {
            entityUuids.add(ent.getUuid());
        }

        for (SmokeCluster cluster : smokeClusters.values()) {
            for (DisplayEntity.ItemDisplayEntity ent : cluster.getEntities()) {
                if (entityUuids.contains(ent.getUuid())) {
                    return cluster.getId();
                }
            }
            if (cluster.getCenter().squaredDistanceTo(clusterCenter) < 9.0) {
                return cluster.getId();
            }
        }

        UUID minId = null;
        for (DisplayEntity.ItemDisplayEntity entity : clusterEntities) {
            UUID id = entity.getUuid();
            if (minId == null || id.compareTo(minId) < 0) {
                minId = id;
            }
        }
        return minId != null ? minId : UUID.randomUUID();
    }

    private List<DisplayEntity.ItemDisplayEntity> findConnectedSmokes(
            DisplayEntity.ItemDisplayEntity start,
            List<DisplayEntity.ItemDisplayEntity> allSmokes) {

        List<DisplayEntity.ItemDisplayEntity> cluster = new ArrayList<>();
        Queue<DisplayEntity.ItemDisplayEntity> queue = new LinkedList<>();
        Set<DisplayEntity.ItemDisplayEntity> visited = new HashSet<>();

        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty()) {
            DisplayEntity.ItemDisplayEntity current = queue.poll();
            cluster.add(current);

            for (DisplayEntity.ItemDisplayEntity other : allSmokes) {
                if (visited.contains(other)) continue;
                if (current.getEntityPos().squaredDistanceTo(other.getEntityPos()) <= 4.0) {
                    visited.add(other);
                    queue.add(other);
                }
            }
        }
        return cluster;
    }

    private Vec3d calculateCenter(List<DisplayEntity.ItemDisplayEntity> cluster) {
        double sumX = 0, sumY = 0, sumZ = 0;
        for (DisplayEntity.ItemDisplayEntity entity : cluster) {
            Vec3d pos = entity.getEntityPos();
            sumX += pos.x;
            sumY += pos.y;
            sumZ += pos.z;
        }
        int count = cluster.size();
        return new Vec3d(sumX / count, sumY / count, sumZ / count);
    }

    public boolean isEntityInSmoke(CMPlayer target) {
        if (mc.player == null || target == null || smokeClusters.isEmpty()) return false;

        Vec3d eyePos = mc.player.getEyePos();
        boolean checkedAny = false;

        Box headBox = target.getRealHeadBox();
        if (headBox != null) {
            checkedAny = true;
            if (!isPointBlockedBySmoke(eyePos, headBox.getCenter())) return false;
        }
        Box bodyBox = target.getLerpedBodyBox();
        if (bodyBox != null) {
            checkedAny = true;
            if (!isPointBlockedBySmoke(eyePos, bodyBox.getCenter())) return false;
        }
        Box armsBox = target.getLerpedArmsBox();
        if (armsBox != null) {
            checkedAny = true;
            if (!isPointBlockedBySmoke(eyePos, armsBox.getCenter())) return false;
        }
        Box legsBox = target.getLerpedLegsBox();
        if (legsBox != null) {
            checkedAny = true;
            if (!isPointBlockedBySmoke(eyePos, legsBox.getCenter())) return false;
        }

        if (!checkedAny) {
            Vec3d pos = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
            if (pos == null) return false;
            return isPointBlockedBySmoke(eyePos, pos.add(0, 1.0, 0));
        }

        return true;
    }

    public boolean isPointBlockedBySmoke(Vec3d eyePos, Vec3d point) {
        for (SmokeCluster cluster : smokeClusters.values()) {
            if (cluster.isFading()) continue;
            Box box = cluster.getBoundingBox();
            if (box != null && box.contains(point) && cluster.containsPoint(point)) {
                return true;
            }
        }

        for (SmokeCluster cluster : smokeClusters.values()) {
            if (cluster.isFading()) continue;
            Box box = cluster.getBoundingBox();
            if (box == null) continue;
            if (!box.contains(eyePos) && box.raycast(eyePos, point).isEmpty()) {
                continue;
            }
            if (cluster.intersectsRay(eyePos, point)) {
                return true;
            }
        }

        return false;
    }

    private void updateFireClusters() {
        long now = System.currentTimeMillis();
        fireParticleCache.entrySet().removeIf(entry ->
                now - entry.getValue().timestamp() > FIRE_PARTICLE_TTL_MS);

        if (fireParticleCache.isEmpty()) {
            if (!fireClusters.isEmpty()) fireClusters.clear();
            return;
        }

        List<Vec3d> fires = new ArrayList<>();
        List<Vec3d> soulFires = new ArrayList<>();

        for (var entry : fireParticleCache.entrySet()) {
            if (entry.getValue().type() == FireType.FIRE) {
                fires.add(entry.getKey());
            } else {
                soulFires.add(entry.getKey());
            }
        }

        Map<UUID, FireCluster> newClusters = new HashMap<>();
        clusterParticles(fires, FireType.FIRE, newClusters);
        clusterParticles(soulFires, FireType.SOUL_FIRE, newClusters);

        fireClusters.clear();
        fireClusters.putAll(newClusters);
    }

    private void clusterParticles(List<Vec3d> positions, FireType type, Map<UUID, FireCluster> outClusters) {
        if (positions.isEmpty()) return;

        Set<Vec3d> processed = new HashSet<>();
        for (Vec3d pos : positions) {
            if (processed.contains(pos)) continue;

            List<Vec3d> cluster = new ArrayList<>();
            Queue<Vec3d> queue = new LinkedList<>();
            queue.add(pos);
            processed.add(pos);

            while (!queue.isEmpty()) {
                Vec3d current = queue.poll();
                cluster.add(current);

                for (Vec3d other : positions) {
                    if (processed.contains(other)) continue;
                    if (current.squaredDistanceTo(other) <= 4.0) {
                        processed.add(other);
                        queue.add(other);
                    }
                }
            }

            if (!cluster.isEmpty()) {
                double sx = 0, sy = 0, sz = 0;
                for (Vec3d p : cluster) {
                    sx += p.x;
                    sy += p.y;
                    sz += p.z;
                }
                double invSize = 1.0 / cluster.size();
                Vec3d center = new Vec3d(sx * invSize, sy * invSize, sz * invSize);
                outClusters.put(UUID.randomUUID(), new FireCluster(type, center, cluster));
            }
        }
    }

    @Getter
    public static class SmokeCluster {
        private final UUID id;
        private Vec3d center;
        private List<DisplayEntity.ItemDisplayEntity> entities;
        private List<ModelHitbox> hitboxes = List.of();
        private Box boundingBox;
        private SmokeShellMesh mesh;
        private long lastGeometryHash;
        private final long spawnTime;
        private long fadeStartTime;
        private boolean fading;
        private float currentScale = 0.0f;
        private float currentAlpha = 0.0f;
        private float currentYScale = 1.0f;
        private float currentXzScale = 1.0f;
        private float waveWeight = 0.0f;
        private float fadeStartScale = 1.0f;
        private float fadeStartAlpha = 1.0f;
        private float fadeStartYScale = 1.0f;
        private float fadeStartXzScale = 1.0f;
        private float fadeStartWaveWeight = 0.0f;

        public SmokeCluster(
                UUID id,
                Vec3d center,
                List<DisplayEntity.ItemDisplayEntity> entities,
                Map<UUID, List<ModelHitbox>> hitboxMap
        ) {
            this.id = id;
            this.spawnTime = System.currentTimeMillis();
            this.fading = false;
            update(center, entities, hitboxMap);
        }

        public void update(
                Vec3d center,
                List<DisplayEntity.ItemDisplayEntity> entities,
                Map<UUID, List<ModelHitbox>> hitboxMap
        ) {
            this.center = center;
            this.entities = entities;
            this.fading = false;

            long hash = entities.size() * 31L;
            for (DisplayEntity.ItemDisplayEntity entity : entities) {
                UUID eid = entity.getUuid();
                List<ModelHitbox> list = hitboxMap.get(eid);
                hash ^= eid.getMostSignificantBits() * 1315423911L + eid.getLeastSignificantBits();
                hash ^= System.identityHashCode(list) * 2654435761L;
            }

            if (this.mesh != null && hash == this.lastGeometryHash) {
                return;
            }
            this.lastGeometryHash = hash;

            List<ModelHitbox> activeHitboxes = new ArrayList<>(entities.size());
            List<UUID> owners = new ArrayList<>(entities.size());

            for (DisplayEntity.ItemDisplayEntity entity : entities) {
                List<ModelHitbox> list = hitboxMap.get(entity.getUuid());
                if (list == null || list.isEmpty()) continue;

                UUID eid = entity.getUuid();
                for (ModelHitbox hb : list) {
                    activeHitboxes.add(hb);
                    owners.add(eid);
                }
            }

            this.hitboxes = activeHitboxes;
            this.boundingBox = calculateBoundingBox(entities, activeHitboxes);
            this.mesh = SmokeShellMesh.build(activeHitboxes, owners, this.boundingBox);
        }

        public Set<UUID> getOuterEntityIds() {
            return mesh != null ? mesh.getOuterEntityIds() : Set.of();
        }

        public void startFading() {
            if (!this.fading) {
                this.fading = true;
                this.fadeStartTime = System.currentTimeMillis();
                this.fadeStartScale = this.currentScale > 0.001f ? this.currentScale : 1.0f;
                this.fadeStartAlpha = this.currentAlpha > 0.001f ? this.currentAlpha : 1.0f;
                this.fadeStartYScale = this.currentYScale > 0.001f ? this.currentYScale : 1.0f;
                this.fadeStartXzScale = this.currentXzScale > 0.001f ? this.currentXzScale : 1.0f;
                this.fadeStartWaveWeight = this.waveWeight;
            }
        }

        public boolean containsPoint(Vec3d point) {
            for (ModelHitbox hitbox : hitboxes) {
                if (hitbox.contains(point)) {
                    return true;
                }
            }
            return false;
        }

        public boolean intersectsRay(Vec3d start, Vec3d end) {
            for (ModelHitbox hitbox : hitboxes) {
                if (hitbox.intersectsRayBefore(start, end, 1.0)) {
                    return true;
                }
            }
            return false;
        }

        public void updateAnimation(String animMode, float speedMultiplier) {
            long now = System.currentTimeMillis();
            float speed = Math.max(0.1f, speedMultiplier);
            float spawnDuration = 500.0f / speed;
            float fadeDuration = 450.0f / speed;

            float scale = 1.0f;
            float alpha = 1.0f;
            float yScale = 1.0f;
            float xzScale = 1.0f;
            float wave = 1.0f;

            if ("None".equals(animMode)) {
                if (fading) {
                    scale = 0.0f;
                    alpha = 0.0f;
                }
                wave = 0.0f;
            } else if (fading) {
                float p = Math.min(1.0f, Math.max(0.0f, (now - fadeStartTime) / fadeDuration));
                float smoothP = p * p * (3.0f - 2.0f * p);
                float alphaOut = 1.0f - easeOutCubic(p);

                if ("Pop".equals(animMode)) {
                    scale = fadeStartScale * (1.0f - easeInOutQuad(p));
                } else {
                    scale = fadeStartScale * (1.0f - 0.82f * smoothP);
                }
                alpha = fadeStartAlpha * alphaOut;
                yScale = fadeStartYScale * (1.0f - 0.85f * smoothP);
                xzScale = fadeStartXzScale * (1.0f - 0.45f * smoothP);
                wave = fadeStartWaveWeight * (1.0f - smoothP);
            } else {
                long elapsed = now - spawnTime;
                float spawnProgress = Math.min(1.0f, Math.max(0.0f, elapsed / spawnDuration));

                if (spawnProgress < 1.0f) {
                    if ("Breathe".equals(animMode) || "Rise".equals(animMode)) {
                        scale = easeOutCubic(spawnProgress);
                    } else {
                        scale = easeOutBack(spawnProgress);
                    }
                    alpha = Math.min(1.0f, spawnProgress * 1.4f);
                    yScale = easeOutCubic(spawnProgress);
                    xzScale = 0.45f + 0.55f * easeOutCubic(spawnProgress);
                    wave = spawnProgress;
                }

                double sec = elapsed * 0.001 * speed;
                if ("Breathe".equals(animMode)) {
                    scale *= (float) (1.0 + Math.sin(sec * 2.2) * 0.065);
                } else if ("Pulse".equals(animMode)) {
                    scale *= (float) (1.0 + Math.sin(sec * 4.5) * 0.085);
                    alpha *= (float) (0.58 + 0.42 * (0.5 + 0.5 * Math.cos(sec * 4.5)));
                }
            }

            this.currentScale = Math.max(0.0f, scale);
            this.currentAlpha = Math.max(0.0f, Math.min(1.0f, alpha));
            this.currentYScale = Math.max(0.0f, yScale);
            this.currentXzScale = Math.max(0.0f, xzScale);
            this.waveWeight = Math.max(0.0f, Math.min(1.0f, wave));
        }

        public boolean isFullyFaded(String animMode, float speedMultiplier) {
            if (!fading) return false;
            if ("None".equals(animMode)) return true;
            float fadeDuration = 450.0f / Math.max(0.1f, speedMultiplier);
            return (System.currentTimeMillis() - fadeStartTime) >= fadeDuration;
        }

        private static Box calculateBoundingBox(List<DisplayEntity.ItemDisplayEntity> entities, List<ModelHitbox> hitboxes) {
            if (!hitboxes.isEmpty()) {
                double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
                double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
                for (ModelHitbox hitbox : hitboxes) {
                    Box aabb = hitbox.getAabb();
                    if (aabb == null) continue;
                    minX = Math.min(minX, aabb.minX);
                    minY = Math.min(minY, aabb.minY);
                    minZ = Math.min(minZ, aabb.minZ);
                    maxX = Math.max(maxX, aabb.maxX);
                    maxY = Math.max(maxY, aabb.maxY);
                    maxZ = Math.max(maxZ, aabb.maxZ);
                }
                if (minX <= maxX) {
                    return new Box(minX, minY, minZ, maxX, maxY, maxZ);
                }
            }

            if (entities.isEmpty()) return new Box(0, 0, 0, 0, 0, 0);

            double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;

            for (DisplayEntity.ItemDisplayEntity entity : entities) {
                Vec3d pos = entity.getEntityPos();
                minX = Math.min(minX, pos.x - 0.1);
                minY = Math.min(minY, pos.y - 1.2);
                minZ = Math.min(minZ, pos.z - 0.1);
                maxX = Math.max(maxX, pos.x + 0.1);
                maxY = Math.max(maxY, pos.y + 0.2);
                maxZ = Math.max(maxZ, pos.z + 0.1);
            }

            return new Box(minX, minY, minZ, maxX, maxY, maxZ);
        }

        public int getEntityCount() {
            return entities.size();
        }
    }

    private static float easeOutCubic(float x) {
        return 1.0f - (float) Math.pow(1.0f - x, 3);
    }

    private static float easeInOutQuad(float x) {
        return x < 0.5f ? 2.0f * x * x : 1.0f - (float) Math.pow(-2.0f * x + 2.0f, 2) * 0.5f;
    }

    private static float easeOutBack(float x) {
        float c1 = 1.70158f;
        float c3 = c1 + 1.0f;
        return 1.0f + c3 * (float) Math.pow(x - 1.0f, 3) + c1 * (float) Math.pow(x - 1.0f, 2);
    }

    @Getter
    public static class FireCluster {
        private final FireType type;
        private final Vec3d center;
        private final Box boundingBox;
        private final int particleCount;

        public FireCluster(FireType type, Vec3d center, List<Vec3d> positions) {
            this.type = type;
            this.center = center;
            this.particleCount = positions.size();
            this.boundingBox = calculateBoundingBox(positions);
        }

        private Box calculateBoundingBox(List<Vec3d> positions) {
            double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;

            for (Vec3d pos : positions) {
                minX = Math.min(minX, pos.x - 0.3);
                minY = Math.min(minY, pos.y - 0.3);
                minZ = Math.min(minZ, pos.z - 0.3);
                maxX = Math.max(maxX, pos.x + 0.3);
                maxY = Math.max(maxY, pos.y - 1.0);
                maxZ = Math.max(maxZ, pos.z + 0.3);
            }

            return new Box(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }
}
