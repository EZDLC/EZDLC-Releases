package ezdlc.modules.impl.render.worldparticles;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import ezdlc.IMinecraft;
import ezdlc.util.ColorUtil;
import ezdlc.util.animations.Animation;
import ezdlc.util.animations.Direction;
import ezdlc.util.animations.EaseInOutQuad;
import ezdlc.util.render.clientpipeline.ClientPipelines;

import java.util.concurrent.ThreadLocalRandom;

public class Particle implements IMinecraft {

    public enum ParticleType {
        CUBE_3D,
        CROWN,
        CUBE_BLAST,
        DOLLAR,
        HEART,
        LIGHTNING,
        LINE,
        RHOMBUS,
        SNOWFLAKE,
        STAR,
        STAR_ALT,
        TRIANGLE,
        GLOW,
        RANDOM
    }

    private static final ParticleType[] RANDOM_TYPES = {
            ParticleType.CROWN,
            ParticleType.CUBE_BLAST,
            ParticleType.DOLLAR,
            ParticleType.HEART,
            ParticleType.LIGHTNING,
            ParticleType.LINE,
            ParticleType.RHOMBUS,
            ParticleType.SNOWFLAKE,
            ParticleType.STAR,
            ParticleType.STAR_ALT,
            ParticleType.TRIANGLE,
            ParticleType.GLOW
    };

    private static final Identifier TEXTURE_CROWN = Identifier.of("ezdlc", "textures/world/crown.png");
    private static final Identifier TEXTURE_CUBE_BLAST = Identifier.of("ezdlc", "textures/world/cubeblast1.png");
    private static final Identifier TEXTURE_DOLLAR = Identifier.of("ezdlc", "textures/world/dollar.png");
    private static final Identifier TEXTURE_HEART = Identifier.of("ezdlc", "textures/world/heart.png");
    private static final Identifier TEXTURE_LIGHTNING = Identifier.of("ezdlc", "textures/world/lightning.png");
    private static final Identifier TEXTURE_LINE = Identifier.of("ezdlc", "textures/world/line.png");
    private static final Identifier TEXTURE_RHOMBUS = Identifier.of("ezdlc", "textures/world/rhombus.png");
    private static final Identifier TEXTURE_SNOWFLAKE = Identifier.of("ezdlc", "textures/world/snowflake.png");
    private static final Identifier TEXTURE_STAR = Identifier.of("ezdlc", "textures/world/star.png");
    private static final Identifier TEXTURE_STAR_ALT = Identifier.of("ezdlc", "textures/world/star1.png");
    private static final Identifier TEXTURE_TRIANGLE = Identifier.of("ezdlc", "textures/world/triangle.png");
    private static final Identifier TEXTURE_GLOW = Identifier.of("ezdlc", "textures/world/dashbloom.png");

    public static final Identifier GLOW_BLOOM = Identifier.of("ezdlc", "textures/world/dashbloom.png");
    public static final Identifier GLOW_BLOOM_SAMPLE = Identifier.of("ezdlc", "textures/world/dashbloomsample.png");
    private static final Vec3d[] SURFACE_LIGHT_DIRECTIONS = {
            new Vec3d(0.0, -1.0, 0.0),
            new Vec3d(0.0, 1.0, 0.0),
            new Vec3d(1.0, 0.0, 0.0),
            new Vec3d(-1.0, 0.0, 0.0),
            new Vec3d(0.0, 0.0, 1.0),
            new Vec3d(0.0, 0.0, -1.0)
    };

    double x, y, z;
    double prevX, prevY, prevZ;
    double mX, mY, mZ;
    long start;
    float phase;
    Animation fadeInAnimation;
    Animation fadeOutAnimation;
    float cachedAlpha = 0.0F;
    long lastAlphaUpdate = 0L;
    boolean fadingOut = false;
    long lifeTimeMs;
    boolean forceFadeOut = false;

    private ParticleType type;
    private ParticleType actualType;
    private Identifier texture;
    private RenderLayer cachedTextureLayer;
    private float rotation;
    private float rotationSpeed;
    private int randomColor;
    private long spawnTime;
    private boolean physicsEnabled = true;
    private float size = 0.5f;

    private static class SurfaceHit {
        double hitX, hitY, hitZ;
        net.minecraft.util.math.Direction side;
        float falloff;
    }

    private final SurfaceHit[] cachedHits = new SurfaceHit[6];
    private int cachedHitCount = -1;
    private long lastSurfaceLightUpdate = 0;
    private double lastSurfaceLightX, lastSurfaceLightY, lastSurfaceLightZ;
    private final BlockPos.Mutable mutableBlockPos = new BlockPos.Mutable();

    public Particle(double x, double y, double z, long lifeTimeMs) {
        this.start = System.currentTimeMillis();
        this.spawnTime = System.currentTimeMillis();
        this.phase = (float) (Math.random() * 100.0);
        this.x = x;
        this.y = y;
        this.z = z;
        this.prevX = x;
        this.prevY = y;
        this.prevZ = z;
        this.mX = (Math.random() - 0.5) * 0.04;
        this.mY = (Math.random() - 0.5) * 0.04;
        this.mZ = (Math.random() - 0.5) * 0.04;
        this.fadeInAnimation = new EaseInOutQuad().setMs(600).setValue(1.0);
        this.fadeInAnimation.setDirection(Direction.FORWARDS);
        this.fadeOutAnimation = new EaseInOutQuad().setMs(400).setValue(1.0);
        this.fadeOutAnimation.setDirection(Direction.FORWARDS);
        this.lifeTimeMs = lifeTimeMs;
        this.rotation = (float) (Math.random() * 360.0);
        this.rotationSpeed = (float) (Math.random() * 1.5 + 0.5);
        this.randomColor = generateRandomColor();
        this.type = ParticleType.CUBE_3D;
        this.actualType = ParticleType.CUBE_3D;
    }

    public Particle(double x, double y, double z, double mx, double my, double mz, long lifeTimeMs) {
        this(x, y, z, lifeTimeMs);
        this.mX = mx;
        this.mY = my;
        this.mZ = mz;
    }

    private int generateRandomColor() {
        int[] colors = {
                0xFFFF0000, 0xFFFF7F00, 0xFFFFFF00, 0xFF00FF00,
                0xFF00FFFF, 0xFF0000FF, 0xFF8B00FF, 0xFFFF00FF,
                0xFFFF1493, 0xFFFFFFFF, 0xFF00FF7F, 0xFFFF6347
        };
        return colors[ThreadLocalRandom.current().nextInt(colors.length)];
    }

    public Particle setType(ParticleType type) {
        this.type = type;
        if (type == ParticleType.RANDOM) {
            this.actualType = RANDOM_TYPES[ThreadLocalRandom.current().nextInt(RANDOM_TYPES.length)];
        } else {
            this.actualType = type;
        }
        this.texture = getTextureForType(this.actualType);
        this.cachedTextureLayer = this.texture != null ? ClientPipelines.WORLD_PARTICLES_GLOW.apply(this.texture) : null;
        return this;
    }

    public Particle setPhysics(boolean enabled) {
        this.physicsEnabled = enabled;
        return this;
    }

    public Particle setSize(float size) {
        this.size = size;
        return this;
    }

    public Particle setVelocity(double mx, double my, double mz) {
        this.mX = mx;
        this.mY = my;
        this.mZ = mz;
        return this;
    }

    private Identifier getTextureForType(ParticleType type) {
        return switch (type) {
            case CROWN -> TEXTURE_CROWN;
            case CUBE_BLAST -> TEXTURE_CUBE_BLAST;
            case DOLLAR -> TEXTURE_DOLLAR;
            case HEART -> TEXTURE_HEART;
            case LIGHTNING -> TEXTURE_LIGHTNING;
            case LINE -> TEXTURE_LINE;
            case RHOMBUS -> TEXTURE_RHOMBUS;
            case SNOWFLAKE -> TEXTURE_SNOWFLAKE;
            case STAR -> TEXTURE_STAR;
            case STAR_ALT -> TEXTURE_STAR_ALT;
            case TRIANGLE -> TEXTURE_TRIANGLE;
            case GLOW -> TEXTURE_GLOW;
            default -> null;
        };
    }

    public double getDistanceSquaredTo(Vec3d pos) {
        double dx = this.x - pos.x;
        double dy = this.y - pos.y;
        double dz = this.z - pos.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double getHorizontalDistanceSquaredTo(Vec3d pos) {
        double dx = this.x - pos.x;
        double dz = this.z - pos.z;
        return dx * dx + dz * dz;
    }

    public void startFadeOut() {
        if (!fadingOut) {
            fadingOut = true;
            forceFadeOut = true;
            this.fadeOutAnimation.setDirection(Direction.BACKWARDS);
        }
    }

    public void update(long now) {
        if (mc.world == null) return;

        this.prevX = this.x;
        this.prevY = this.y;
        this.prevZ = this.z;

        double margin = Math.max(0.05, size * 0.3);

        double newX = this.x + this.mX;
        double newY = this.y + this.mY;
        double newZ = this.z + this.mZ;

        if (isColliding(newX, this.y, this.z, margin)) {
            this.mX *= -0.6;
            newX = pushOutX(newX, this.y, this.z, margin);
        }
        if (isColliding(this.x, newY, this.z, margin)) {
            this.mY *= -0.6;
            newY = pushOutY(this.x, newY, this.z, margin);
        }
        if (isColliding(this.x, this.y, newZ, margin)) {
            this.mZ *= -0.6;
            newZ = pushOutZ(this.x, this.y, newZ, margin);
        }

        this.x = newX;
        this.y = newY;
        this.z = newZ;

        this.mX *= 0.99;
        this.mY *= 0.99;
        this.mZ *= 0.99;

        if (physicsEnabled) {
            this.mY -= 0.0004;
        }

        this.rotation += this.rotationSpeed;

        if (!fadingOut && now - this.start > lifeTimeMs) {
            fadingOut = true;
            this.fadeOutAnimation.setDirection(Direction.BACKWARDS);
        }

        if (now - this.lastAlphaUpdate > 16L) {
            if (fadingOut) {
                this.cachedAlpha = this.fadeOutAnimation.getOutput().floatValue();
            } else {
                this.cachedAlpha = this.fadeInAnimation.getOutput().floatValue();
            }
            this.lastAlphaUpdate = now;
        }
    }

    public float getAlpha() {
        return this.cachedAlpha;
    }

    private boolean isColliding(double px, double py, double pz, double margin) {
        if (mc.world == null) return false;
        int minX = (int) Math.floor(px - margin);
        int maxX = (int) Math.floor(px + margin);
        int minY = (int) Math.floor(py - margin);
        int maxY = (int) Math.floor(py + margin);
        int minZ = (int) Math.floor(pz - margin);
        int maxZ = (int) Math.floor(pz + margin);
        for (int bx = minX; bx <= maxX; bx++) {
            for (int by = minY; by <= maxY; by++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    mutableBlockPos.set(bx, by, bz);
                    if (mc.world.getBlockState(mutableBlockPos).isFullCube(mc.world, mutableBlockPos)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private double pushOutX(double px, double py, double pz, double margin) {
        if (mc.world == null) return px;
        BlockPos pos = BlockPos.ofFloored(px, py, pz);
        if (mc.world.getBlockState(pos).isFullCube(mc.world, pos)) {
            double blockMax = pos.getX() + 1.0 + margin;
            double blockMin = pos.getX() - margin;
            if (Math.abs(px - blockMax) < Math.abs(px - blockMin)) return blockMax;
            return blockMin;
        }
        return px;
    }

    private double pushOutY(double px, double py, double pz, double margin) {
        if (mc.world == null) return py;
        BlockPos pos = BlockPos.ofFloored(px, py, pz);
        if (mc.world.getBlockState(pos).isFullCube(mc.world, pos)) {
            double blockMax = pos.getY() + 1.0 + margin;
            double blockMin = pos.getY() - margin;
            if (Math.abs(py - blockMax) < Math.abs(py - blockMin)) return blockMax;
            return blockMin;
        }
        return py;
    }

    private double pushOutZ(double px, double py, double pz, double margin) {
        if (mc.world == null) return pz;
        BlockPos pos = BlockPos.ofFloored(px, py, pz);
        if (mc.world.getBlockState(pos).isFullCube(mc.world, pos)) {
            double blockMax = pos.getZ() + 1.0 + margin;
            double blockMin = pos.getZ() - margin;
            if (Math.abs(pz - blockMax) < Math.abs(pz - blockMin)) return blockMax;
            return blockMin;
        }
        return pz;
    }

    public boolean shouldRemove() {
        return fadingOut && this.cachedAlpha <= 0.0F;
    }

    public boolean isFadingOut() {
        return fadingOut;
    }

    public int getColor(int baseColor, boolean useRandomColor, boolean whiteOnSpawn) {
        if (useRandomColor) {
            return ColorUtil.multAlpha(randomColor, cachedAlpha);
        }

        if (whiteOnSpawn) {
            long currentTime = System.currentTimeMillis();
            long transitionDuration = 7000;
            long timeSinceSpawn = currentTime - spawnTime;

            if (timeSinceSpawn < transitionDuration) {
                float progress = (float) timeSinceSpawn / transitionDuration;

                int targetR = (baseColor >> 16) & 0xFF;
                int targetG = (baseColor >> 8) & 0xFF;
                int targetB = baseColor & 0xFF;
                int targetA = (baseColor >> 24) & 0xFF;

                int r = (int) (255 + ((targetR - 255) * progress));
                int g = (int) (255 + ((targetG - 255) * progress));
                int b = (int) (255 + ((targetB - 255) * progress));

                int color = (targetA << 24) | (r << 16) | (g << 8) | b;
                return ColorUtil.multAlpha(color, cachedAlpha);
            }
        }

        return ColorUtil.multAlpha(baseColor, cachedAlpha);
    }

    public void render(MatrixStack matrices, VertexConsumerProvider immediate, Vec3d cameraPos,
                       int baseColor, float globalRotation, float cameraYaw, float cameraPitch,
                       float glowSize, boolean useRandomColor, boolean whiteOnSpawn, boolean whiteCenter,
                       float partialTicks, long now) {

        float alpha = this.getAlpha();
        if (alpha <= 0.0F) return;

        double interpX = prevX + (x - prevX) * partialTicks;
        double interpY = prevY + (y - prevY) * partialTicks;
        double interpZ = prevZ + (z - prevZ) * partialTicks;

        float relX = (float) (interpX - cameraPos.x);
        float relY = (float) (interpY - cameraPos.y);
        float relZ = (float) (interpZ - cameraPos.z);

        float distSq = relX * relX + relY * relY + relZ * relZ;
        if (distSq > 4096.0f) return;

        int color = getColor(baseColor, useRandomColor, whiteOnSpawn);

        if (actualType == ParticleType.CUBE_3D) {
            renderCube3D(matrices, immediate, relX, relY, relZ, alpha, color, globalRotation, cameraYaw, cameraPitch, glowSize);
        } else {
            renderTextured(matrices, immediate, relX, relY, relZ, alpha, color, cameraYaw, cameraPitch, glowSize, whiteCenter);
        }

        if (glowSize > 0.1f && distSq <= 576.0f) {
            renderSurfaceLight(matrices, immediate, interpX, interpY, interpZ, cameraPos, color, alpha, glowSize, now);
        }
    }

    private void renderSurfaceLight(MatrixStack matrices, VertexConsumerProvider immediate, double px, double py, double pz,
                                    Vec3d cameraPos, int color, float alpha, float glowSize, long now) {
        if (mc.world == null || mc.player == null) return;

        double moveDistSq = (px - lastSurfaceLightX) * (px - lastSurfaceLightX)
                + (py - lastSurfaceLightY) * (py - lastSurfaceLightY)
                + (pz - lastSurfaceLightZ) * (pz - lastSurfaceLightZ);

        if (cachedHitCount == -1 || (now - lastSurfaceLightUpdate > 120L && moveDistSq > 0.09)) {
            lastSurfaceLightUpdate = now;
            lastSurfaceLightX = px;
            lastSurfaceLightY = py;
            lastSurfaceLightZ = pz;
            cachedHitCount = 0;

            float range = Math.min(3.2f, Math.max(1.1f, glowSize * 0.35f));
            Vec3d particlePos = new Vec3d(px, py, pz);

            for (Vec3d direction : SURFACE_LIGHT_DIRECTIONS) {
                Vec3d end = particlePos.add(direction.multiply(range));
                BlockHitResult hit = mc.world.raycast(new RaycastContext(
                        particlePos,
                        end,
                        RaycastContext.ShapeType.COLLIDER,
                        RaycastContext.FluidHandling.NONE,
                        mc.player
                ));

                if (hit.getType() != HitResult.Type.BLOCK) continue;

                float distance = (float) particlePos.distanceTo(hit.getPos());
                float falloff = 1.0f - distance / range;
                if (falloff <= 0.0f) continue;

                net.minecraft.util.math.Direction side = hit.getSide();
                Vec3d normal = Vec3d.of(side.getVector());
                Vec3d hitPos = hit.getPos().add(normal.multiply(0.012));

                if (cachedHits[cachedHitCount] == null) {
                    cachedHits[cachedHitCount] = new SurfaceHit();
                }
                SurfaceHit sh = cachedHits[cachedHitCount];
                sh.hitX = hitPos.x;
                sh.hitY = hitPos.y;
                sh.hitZ = hitPos.z;
                sh.side = side;
                sh.falloff = falloff;
                cachedHitCount++;
            }
        }

        if (cachedHitCount <= 0) return;

        float surfaceSize = Math.min(3.0f, Math.max(0.75f, size * glowSize * 0.32f));
        for (int i = 0; i < cachedHitCount; i++) {
            SurfaceHit hit = cachedHits[i];
            float relX = (float) (hit.hitX - cameraPos.x);
            float relY = (float) (hit.hitY - cameraPos.y);
            float relZ = (float) (hit.hitZ - cameraPos.z);
            int outerAlpha = (int) (38.0f * alpha * hit.falloff * hit.falloff);
            int innerAlpha = (int) (82.0f * alpha * hit.falloff);

            matrices.push();
            matrices.translate(relX, relY, relZ);
            rotateToFace(matrices, hit.side);
            Matrix4f mat = matrices.peek().getPositionMatrix();
            ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), mat, color, outerAlpha, surfaceSize);
            ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), mat, color, innerAlpha, surfaceSize * 0.45f);
            matrices.pop();
        }
    }

    private void rotateToFace(MatrixStack matrices, net.minecraft.util.math.Direction side) {
        switch (side) {
            case UP -> matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0f));
            case DOWN -> matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
            case NORTH -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f));
            case EAST -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0f));
            case WEST -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-90.0f));
            case SOUTH -> {
            }
        }
    }

    private void renderCube3D(MatrixStack matrices, VertexConsumerProvider immediate,
                              float relX, float relY, float relZ, float alpha, int color,
                              float globalRotation, float cameraYaw, float cameraPitch, float glowSize) {

        float alpha02 = alpha * 0.2F;
        float alpha04 = alpha * 0.4F;
        int glowCol = color;
        float cubeSize = size * 0.5f;
        float cubeGlow1 = cubeSize * glowSize * 0.75f;
        float cubeGlow2 = cubeSize * glowSize * 0.22f;

        float rotY = globalRotation + this.phase;
        float rotX = globalRotation * 0.5F;

        matrices.push();
        matrices.translate(relX, relY, relZ);

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rotY));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotX));
        Matrix4f mat = matrices.peek().getPositionMatrix();
        ParticleRenderer.drawCube(immediate.getBuffer(ParticleRenderer.getQuadsLayer()), mat, ColorUtil.multAlpha(color, alpha02), cubeSize);
        ParticleRenderer.drawLines(immediate.getBuffer(ParticleRenderer.getLinesLayer()), mat, ColorUtil.multAlpha(color, alpha04), cubeSize);
        matrices.pop();

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-cameraYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cameraPitch));
        Matrix4f gMat = matrices.peek().getPositionMatrix();
        ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), gMat, glowCol, (int) (52.0F * alpha), cubeGlow1);
        ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), gMat, glowCol, (int) (105.0F * alpha), cubeGlow2);

        matrices.pop();
    }

    private void renderTextured(MatrixStack matrices, VertexConsumerProvider immediate,
                                float relX, float relY, float relZ, float alpha, int color,
                                float cameraYaw, float cameraPitch, float glowSize, boolean whiteCenter) {

        if (texture == null) return;

        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (int) (255 * alpha);

        float textureSize = size * 0.5f;

        matrices.push();
        matrices.translate(relX, relY, relZ);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-cameraYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cameraPitch));

        Matrix4f gMat = matrices.peek().getPositionMatrix();
        float glowSizePrimary = textureSize * glowSize * 0.34f;
        float glowSizeSecondary = textureSize * glowSize * 0.14f;

        ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), gMat, color, (int) (52.0F * alpha), glowSizePrimary);
        ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), gMat, color, (int) (105.0F * alpha), glowSizeSecondary);

        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation));
        Matrix4f mat = matrices.peek().getPositionMatrix();

        RenderLayer layer = cachedTextureLayer != null ? cachedTextureLayer : ClientPipelines.WORLD_PARTICLES_GLOW.apply(texture);
        VertexConsumer buffer = immediate.getBuffer(layer);

        float half = textureSize / 2.0f;
        buffer.vertex(mat, -half, -half, 0).texture(0, 0).color(r, g, b, a);
        buffer.vertex(mat, -half, half, 0).texture(0, 1).color(r, g, b, a);
        buffer.vertex(mat, half, half, 0).texture(1, 1).color(r, g, b, a);
        buffer.vertex(mat, half, -half, 0).texture(1, 0).color(r, g, b, a);

        if (whiteCenter) {
            float centerSize = half * 0.5f;
            int whiteA = (int) (200 * alpha);
            buffer.vertex(mat, -centerSize, -centerSize, 0.001f).texture(0, 0).color(255, 255, 255, whiteA);
            buffer.vertex(mat, -centerSize, centerSize, 0.001f).texture(0, 1).color(255, 255, 255, whiteA);
            buffer.vertex(mat, centerSize, centerSize, 0.001f).texture(1, 1).color(255, 255, 255, whiteA);
            buffer.vertex(mat, centerSize, -centerSize, 0.001f).texture(1, 0).color(255, 255, 255, whiteA);
        }

        matrices.pop();
    }
}