package ezdlc.modules.impl.render;

import ezdlc.countermine.model.ModelUtil;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.ShootEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.render.worldparticles.ParticleRenderer;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.render.Render3D;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.block.BlockState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.RaycastContext;
import net.minecraft.client.render.Camera;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BulletTracer extends ModuleStructure {
    public static BulletTracer getInstance() {
        return Instance.get(BulletTracer.class);
    }

    private final ArrayDeque<TracerLine> activeTraces = new ArrayDeque<>();
    private final ArrayDeque<Spark> activeSparks = new ArrayDeque<>();
    private long lastRenderTime = 0L;

    private final Map<Integer, Long> firstSeenMap = new ConcurrentHashMap<>();
    private final Map<DisplayEntity.ItemDisplayEntity, Long> holesToShow = new ConcurrentHashMap<>();
    private final Set<Integer> shownHoleIds = ConcurrentHashMap.newKeySet();
    private final Map<String, String> modelJsonCache = new ConcurrentHashMap<>();
    private final IntOpenHashSet checkedNonHoleIds = new IntOpenHashSet();
    private final IntOpenHashSet activeDisplayIds = new IntOpenHashSet();
    private final Quaternionf sparkCamRot = new Quaternionf();
    private final Matrix4f sparkTempMat = new Matrix4f();
    private long lastShootTime = 0L;
    private Vec3d lastShootStart = null;
    private Vec3d lastShootDir = null;
    private boolean tracerSpawnedThisShot = false;

    BooleanSetting showHoles = new BooleanSetting("Show Holes", "Show bullet holes left after shooting")
            .setValue(true);

    ColorSetting holeColor = new ColorSetting("Hole Color", "Color for bullet holes")
            .value(0xFF00FF)
            .visible(showHoles::isValue);

    BooleanSetting bulletToHole = new BooleanSetting("Server Tracer", "Direct tracer to nearest bullet hole")
            .setValue(true);

    SliderSettings tracerLifeTime = new SliderSettings("Life Time", "How long tracer is visible (in seconds)")
            .setValue(2.0F).range(1.0F, 30.0F);

    SliderSettings animationSpeed = new SliderSettings("Animation Speed", "How fast the tracer animates")
            .setValue(0.5F).range(0.2F, 1.5F);

    SliderSettings maxTracers = new SliderSettings("Max Amount", "Maximum number of tracers")
            .setValue(5.0F).range(1.0F, 30.0F);

    ColorSetting tracerColor = new ColorSetting("Tracer Color", "Color of the tracer line")
            .value(0xFF00FF);

    SliderSettings lineWidth = new SliderSettings("Line Width", "Width of the tracer line")
            .setValue(0.7F).range(0.1F, 3.0F);

    BooleanSetting glowEffect = new BooleanSetting("Glow Effect", "Add glow effect to tracers")
            .setValue(true);

    SliderSettings glowIntensity = new SliderSettings("Glow Intensity", "Strength of the glow effect")
            .setValue(1.0F).range(0.1F, 3.0F)
            .visible(() -> glowEffect.isValue());

    SliderSettings glowSize = new SliderSettings("Glow Size", "Size of the glow at the endpoint")
            .setValue(2.5F).range(0.1F, 8.0F)
            .visible(() -> glowEffect.isValue());

    SliderSettings traceDistance = new SliderSettings("Distance", "Tracer distance in blocks")
            .setValue(100.0F).range(10.0F, 100.0F);

    BooleanSetting sparks = new BooleanSetting("Sparks", "Spawn sparks on bullet impact")
            .setValue(true);

    SliderSettings sparkDelay = new SliderSettings("Spark Delay", "Ticks before sparks spawn on impact")
            .setValue(1.0F).range(1.0F, 3.0F)
            .visible(sparks::isValue);

    SliderSettings sparkAmount = new SliderSettings("Spark Amount", "Amount of sparks on impact")
            .setValue(24.0F).range(4.0F, 150.0F)
            .visible(sparks::isValue);

    public BulletTracer() {
        super("BulletTracer", "Renders visual trails for fired bullets", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("Holes"),
                showHoles, holeColor,
                new SeparatorSetting("Bullet"),
                bulletToHole, tracerLifeTime, animationSpeed, maxTracers, tracerColor, lineWidth, glowEffect, glowIntensity, glowSize, traceDistance,
                new SeparatorSetting("Impact"),
                sparks, sparkDelay, sparkAmount
        );
    }

    private record SurfaceContact(Vec3d pos, Direction side) {
    }

    private record BlockIntersection(double minT, double maxT, Direction hitSide) {
    }

    private record PenetrationTrace(Vec3d end, Direction hitSide, boolean hitSolid, List<SurfaceContact> contacts) {
    }

    private record TraceResult(Vec3d end, Direction hitSide, boolean hitBlock, List<SurfaceContact> surfaceContacts) {
    }

    private Direction getFacingFromNormal(Vec3d normal) {
        double ax = Math.abs(normal.x);
        double ay = Math.abs(normal.y);
        double az = Math.abs(normal.z);
        if (ay >= ax && ay >= az) {
            return normal.y > 0 ? Direction.UP : Direction.DOWN;
        } else if (ax >= az) {
            return normal.x > 0 ? Direction.EAST : Direction.WEST;
        } else {
            return normal.z > 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }

    private TraceResult resolveTrace(Vec3d start, Vec3d direction) {
        Vec3d dir = direction.normalize();
        boolean isZeus = Initialization.getInstance().getManager().getGunDetector().getCurrentGun() == GunType.ZEUS_X27;
        double maxDist = isZeus ? 3.0 : traceDistance.getValue();
        double maxPenetration = isZeus ? 0.0 : 1.0;

        PenetrationTrace wallTrace = traceWithPenetration(start, dir, maxDist, maxPenetration);
        return new TraceResult(wallTrace.end(), wallTrace.hitSide(), wallTrace.hitSolid(), wallTrace.contacts());
    }

    private void spawnTracer(Vec3d start, Vec3d end, Direction hitSide, boolean hitBlock, List<SurfaceContact> contacts) {
        if (!Initialization.getInstance().getManager().getCmData().isRoundStarted()) return;

        activeTraces.add(new TracerLine(start, end, hitSide, hitBlock, animationSpeed.getValue(), (int) sparkDelay.getValue()));
        while (activeTraces.size() > maxTracers.getInt()) {
            activeTraces.removeFirst();
        }

        if (sparks.isValue() && contacts != null && !contacts.isEmpty()) {
            int baseColor = tracerColor.getColorNoAlpha();
            for (SurfaceContact contact : contacts) {
                if (end.squaredDistanceTo(contact.pos()) > 0.04) {
                    spawnSurfaceSparks(contact.pos(), contact.side(), baseColor);
                }
            }
        }
    }

    private void spawnTracer(Vec3d start, Vec3d end, Direction hitSide, boolean hitBlock) {
        spawnTracer(start, end, hitSide, hitBlock, Collections.emptyList());
    }

    public boolean inFov(Vec3d pos, double fov) {
        if (mc.player == null) return false;

        Vec3d toTarget = pos.subtract(mc.player.getEyePos());
        Vec3d lookVec = AngleConnection.INSTANCE.getRotation().toVector();
        toTarget = toTarget.normalize();

        double dot = toTarget.x * lookVec.x + toTarget.y * lookVec.y + toTarget.z * lookVec.z;
        dot = Math.max(-1, Math.min(1, dot));
        double angle = Math.toDegrees(Math.acos(dot));
        return angle <= fov;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        Box area = new Box(mc.player.getBlockPos()).expand(150);

        List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(DisplayEntity.ItemDisplayEntity.class, area);
        if (displays == null || displays.isEmpty()) return;

        long now = System.currentTimeMillis();
        activeDisplayIds.clear();
        if (checkedNonHoleIds.size() > 2048) {
            checkedNonHoleIds.clear();
        }

        for (int i = 0; i < displays.size(); i++) {
            DisplayEntity.ItemDisplayEntity display = displays.get(i);
            int entityId = display.getId();
            activeDisplayIds.add(entityId);

            if (checkedNonHoleIds.contains(entityId)) continue;

            boolean alreadyHole = firstSeenMap.containsKey(entityId);
            if (!alreadyHole) {
                String modelId = ModelUtil.getModelIdFromNbt(display.getItemStack(), mc.player.getRegistryManager());
                if (modelId == null || modelId.contains("gloves") || modelId.contains("arms")) {
                    checkedNonHoleIds.add(entityId);
                    continue;
                }

                String modelJson = modelJsonCache.get(modelId);
                if (modelJson == null) {
                    modelJson = ModelUtil.findHashedModel(modelId);
                    if (modelJson != null) modelJsonCache.put(modelId, modelJson);
                }

                if (!isHole(modelId, modelJson)) {
                    checkedNonHoleIds.add(entityId);
                    continue;
                }
            } else if (shownHoleIds.contains(entityId)) {
                continue;
            }

            Long prevSeen = firstSeenMap.putIfAbsent(entityId, now);
            long firstSeen = prevSeen != null ? prevSeen : now;

            if (inFov(CMPlayer.getPos(display), 30) && firstSeen >= lastShootTime && firstSeen - lastShootTime <= 250 && !shownHoleIds.contains(entityId) && !holesToShow.containsKey(display)) {
                holesToShow.put(display, now);
                shownHoleIds.add(entityId);

                if (bulletToHole.isValue() && lastShootStart != null && !tracerSpawnedThisShot) {
                    Vec3d holePos = CMPlayer.getPos(display);
                    Vec3d toHole = holePos.subtract(lastShootStart);
                    if (toHole.lengthSquared() > 0.0001) {
                        TraceResult result = resolveTrace(lastShootStart, toHole);
                        spawnTracer(lastShootStart, result.end(), result.hitSide(), result.hitBlock(), result.surfaceContacts());
                        tracerSpawnedThisShot = true;
                    }
                }
            }
        }

        holesToShow.entrySet().removeIf(entry -> !activeDisplayIds.contains(entry.getKey().getId()) || now - entry.getValue() > 5000);
        firstSeenMap.keySet().removeIf(id -> !activeDisplayIds.contains(id));

        if (bulletToHole.isValue() && lastShootStart != null && lastShootDir != null && !tracerSpawnedThisShot) {
            if (now - lastShootTime > 200) {
                TraceResult result = resolveTrace(lastShootStart, lastShootDir);
                spawnTracer(lastShootStart, result.end(), result.hitSide(), result.hitBlock(), result.surfaceContacts());
                tracerSpawnedThisShot = true;
            }
        }

        for (TracerLine tracer : activeTraces) {
            if (tracer.tickSparkCountdown()) {
                spawnSparks(tracer.getEnd(), tracer.getHitSide(), tracerColor.getColorNoAlpha());
            }
        }

        activeSparks.removeIf(Spark::tick);
    }

    private boolean isHole(String modelId, String modelJson) {
        if (modelId == null || modelJson == null) return false;

        if (Initialization.getInstance().getManager().getServerManager().isCherryPizza()) {
            if (modelJson.contains(Initialization.getInstance().getManager().getServerManager().getActiveServer().getBloodFingerprint())) return false;
            return modelJson.contains("#hole");
        } else {
            return modelId.contains("bcs_hole");
        }
    }

    @EventHandler
    public void onShoot(ShootEvent e) {
        lastShootTime = System.currentTimeMillis();
        lastShootStart = mc.player.getEyePos();
        lastShootDir = AngleConnection.getVectorFromRotation(e.getYaw(), e.getPitch());
        tracerSpawnedThisShot = false;

        Vec3d start = mc.player.getEyePos();
        Vec3d direction = lastShootDir;

        if (!bulletToHole.isValue()) {
            TraceResult result = resolveTrace(start, direction);
            spawnTracer(start, result.end(), result.hitSide(), result.hitBlock(), result.surfaceContacts());
        }
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        long now = System.currentTimeMillis();
        if (showHoles.isValue() && !holesToShow.isEmpty()) {
            int baseHoleColor = holeColor.getColorNoAlpha();
            for (Map.Entry<DisplayEntity.ItemDisplayEntity, Long> entry : holesToShow.entrySet()) {
                long age = now - entry.getValue();
                if (age >= 5000L) continue;

                float fadeIn = Math.min(1.0f, age / 150.0f);
                float fadeOut = age > 4000L ? Math.max(0.0f, (5000L - age) / 1000.0f) : 1.0f;
                float alpha = fadeIn * fadeOut;
                if (alpha <= 0.001f) continue;

                Vec3d pos = CMPlayer.getPos(entry.getKey());
                double size = 0.05;
                Render3D.drawBox(
                        new Box(pos.x - size, pos.y - size, pos.z - size,
                                pos.x + size, pos.y + size, pos.z + size),
                        ColorUtil.multAlpha(baseHoleColor, 0.3f * alpha),
                        ColorUtil.multAlpha(baseHoleColor, alpha),
                        1.0f, false
                );
            }
        }

        float dt = lastRenderTime > 0 ? (float) ((now - lastRenderTime) / 1000.0) : 1.0f / 60.0f;
        lastRenderTime = now;
        if (dt <= 0 || dt > 0.1f) dt = 1.0f / 60.0f;

        Iterator<TracerLine> iterator = activeTraces.iterator();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();
        boolean drawGlow = false;

        while (iterator.hasNext()) {
            TracerLine tracer = iterator.next();

            tracer.update(dt);

            if (tracer.isExpired(tracerLifeTime.getInt())) {
                iterator.remove();
                continue;
            }

            int alpha = tracer.getAlpha(tracerLifeTime.getInt());
            int baseColor = tracerColor.getColorNoAlpha();
            int color = (alpha << 24) | (baseColor & 0x00FFFFFF);
            float width = lineWidth.getValue();

            Vec3d currentEnd = tracer.getCurrentEnd();
            if (tracer.getStart().squaredDistanceTo(currentEnd) > 0.0001) {
                if (glowEffect.isValue()) {
                    float glow = glowIntensity.getValue();
                    renderGlowBeam(e.getStack(), immediate, tracer.getStart(), currentEnd, baseColor, alpha / 255f, width, glow);
                    Render3D.drawLine(tracer.getStart(), currentEnd, color, width, true);
                    drawGlow = true;
                } else {
                    Render3D.drawLine(tracer.getStart(), currentEnd, color, width, true);
                }
                Render3D.LINE_NO_DEPTH.add(new Render3D.Line(null, tracer.getStart(), currentEnd, color, color, width));
            }

            if (tracer.isHitBlock() && glowEffect.isValue()) {
                float flash = tracer.getImpactFlashAlpha();
                if (flash > 0.001f) {
                    float endpointAlpha = (alpha / 255f) * flash;
                    renderEndpointGlow(e.getStack(), immediate, tracer, tracer.getEnd(), baseColor, endpointAlpha, glowSize.getValue());
                    drawGlow = true;
                }
            }
        }

        if (!activeSparks.isEmpty() && mc.gameRenderer != null && mc.gameRenderer.getCamera() != null) {
            float partialTicks = e.getPartialTicks();
            Camera camera = mc.gameRenderer.getCamera();
            Vec3d cameraPos = camera.getCameraPos();
            float camYaw = camera.getYaw();
            float camPitch = camera.getPitch();
            sparkCamRot.identity()
                    .rotationY((float) Math.toRadians(-camYaw))
                    .rotateX((float) Math.toRadians(camPitch));
            VertexConsumer glowBuffer = immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary());

            for (Spark spark : activeSparks) {
                spark.render(glowBuffer, sparkTempMat, sparkCamRot, cameraPos, partialTicks);
            }
            drawGlow = true;
        }

        if (drawGlow) {
            immediate.draw();
        }
    }

    private void renderGlowBeam(MatrixStack matrices, VertexConsumerProvider immediate, Vec3d start, Vec3d end,
                                int color, float alpha, float lineWidth, float glowIntensity) {
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        Vec3d line = end.subtract(start);
        if (line.lengthSquared() < 0.0001) return;

        Vec3d lineDir = line.normalize();
        Vec3d toCamera = cameraPos.subtract(start);
        if (toCamera.lengthSquared() < 0.0001) {
            toCamera = new Vec3d(0.0, 1.0, 0.0);
        } else {
            toCamera = toCamera.normalize();
        }

        Vec3d side = lineDir.crossProduct(toCamera);
        if (side.lengthSquared() < 0.0001) {
            side = lineDir.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        }
        if (side.lengthSquared() < 0.0001) {
            side = new Vec3d(1.0, 0.0, 0.0);
        }
        side = side.normalize();

        Vec3d up = side.crossProduct(lineDir);
        if (up.lengthSquared() < 0.0001) {
            up = new Vec3d(0.0, 1.0, 0.0);
        } else {
            up = up.normalize();
        }

        float baseWidth = Math.max(0.09f, lineWidth * 0.14f);
        float outerWidth = baseWidth * (5.2f + glowIntensity * 2.0f);
        float middleWidth = baseWidth * (2.7f + glowIntensity * 1.0f);
        float innerWidth = baseWidth * (1.25f + glowIntensity * 0.55f);

        drawBeamLayer(matrices, immediate.getBuffer(ParticleRenderer.getGlowLayer()), start, end, cameraPos, side, color, (int) (72.0F * alpha), outerWidth);
        drawBeamLayer(matrices, immediate.getBuffer(ParticleRenderer.getGlowLayer()), start, end, cameraPos, up, color, (int) (48.0F * alpha), middleWidth);
        drawBeamLayer(matrices, immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), start, end, cameraPos, side, color, (int) (210.0F * alpha), innerWidth);
        drawBeamLayer(matrices, immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), start, end, cameraPos, up, color, (int) (160.0F * alpha), innerWidth * 0.72f);
    }

    private static final Vec3d[] SURFACE_DIRECTIONS = {
            new Vec3d(1, 0, 0), new Vec3d(-1, 0, 0),
            new Vec3d(0, 1, 0), new Vec3d(0, -1, 0),
            new Vec3d(0, 0, 1), new Vec3d(0, 0, -1)
    };

    private void drawBeamLayer(MatrixStack matrices, VertexConsumer buffer, Vec3d start, Vec3d end, Vec3d cameraPos,
                               Vec3d side, int color, int alpha, float width) {
        Matrix4f mat = matrices.peek().getPositionMatrix();
        float halfW = width * 0.5f;
        float offX = (float) (side.x * halfW);
        float offY = (float) (side.y * halfW);
        float offZ = (float) (side.z * halfW);

        float sX = (float) (start.x - cameraPos.x);
        float sY = (float) (start.y - cameraPos.y);
        float sZ = (float) (start.z - cameraPos.z);

        float eX = (float) (end.x - cameraPos.x);
        float eY = (float) (end.y - cameraPos.y);
        float eZ = (float) (end.z - cameraPos.z);

        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        buffer.vertex(mat, sX + offX, sY + offY, sZ + offZ).texture(0, 0).color(r, g, b, alpha);
        buffer.vertex(mat, sX - offX, sY - offY, sZ - offZ).texture(0, 1).color(r, g, b, alpha);
        buffer.vertex(mat, eX - offX, eY - offY, eZ - offZ).texture(1, 1).color(r, g, b, alpha);
        buffer.vertex(mat, eX + offX, eY + offY, eZ + offZ).texture(1, 0).color(r, g, b, alpha);
    }

    private void renderEndpointGlow(MatrixStack matrices, VertexConsumerProvider immediate, TracerLine tracer, Vec3d endPos, int color, float alpha, float glowSize) {
        if (mc.world == null || mc.player == null) return;
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();

        float relX = (float) (endPos.x - cameraPos.x);
        float relY = (float) (endPos.y - cameraPos.y);
        float relZ = (float) (endPos.z - cameraPos.z);

        matrices.push();
        matrices.translate(relX, relY, relZ);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mc.gameRenderer.getCamera().getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.gameRenderer.getCamera().getPitch()));
        Matrix4f mat = matrices.peek().getPositionMatrix();
        float glowSizePrimary = glowSize * 0.55f;
        float glowSizeSecondary = glowSize * 0.22f;
        ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), mat, color, (int) (52.0F * alpha), glowSizePrimary);
        ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), mat, color, (int) (105.0F * alpha), glowSizeSecondary);
        matrices.pop();

        float range = Math.min(3.2f, Math.max(1.1f, glowSize * 0.35f));
        float surfaceSize = Math.min(3.0f, Math.max(0.75f, glowSize * 0.32f));

        if (tracer.cachedHits == null) {
            tracer.cachedHits = new TracerLine.EndpointHit[6];
            tracer.cachedHitCount = 0;

            for (Vec3d direction : SURFACE_DIRECTIONS) {
                Vec3d end = endPos.add(direction.multiply(range));
                BlockHitResult hit = mc.world.raycast(new RaycastContext(endPos, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
                if (hit.getType() != HitResult.Type.BLOCK) continue;
                float distance = (float) endPos.distanceTo(hit.getPos());
                float falloff = 1.0f - distance / range;
                if (falloff <= 0.0f) continue;
                Direction side = hit.getSide();
                Vec3d normal = Vec3d.of(side.getVector());
                Vec3d pos = hit.getPos().add(normal.multiply(0.012));

                TracerLine.EndpointHit eh = new TracerLine.EndpointHit();
                eh.hitX = pos.x;
                eh.hitY = pos.y;
                eh.hitZ = pos.z;
                eh.side = side;
                eh.falloff = falloff;
                tracer.cachedHits[tracer.cachedHitCount++] = eh;
            }
        }

        for (int i = 0; i < tracer.cachedHitCount; i++) {
            TracerLine.EndpointHit hit = tracer.cachedHits[i];
            float srX = (float) (hit.hitX - cameraPos.x);
            float srY = (float) (hit.hitY - cameraPos.y);
            float srZ = (float) (hit.hitZ - cameraPos.z);
            int outerAlpha = (int) (38.0f * alpha * hit.falloff * hit.falloff);
            int innerAlpha = (int) (82.0f * alpha * hit.falloff);
            matrices.push();
            matrices.translate(srX, srY, srZ);
            switch (hit.side) {
                case UP -> matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0f));
                case DOWN -> matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
                case NORTH -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f));
                case EAST -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0f));
                case WEST -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-90.0f));
                case SOUTH -> {
                }
            }
            Matrix4f smat = matrices.peek().getPositionMatrix();
            ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), smat, color, outerAlpha, surfaceSize);
            ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), smat, color, innerAlpha, surfaceSize * 0.45f);
            matrices.pop();
        }
    }

    private void spawnSparks(Vec3d impactPos, Direction hitSide, int baseColor) {
        if (!sparks.isValue()) return;

        Vec3d normal;
        if (hitSide != null) {
            normal = Vec3d.of(hitSide.getVector());
        } else if (lastShootStart != null && lastShootStart.squaredDistanceTo(impactPos) > 0.001) {
            normal = lastShootStart.subtract(impactPos).normalize();
        } else {
            normal = new Vec3d(0, 1, 0);
        }

        int count = (int) sparkAmount.getValue();
        Vec3d origin = impactPos.add(normal.multiply(0.04));

        for (int i = 0; i < count; i++) {
            double speed = 0.12 + Math.random() * 0.24;
            double spreadX = (Math.random() - 0.5) * 0.25;
            double spreadY = Math.random() * 0.20;
            double spreadZ = (Math.random() - 0.5) * 0.25;

            Vec3d vel = normal.multiply(speed).add(spreadX, spreadY, spreadZ);

            int sparkCol;
            double rand = Math.random();
            if (rand < 0.35) {
                sparkCol = 0xFFFFFF;
            } else if (rand < 0.70) {
                sparkCol = baseColor;
            } else {
                sparkCol = 0xFFFFBB;
            }

            int maxAge = 6 + (int) (Math.random() * 8);
            activeSparks.add(new Spark(origin, vel, sparkCol, maxAge, lineWidth.getValue() * 1.3f));
        }

        while (activeSparks.size() > 800) {
            activeSparks.removeFirst();
        }
    }

    private void spawnSurfaceSparks(Vec3d surfacePos, Direction hitSide, int baseColor) {
        if (!sparks.isValue()) return;

        Vec3d normal;
        if (hitSide != null) {
            normal = Vec3d.of(hitSide.getVector());
        } else if (lastShootStart != null && lastShootStart.squaredDistanceTo(surfacePos) > 0.001) {
            normal = lastShootStart.subtract(surfacePos).normalize();
        } else {
            normal = new Vec3d(0, 1, 0);
        }

        Vec3d origin = surfacePos.add(normal.multiply(0.04));
        int count = Math.min(10, Math.max(3, (int) (sparkAmount.getValue() * 0.30f)));

        for (int i = 0; i < count; i++) {
            double speed = 0.08 + Math.random() * 0.16;
            double spreadX = (Math.random() - 0.5) * 0.20;
            double spreadY = Math.random() * 0.18;
            double spreadZ = (Math.random() - 0.5) * 0.20;

            Vec3d vel = normal.multiply(speed).add(spreadX, spreadY, spreadZ);

            int sparkCol;
            double rand = Math.random();
            if (rand < 0.35) {
                sparkCol = 0xFFFFFF;
            } else if (rand < 0.70) {
                sparkCol = baseColor;
            } else {
                sparkCol = 0xFFFFBB;
            }

            int maxAge = 6 + (int) (Math.random() * 7);
            activeSparks.add(new Spark(origin, vel, sparkCol, maxAge, lineWidth.getValue() * 1.2f));
        }

        while (activeSparks.size() > 800) {
            activeSparks.removeFirst();
        }
    }

    private BlockIntersection intersectBlock(Vec3d start, Vec3d dir, double maxDistance, BlockPos pos, BlockState state,
                                             double invX, double invY, double invZ) {
        if (mc.world == null) return null;
        VoxelShape shape = state.getCollisionShape(mc.world, pos);
        if (shape == null || shape.isEmpty()) return null;

        double localStartX = start.x - pos.getX();
        double localStartY = start.y - pos.getY();
        double localStartZ = start.z - pos.getZ();

        if (shape == VoxelShapes.fullCube()) {
            double aX = -localStartX * invX;
            double bX = (1.0 - localStartX) * invX;
            double tMinX = dir.x > 0 ? aX : bX;
            double tMaxX = dir.x > 0 ? bX : aX;

            double aY = -localStartY * invY;
            double bY = (1.0 - localStartY) * invY;
            double tMinY = dir.y > 0 ? aY : bY;
            double tMaxY = dir.y > 0 ? bY : aY;

            double aZ = -localStartZ * invZ;
            double bZ = (1.0 - localStartZ) * invZ;
            double tMinZ = dir.z > 0 ? aZ : bZ;
            double tMaxZ = dir.z > 0 ? bZ : aZ;

            double t0 = Math.max(0.0, Math.max(tMinX, Math.max(tMinY, tMinZ)));
            double t1 = Math.min(maxDistance, Math.min(tMaxX, Math.min(tMaxY, tMaxZ)));

            if (t0 <= t1 && t1 > t0) {
                Direction hitSide;
                if (t0 == tMinX) {
                    hitSide = dir.x > 0 ? Direction.WEST : Direction.EAST;
                } else if (t0 == tMinY) {
                    hitSide = dir.y > 0 ? Direction.DOWN : Direction.UP;
                } else {
                    hitSide = dir.z > 0 ? Direction.NORTH : Direction.SOUTH;
                }
                return new BlockIntersection(t0, t1, hitSide);
            }
            return null;
        }

        double minT = Double.MAX_VALUE;
        double maxT = -Double.MAX_VALUE;
        Direction bestSide = null;
        boolean intersects = false;

        List<Box> boxes = shape.getBoundingBoxes();
        int boxCount = boxes.size();
        for (int i = 0; i < boxCount; i++) {
            Box box = boxes.get(i);
            double t0 = 0.0;
            double t1 = maxDistance;
            Direction boxHitSide = null;

            if (Math.abs(dir.x) > 1e-9) {
                double a = (box.minX - localStartX) * invX;
                double b = (box.maxX - localStartX) * invX;
                Direction nearSide = dir.x > 0 ? Direction.WEST : Direction.EAST;
                if (a > b) {
                    double tmp = a;
                    a = b;
                    b = tmp;
                    nearSide = dir.x > 0 ? Direction.EAST : Direction.WEST;
                }
                if (a > t0) {
                    t0 = a;
                    boxHitSide = nearSide;
                }
                t1 = Math.min(t1, b);
                if (t0 > t1) continue;
            } else if (localStartX < box.minX || localStartX > box.maxX) {
                continue;
            }

            if (Math.abs(dir.y) > 1e-9) {
                double a = (box.minY - localStartY) * invY;
                double b = (box.maxY - localStartY) * invY;
                Direction nearSide = dir.y > 0 ? Direction.DOWN : Direction.UP;
                if (a > b) {
                    double tmp = a;
                    a = b;
                    b = tmp;
                    nearSide = dir.y > 0 ? Direction.UP : Direction.DOWN;
                }
                if (a > t0) {
                    t0 = a;
                    boxHitSide = nearSide;
                }
                t1 = Math.min(t1, b);
                if (t0 > t1) continue;
            } else if (localStartY < box.minY || localStartY > box.maxY) {
                continue;
            }

            if (Math.abs(dir.z) > 1e-9) {
                double a = (box.minZ - localStartZ) * invZ;
                double b = (box.maxZ - localStartZ) * invZ;
                Direction nearSide = dir.z > 0 ? Direction.NORTH : Direction.SOUTH;
                if (a > b) {
                    double tmp = a;
                    a = b;
                    b = tmp;
                    nearSide = dir.z > 0 ? Direction.SOUTH : Direction.NORTH;
                }
                if (a > t0) {
                    t0 = a;
                    boxHitSide = nearSide;
                }
                t1 = Math.min(t1, b);
                if (t0 > t1) continue;
            } else if (localStartZ < box.minZ || localStartZ > box.maxZ) {
                continue;
            }

            if (t1 >= Math.max(0.0, t0)) {
                intersects = true;
                double entry = Math.max(0.0, t0);
                if (entry < minT) {
                    minT = entry;
                    bestSide = boxHitSide;
                }
                maxT = Math.max(maxT, t1);
            }
        }

        if (!intersects || maxT <= minT) return null;
        if (bestSide == null) {
            bestSide = getFacingFromNormal(dir.multiply(-1.0));
        }

        return new BlockIntersection(minT, Math.min(maxDistance, maxT), bestSide);
    }

    private PenetrationTrace traceWithPenetration(Vec3d start, Vec3d dir, double maxDist, double maxSolidPenetration) {
        List<SurfaceContact> contacts = new ArrayList<>();
        Vec3d maxEnd = start.add(dir.multiply(maxDist));

        if (mc.world == null) {
            return new PenetrationTrace(maxEnd, null, false, contacts);
        }

        int x = MathHelper.floor(start.x);
        int y = MathHelper.floor(start.y);
        int z = MathHelper.floor(start.z);

        int endX = MathHelper.floor(maxEnd.x);
        int endY = MathHelper.floor(maxEnd.y);
        int endZ = MathHelper.floor(maxEnd.z);

        int stepX = dir.x > 0 ? 1 : (dir.x < 0 ? -1 : 0);
        int stepY = dir.y > 0 ? 1 : (dir.y < 0 ? -1 : 0);
        int stepZ = dir.z > 0 ? 1 : (dir.z < 0 ? -1 : 0);

        double invDirX = Math.abs(dir.x) > 1e-9 ? 1.0 / dir.x : (dir.x >= 0 ? 1e9 : -1e9);
        double invDirY = Math.abs(dir.y) > 1e-9 ? 1.0 / dir.y : (dir.y >= 0 ? 1e9 : -1e9);
        double invDirZ = Math.abs(dir.z) > 1e-9 ? 1.0 / dir.z : (dir.z >= 0 ? 1e9 : -1e9);

        double invDx = Math.abs(invDirX);
        double invDy = Math.abs(invDirY);
        double invDz = Math.abs(invDirZ);

        double tMaxX = dir.x > 0 ? (x + 1.0 - start.x) * invDx : (dir.x < 0 ? (start.x - x) * invDx : Double.MAX_VALUE);
        double tMaxY = dir.y > 0 ? (y + 1.0 - start.y) * invDy : (dir.y < 0 ? (start.y - y) * invDy : Double.MAX_VALUE);
        double tMaxZ = dir.z > 0 ? (z + 1.0 - start.z) * invDz : (dir.z < 0 ? (start.z - z) * invDz : Double.MAX_VALUE);

        double tDeltaX = invDx;
        double tDeltaY = invDy;
        double tDeltaZ = invDz;

        BlockPos.Mutable mutablePos = new BlockPos.Mutable();
        double remainingBudget = maxSolidPenetration;

        boolean inWall = false;
        double wallEntryDist = 0.0;
        Direction wallEntrySide = null;
        double wallExitDist = 0.0;

        int maxSteps = 450;
        int steps = 0;

        while (steps++ < maxSteps) {
            mutablePos.set(x, y, z);
            BlockState state = mc.world.getBlockState(mutablePos);

            if (!state.isAir()) {
                BlockIntersection isect = intersectBlock(start, dir, maxDist, mutablePos, state, invDirX, invDirY, invDirZ);
                if (isect != null) {
                    double thickness = isect.maxT() - isect.minT();
                    if (thickness > 0.001) {
                        if (inWall) {
                            if (isect.minT() <= wallExitDist + 0.02) {
                                wallExitDist = Math.max(wallExitDist, isect.maxT());
                                if (wallExitDist - wallEntryDist > remainingBudget) {
                                    Vec3d finalEnd = start.add(dir.multiply(wallEntryDist));
                                    contacts.add(new SurfaceContact(finalEnd, wallEntrySide));
                                    return new PenetrationTrace(finalEnd, wallEntrySide, true, contacts);
                                }
                            } else {
                                double prevThickness = wallExitDist - wallEntryDist;
                                remainingBudget -= prevThickness;
                                contacts.add(new SurfaceContact(start.add(dir.multiply(wallEntryDist)), wallEntrySide));

                                wallEntryDist = isect.minT();
                                wallEntrySide = isect.hitSide();
                                wallExitDist = isect.maxT();
                                if (wallExitDist - wallEntryDist > remainingBudget) {
                                    Vec3d finalEnd = start.add(dir.multiply(wallEntryDist));
                                    contacts.add(new SurfaceContact(finalEnd, wallEntrySide));
                                    return new PenetrationTrace(finalEnd, wallEntrySide, true, contacts);
                                }
                            }
                        } else {
                            inWall = true;
                            wallEntryDist = isect.minT();
                            wallEntrySide = isect.hitSide();
                            wallExitDist = isect.maxT();
                            if (wallExitDist - wallEntryDist > remainingBudget) {
                                Vec3d finalEnd = start.add(dir.multiply(wallEntryDist));
                                contacts.add(new SurfaceContact(finalEnd, wallEntrySide));
                                return new PenetrationTrace(finalEnd, wallEntrySide, true, contacts);
                            }
                        }
                    }
                }
            }

            if (x == endX && y == endY && z == endZ) {
                break;
            }

            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    if (tMaxX > maxDist) break;
                    x += stepX;
                    tMaxX += tDeltaX;
                } else {
                    if (tMaxZ > maxDist) break;
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    if (tMaxY > maxDist) break;
                    y += stepY;
                    tMaxY += tDeltaY;
                } else {
                    if (tMaxZ > maxDist) break;
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            }
        }

        if (inWall) {
            if (wallExitDist < maxDist - 0.01) {
                contacts.add(new SurfaceContact(start.add(dir.multiply(wallEntryDist)), wallEntrySide));
            } else {
                Vec3d finalEnd = start.add(dir.multiply(wallEntryDist));
                contacts.add(new SurfaceContact(finalEnd, wallEntrySide));
                return new PenetrationTrace(finalEnd, wallEntrySide, true, contacts);
            }
        }

        return new PenetrationTrace(maxEnd, null, !contacts.isEmpty(), contacts);
    }

    public boolean hasTracerForShot(long shotTime) {
        return isState() && tracerSpawnedThisShot && Math.abs(lastShootTime - shotTime) <= 100 && !activeTraces.isEmpty();
    }

    public Vec3d[] getLatestTracerSegment() {
        TracerLine latest = activeTraces.peekLast();
        if (latest == null) return null;
        return new Vec3d[]{latest.getStart(), latest.getEnd()};
    }

    @Override
    public void deactivate() {
        super.deactivate();
        modelJsonCache.clear();
        firstSeenMap.clear();
        holesToShow.clear();
        shownHoleIds.clear();
        checkedNonHoleIds.clear();
        activeDisplayIds.clear();
        activeTraces.clear();
        activeSparks.clear();
        lastShootTime = 0L;
        lastShootStart = null;
        lastShootDir = null;
        lastRenderTime = 0L;
    }

    private static class Spark {
        private Vec3d prevPos;
        private Vec3d pos;
        private Vec3d velocity;
        private final int color;
        private final int maxAge;
        private final float size;
        private int age;

        public Spark(Vec3d pos, Vec3d velocity, int color, int maxAge, float size) {
            this.pos = pos;
            this.prevPos = pos;
            this.velocity = velocity;
            this.color = color;
            this.maxAge = maxAge;
            this.size = size;
            this.age = 0;
        }

        public boolean tick() {
            age++;
            if (age >= maxAge) return true;

            prevPos = pos;
            pos = pos.add(velocity);
            velocity = new Vec3d(velocity.x * 0.90, velocity.y * 0.90 - 0.016, velocity.z * 0.90);
            return false;
        }

        public void render(VertexConsumer glowBuffer, Matrix4f tempMat, Quaternionf camRot, Vec3d cameraPos, float partialTicks) {
            double curX = prevPos.x + (pos.x - prevPos.x) * partialTicks;
            double curY = prevPos.y + (pos.y - prevPos.y) * partialTicks;
            double curZ = prevPos.z + (pos.z - prevPos.z) * partialTicks;
            Vec3d current = new Vec3d(curX, curY, curZ);

            float lifeProgress = (float) age / (float) Math.max(1, maxAge);
            int alpha = (int) (Math.max(0f, 1.0f - lifeProgress) * 255.0f);
            if (alpha <= 0) return;

            int drawColor = (alpha << 24) | (color & 0x00FFFFFF);

            Render3D.drawLine(prevPos, current, drawColor, size, true);

            float relX = (float) (curX - cameraPos.x);
            float relY = (float) (curY - cameraPos.y);
            float relZ = (float) (curZ - cameraPos.z);

            tempMat.translation(relX, relY, relZ).rotate(camRot);
            ParticleRenderer.drawGlow(glowBuffer, tempMat, color, (int) (alpha * 0.65f), 0.28f);
        }
    }

    private static class TracerLine {
        private static class EndpointHit {
            double hitX, hitY, hitZ;
            Direction side;
            float falloff;
        }

        private EndpointHit[] cachedHits = null;
        private int cachedHitCount = 0;

        private final Vec3d start;
        private final Vec3d end;
        private final Direction hitSide;
        private final boolean hitBlock;
        private final float speed;

        private float postImpactTime;
        private int sparkCountdown;
        private boolean sparksTriggered;

        public TracerLine(Vec3d start, Vec3d end, Direction hitSide, boolean hitBlock, float speed, int sparkDelay) {
            this.start = start;
            this.end = end;
            this.hitSide = hitSide;
            this.hitBlock = hitBlock;
            this.speed = speed;
            this.postImpactTime = 0.0f;
            this.sparkCountdown = Math.max(1, sparkDelay);
            this.sparksTriggered = false;
        }

        public void update(float dt) {
            postImpactTime += dt;
        }

        public boolean tickSparkCountdown() {
            if (sparksTriggered || !hitBlock) return false;
            if (--sparkCountdown <= 0) {
                sparksTriggered = true;
                return true;
            }
            return false;
        }

        public float getImpactFlashAlpha() {
            float flashDuration = 0.15f;
            if (postImpactTime >= flashDuration) return 0.0f;
            return 1.0f - (postImpactTime / flashDuration);
        }

        public Vec3d getCurrentEnd() {
            return end;
        }

        public int getAlpha(int maxLifeSeconds) {
            float fadeStart = maxLifeSeconds * 0.70f;
            if (postImpactTime < fadeStart) {
                return 255;
            }
            float fadeProgress = (postImpactTime - fadeStart) / Math.max(0.001f, maxLifeSeconds - fadeStart);
            float alpha = 1.0f - Math.min(1.0f, fadeProgress);
            return (int) (255 * alpha);
        }

        public boolean isExpired(int maxLifeSeconds) {
            return postImpactTime >= maxLifeSeconds;
        }

        public Vec3d getStart() {
            return start;
        }

        public Vec3d getEnd() {
            return end;
        }

        public Direction getHitSide() {
            return hitSide;
        }

        public boolean isHitBlock() {
            return hitBlock;
        }
    }
}