package ezdlc.modules.impl.render.particles;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ezdlc.IMinecraft;
import ezdlc.modules.impl.render.worldparticles.ParticleRenderer;
import ezdlc.util.ColorUtil;
import ezdlc.util.animations.Animation;
import ezdlc.util.animations.Direction;
import ezdlc.util.animations.EaseInOutQuad;
import ezdlc.util.render.clientpipeline.ClientPipelines;

import java.util.concurrent.ThreadLocalRandom;

public class Particle3D implements IMinecraft {

    public enum ParticleMode {
        CUBES,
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
        RANDOM
    }

    public enum GlowMode {
        BLOOM,
        BLOOM_SAMPLE,
        BOTH
    }

    private static final ParticleMode[] RANDOM_MODES = {
            ParticleMode.CUBES,
            ParticleMode.CROWN,
            ParticleMode.CUBE_BLAST,
            ParticleMode.DOLLAR,
            ParticleMode.HEART,
            ParticleMode.LIGHTNING,
            ParticleMode.LINE,
            ParticleMode.RHOMBUS,
            ParticleMode.SNOWFLAKE,
            ParticleMode.STAR,
            ParticleMode.STAR_ALT,
            ParticleMode.TRIANGLE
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

    private static final Identifier GLOW_BLOOM = Identifier.of("ezdlc", "textures/world/dashbloom.png");
    private static final Identifier GLOW_BLOOM_SAMPLE = Identifier.of("ezdlc", "textures/world/dashbloomsample.png");
    private static final Vec3d[] SURFACE_LIGHT_DIRECTIONS = {
            new Vec3d(0.0, -1.0, 0.0),
            new Vec3d(0.0, 1.0, 0.0),
            new Vec3d(1.0, 0.0, 0.0),
            new Vec3d(-1.0, 0.0, 0.0),
            new Vec3d(0.0, 0.0, 1.0),
            new Vec3d(0.0, 0.0, -1.0)
    };

    private double x, y, z;
    private double lastX, lastY, lastZ;
    private double velocityX, velocityY, velocityZ;
    private long start;
    private float phase;
    private int color;
    private float scale;
    private long lifeTimeMs;
    private float rotation;

    private Animation fadeInAnimation;
    private Animation fadeOutAnimation;
    private float cachedAlpha = 0.0F;
    private long lastAlphaUpdate = 0L;
    private boolean fadingOut = false;

    private float gravityStrength = 0.04f;
    private float velocityMultiplier = 0.98f;
    private boolean collidesWithWorld = true;

    private ParticleMode mode = ParticleMode.CUBES;
    private ParticleMode actualMode = ParticleMode.CUBES;
    private GlowMode glowMode = GlowMode.BOTH;
    private boolean spinning = true;
    private RenderLayer cachedTextureLayer;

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

    public Particle3D(Vec3d pos, Vec3d velocity, int color, float scale, float maxAgeSeconds) {
        this.start = System.currentTimeMillis();
        this.phase = (float) (Math.random() * 100.0);
        this.rotation = (float) (Math.random() * 360.0);
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
        this.lastX = pos.x;
        this.lastY = pos.y;
        this.lastZ = pos.z;
        this.velocityX = velocity.x;
        this.velocityY = velocity.y;
        this.velocityZ = velocity.z;
        this.color = color;
        this.scale = scale;
        this.lifeTimeMs = (long) (maxAgeSeconds * 1000);

        this.fadeInAnimation = new EaseInOutQuad().setMs(150).setValue(1.0);
        this.fadeInAnimation.setDirection(Direction.FORWARDS);
        this.fadeOutAnimation = new EaseInOutQuad().setMs(250).setValue(1.0);
        this.fadeOutAnimation.setDirection(Direction.FORWARDS);
    }

    public Particle3D setGravity(float gravity) {
        this.gravityStrength = gravity;
        return this;
    }

    public Particle3D setVelocityMultiplier(float mult) {
        this.velocityMultiplier = mult;
        return this;
    }

    public Particle3D setCollision(boolean collision) {
        this.collidesWithWorld = collision;
        return this;
    }

    public Particle3D setMode(ParticleMode mode) {
        this.mode = mode;
        if (mode == ParticleMode.RANDOM) {
            this.actualMode = RANDOM_MODES[ThreadLocalRandom.current().nextInt(RANDOM_MODES.length)];
        } else {
            this.actualMode = mode;
        }
        Identifier tex = getTexture();
        this.cachedTextureLayer = tex != null ? ClientPipelines.WORLD_PARTICLES_GLOW.apply(tex) : null;
        return this;
    }

    public Particle3D setGlowMode(GlowMode glowMode) {
        this.glowMode = glowMode;
        return this;
    }

    public Particle3D setSpinning(boolean spinning) {
        this.spinning = spinning;
        return this;
    }

    public void update() {
        long now = System.currentTimeMillis();

        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;

        this.velocityY -= gravityStrength;

        if (collidesWithWorld && mc.world != null) {
            if (this.isHit(this.x + this.velocityX, this.y, this.z)) {
                this.velocityX *= -0.8;
            } else {
                this.x += this.velocityX;
            }
            if (this.isHit(this.x, this.y + this.velocityY, this.z)) {
                this.velocityX *= 0.999;
                this.velocityZ *= 0.999;
                this.velocityY *= -0.7;
            } else {
                this.y += this.velocityY;
            }
            if (this.isHit(this.x, this.y, this.z + this.velocityZ)) {
                this.velocityZ *= -0.8;
            } else {
                this.z += this.velocityZ;
            }
        } else {
            this.x += this.velocityX;
            this.y += this.velocityY;
            this.z += this.velocityZ;
        }

        this.velocityX /= 0.999999;
        this.velocityZ /= 0.999999;

        if (spinning) {
            this.rotation += 2.0f;
        }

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

    private boolean isHit(double px, double py, double pz) {
        if (mc.world == null) return false;
        mutableBlockPos.set(MathHelper.floor(px), MathHelper.floor(py), MathHelper.floor(pz));
        return mc.world.getBlockState(mutableBlockPos).isFullCube(mc.world, mutableBlockPos);
    }

    public boolean isDead() {
        return fadingOut && this.cachedAlpha <= 0.0F;
    }

    public float getAlpha() {
        return this.cachedAlpha;
    }

    private Identifier getTexture() {
        return switch (actualMode) {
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
            default -> null;
        };
    }

    public void render(MatrixStack matrices, VertexConsumerProvider immediate, Vec3d cameraPos,
                       float cameraYaw, float cameraPitch, float glowSize, float partialTicks, long now) {
        float alpha = this.getAlpha();
        if (alpha <= 0.0F) return;

        double interpX = MathHelper.lerp(partialTicks, this.lastX, this.x);
        double interpY = MathHelper.lerp(partialTicks, this.lastY, this.y);
        double interpZ = MathHelper.lerp(partialTicks, this.lastZ, this.z);

        float relX = (float) (interpX - cameraPos.x);
        float relY = (float) (interpY - cameraPos.y);
        float relZ = (float) (interpZ - cameraPos.z);

        float distSq = relX * relX + relY * relY + relZ * relZ;
        if (distSq > 4096.0f) return;

        if (actualMode == ParticleMode.CUBES) {
            renderCube(matrices, immediate, relX, relY, relZ, alpha, glowSize, cameraYaw, cameraPitch);
        } else {
            renderTextured(matrices, immediate, relX, relY, relZ, alpha, glowSize, cameraYaw, cameraPitch);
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

        if (cachedHitCount == -1 || (now - lastSurfaceLightUpdate > 100L && moveDistSq > 0.04)) {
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

        float surfaceSize = Math.min(3.0f, Math.max(0.75f, scale * glowSize * 0.32f));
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

    private void renderCube(MatrixStack matrices, VertexConsumerProvider immediate,
                            float relX, float relY, float relZ, float alpha, float glowSize,
                            float cameraYaw, float cameraPitch) {
        long now = System.currentTimeMillis();
        float rotationAnim = (float) (now % 9000L) / 9000.0F * 360.0F;

        float alpha02 = alpha * 0.2F;
        float alpha04 = alpha * 0.4F;
        int glowCol = ColorUtil.multAlpha(color, alpha);
        float size = scale * 0.25f;
        float cubeGlow1 = size * glowSize * 0.75f;
        float cubeGlow2 = size * glowSize * 0.22f;

        float rotY = rotationAnim + this.phase;
        float rotX = rotationAnim * 0.5F;

        matrices.push();
        matrices.translate(relX, relY, relZ);

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rotY));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotX));
        Matrix4f mat = matrices.peek().getPositionMatrix();
        ParticleRenderer.drawCube(immediate.getBuffer(ParticleRenderer.getQuadsLayer()), mat, ColorUtil.multAlpha(color, alpha02), size);
        ParticleRenderer.drawLines(immediate.getBuffer(ParticleRenderer.getLinesLayer()), mat, ColorUtil.multAlpha(color, alpha04), size);
        matrices.pop();

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-cameraYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cameraPitch));
        Matrix4f gMat = matrices.peek().getPositionMatrix();
        renderGlowEffect(immediate, gMat, glowCol, alpha, cubeGlow1, cubeGlow2);

        matrices.pop();
    }

    private void renderTextured(MatrixStack matrices, VertexConsumerProvider immediate,
                                float relX, float relY, float relZ, float alpha, float glowSize,
                                float cameraYaw, float cameraPitch) {
        Identifier texture = getTexture();
        if (texture == null) return;

        int glowCol = ColorUtil.multAlpha(color, alpha);
        float size = scale * 0.5f;

        int r = (glowCol >> 16) & 0xFF;
        int g = (glowCol >> 8) & 0xFF;
        int b = glowCol & 0xFF;
        int a = (int) (255 * alpha);

        matrices.push();
        matrices.translate(relX, relY, relZ);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-cameraYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cameraPitch));

        Matrix4f gMat = matrices.peek().getPositionMatrix();
        float glowSizePrimary = size * glowSize * 0.34f;
        float glowSizeSecondary = size * glowSize * 0.14f;
        renderGlowEffect(immediate, gMat, glowCol, alpha, glowSizePrimary, glowSizeSecondary);

        if (spinning) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation));
        }

        Matrix4f mat = matrices.peek().getPositionMatrix();
        RenderLayer layer = cachedTextureLayer != null ? cachedTextureLayer : ClientPipelines.WORLD_PARTICLES_GLOW.apply(texture);
        VertexConsumer buffer = immediate.getBuffer(layer);

        float half = size / 2.0f;
        buffer.vertex(mat, -half, -half, 0).texture(0, 0).color(r, g, b, a);
        buffer.vertex(mat, -half, half, 0).texture(0, 1).color(r, g, b, a);
        buffer.vertex(mat, half, half, 0).texture(1, 1).color(r, g, b, a);
        buffer.vertex(mat, half, -half, 0).texture(1, 0).color(r, g, b, a);

        matrices.pop();
    }

    private void renderGlowEffect(VertexConsumerProvider immediate, Matrix4f matrix, int color, float alpha, float sizePrimary, float sizeSecondary) {
        switch (glowMode) {
            case BLOOM -> ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), matrix, color, (int) (52.0F * alpha), sizePrimary);
            case BLOOM_SAMPLE -> ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), matrix, color, (int) (105.0F * alpha), sizeSecondary);
            case BOTH -> {
                ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayer()), matrix, color, (int) (52.0F * alpha), sizePrimary);
                ParticleRenderer.drawGlow(immediate.getBuffer(ParticleRenderer.getGlowLayerSecondary()), matrix, color, (int) (105.0F * alpha), sizeSecondary);
            }
        }
    }
}