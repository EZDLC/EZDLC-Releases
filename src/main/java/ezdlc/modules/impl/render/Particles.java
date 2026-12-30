package ezdlc.modules.impl.render;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.impl.KillEvent;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.render.particles.Particle3D;
import ezdlc.modules.impl.render.particles.TotemEmitter;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class Particles extends ModuleStructure {

    public static Particles getInstance() {
        return Instance.get(Particles.class);
    }

    final List<Particle3D> particles = new ArrayList<>();
    final List<TotemEmitter> totemEmitters = new ArrayList<>();

    public SelectSetting mode = new SelectSetting("Mode", "Particle type")
            .value("Cubes", "Crown", "Cube Blast", "Dollar", "Heart", "Lightning", "Line", "Rhombus", "Snowflake", "Star", "Star Alt", "Triangle", "Random")
            .selected("Star");

    public SelectSetting glowMode = new SelectSetting("Glow", "Glow effect type")
            .value("Bloom", "Bloom Sample", "Both")
            .selected("Both");

    public MultiSelectSetting triggers = new MultiSelectSetting("Triggers", "When to spawn particles")
            .value("Kill", "Walk")
            .selected("Kill", "Walk");

    public SliderSettings amount = new SliderSettings("Amount", "Number of particles on hit")
            .range(10, 40).setValue(40);

    public SliderSettings walkAmount = new SliderSettings("Walk Amount", "Particles per second while walking")
            .range(10, 30).setValue(30).visible(() -> triggers.isSelected("Walk"));

    public SliderSettings spread = new SliderSettings("Spread", "Particle spread strength")
            .range(0.5f, 3.0f).setValue(1.0f);

    public SliderSettings speed = new SliderSettings("Speed", "Particle movement speed")
            .range(0.1f, 3.0f).setValue(2.0f);

    public SliderSettings lifeTime = new SliderSettings("Life Time", "Particle lifetime in seconds")
            .range(0.5f, 10f).setValue(2.5f);

    public SliderSettings size = new SliderSettings("Size", "Particle size")
            .range(0.1f, 1.0f).setValue(1f);

    public SliderSettings glowSize = new SliderSettings("Glow Size", "Particle glow size")
            .range(0.1f, 12.0f).setValue(7.0f);

    public BooleanSetting randomColor = new BooleanSetting("Random Color", "Each particle gets a random color")
            .setValue(false);

    public ColorSetting color = new ColorSetting("Color", "Particle color")
            .value(0xFF896148)
            .visible(() -> !randomColor.isValue());

    private static final float GRAVITY_STRENGTH = 0.04f;

    private static final int[] RANDOM_COLORS = {
            0xFFFF0000,
            0xFFFF7F00,
            0xFFFFFF00,
            0xFF00FF00,
            0xFF00FFFF,
            0xFF0000FF,
            0xFF8B00FF,
            0xFFFF00FF,
            0xFFFF1493,
            0xFFFFFFFF,
            0xFF00FF7F,
            0xFFFF6347
    };

    private float walkParticleAccumulator = 0;

    public Particles() {
        super("Particles", "Renders custom visual particles on hits and world", ModuleCategory.RENDER);
        settings(mode, glowMode, triggers, amount, walkAmount, spread, speed, lifeTime, size, glowSize, randomColor, color);
    }

    @Override
    public void deactivate() {
        particles.clear();
        totemEmitters.clear();
        walkParticleAccumulator = 0;
    }

    private int getParticleColor() {
        if (randomColor.isValue()) {
            return RANDOM_COLORS[ThreadLocalRandom.current().nextInt(RANDOM_COLORS.length)];
        }
        return color.getColor();
    }

    private float getGravity() {
        return (1.0f - 0.9f) * GRAVITY_STRENGTH;
    }

    private float getSpeedMultiplier() {
        return speed.getValue();
    }

    private Particle3D.ParticleMode getParticleMode() {
        String selected = mode.getSelected();
        return switch (selected) {
            case "Cubes" -> Particle3D.ParticleMode.CUBES;
            case "Crown" -> Particle3D.ParticleMode.CROWN;
            case "Cube Blast" -> Particle3D.ParticleMode.CUBE_BLAST;
            case "Dollar" -> Particle3D.ParticleMode.DOLLAR;
            case "Heart" -> Particle3D.ParticleMode.HEART;
            case "Lightning" -> Particle3D.ParticleMode.LIGHTNING;
            case "Line" -> Particle3D.ParticleMode.LINE;
            case "Rhombus" -> Particle3D.ParticleMode.RHOMBUS;
            case "Snowflake" -> Particle3D.ParticleMode.SNOWFLAKE;
            case "Star" -> Particle3D.ParticleMode.STAR;
            case "Star Alt" -> Particle3D.ParticleMode.STAR_ALT;
            case "Triangle" -> Particle3D.ParticleMode.TRIANGLE;
            case "Random" -> Particle3D.ParticleMode.RANDOM;
            default -> Particle3D.ParticleMode.CUBES;
        };
    }

    private Particle3D.GlowMode getGlowMode() {
        String selected = glowMode.getSelected();
        return switch (selected) {
            case "Bloom" -> Particle3D.GlowMode.BLOOM;
            case "Bloom Sample" -> Particle3D.GlowMode.BLOOM_SAMPLE;
            case "Both" -> Particle3D.GlowMode.BOTH;
            default -> Particle3D.GlowMode.BOTH;
        };
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        if (triggers.isSelected("Walk")) {
            handleWalkParticles();
        }

        Iterator<TotemEmitter> emitterIterator = totemEmitters.iterator();
        while (emitterIterator.hasNext()) {
            TotemEmitter emitter = emitterIterator.next();
            emitter.tick();

            if (emitter.isAlive()) {
                spawnTotemParticlesBurst(emitter.getEntity(), emitter.getProgress());
            } else {
                emitterIterator.remove();
            }
        }

        Iterator<Particle3D> iterator = particles.iterator();
        while (iterator.hasNext()) {
            Particle3D p = iterator.next();
            p.update();
            if (p.isDead()) {
                iterator.remove();
            }
        }
    }

    private void handleWalkParticles() {
        double velocitySq = mc.player.getVelocity().lengthSquared();
        boolean isMoving = velocitySq > 0.0001 && !mc.player.isSneaking();

        if (!isMoving) {
            walkParticleAccumulator = 0;
            return;
        }

        float particlesPerSecond = walkAmount.getValue();
        float particlesPerTick = particlesPerSecond / 20f;

        walkParticleAccumulator += particlesPerTick;

        int particlesToSpawn = (int) walkParticleAccumulator;
        walkParticleAccumulator -= particlesToSpawn;

        if (particlesToSpawn <= 0) return;

        float yaw = mc.player.getYaw();
        double radian = Math.toRadians(yaw + 90);
        double offsetX = Math.cos(radian) * 0.5;
        double offsetZ = Math.sin(radian) * 0.5;

        float spreadValue = spread.getValue() * 0.05f;
        float speedMult = getSpeedMultiplier();

        for (int i = 0; i < particlesToSpawn; i++) {
            double px = mc.player.getX() - offsetX + (Math.random() - 0.5) * 0.3;
            double py = mc.player.getY() + 0.3 + Math.random() * (mc.player.getHeight() - 0.3);
            double pz = mc.player.getZ() - offsetZ + (Math.random() - 0.5) * 0.3;

            Vec3d pos = new Vec3d(px, py, pz);

            double velX = (Math.random() - 0.5) * spreadValue * speedMult;
            double velY = (Math.random() - 0.5) * spreadValue * 0.5 * speedMult;
            double velZ = (Math.random() - 0.5) * spreadValue * speedMult;

            Vec3d velocity = new Vec3d(velX, velY, velZ);

            particles.add(new Particle3D(
                    pos,
                    velocity,
                    getParticleColor(),
                    size.getValue() * 0.6f,
                    lifeTime.getValue() * 0.5f
            ).setGravity(getGravity()).setVelocityMultiplier(0.99f).setMode(getParticleMode()).setGlowMode(getGlowMode()));
        }
    }

    @EventHandler
    public void onKill(KillEvent e) {
        if (!isState() || !triggers.isSelected("Kill")) return;

        if (e.target() == null) return;

        CMPlayer target = e.target();

        float spreadValue = spread.getValue() * 0.15f;
        float speedMult = getSpeedMultiplier();

        Vec3d center = target.getBodyBox().getCenter();
        double cx = center.x;
        double cy = center.y + 0.2;
        double cz = center.z;

        int count = amount.getInt();
        for (int i = 0; i < count; i++) {
            double px = cx;
            double py = cy + (Math.random() * 1.2);
            double pz = cz;

            Vec3d pos = new Vec3d(px, py, pz);

            Vec3d velocity = new Vec3d(
                    (Math.random() - 0.5) * 2 * spreadValue * speedMult,
                    (Math.random() - 0.5) * 2 * spreadValue * speedMult,
                    (Math.random() - 0.5) * 2 * spreadValue * speedMult
            );

            particles.add(new Particle3D(
                    pos,
                    velocity,
                    getParticleColor(),
                    size.getValue(),
                    lifeTime.getValue()
            ).setGravity(getGravity()).setVelocityMultiplier(0.99f).setMode(getParticleMode()).setGlowMode(getGlowMode()));
        }
    }

    /*public void onTotemPop(Entity entity) {
        if (!triggers.isSelected("Totem")) return;

        totemEmitters.add(new TotemEmitter(entity, TOTEM_DURATION));
    }*/

    private void spawnTotemParticlesBurst(Entity entity, float progress) {
        if (entity == null || entity.isRemoved()) return;

        float spreadMultiplier = 1.0f - (progress * 0.5f);
        float spreadValue = spread.getValue();
        float speedMult = getSpeedMultiplier();

        for (int i = 0; i < 4; i++) {
            double d = Math.random() * 2.0 - 1.0;
            double e = Math.random() * 2.0 - 1.0;
            double f = Math.random() * 2.0 - 1.0;

            if (d * d + e * e + f * f <= 1.0) {
                double px = entity.getX() + d * entity.getWidth() * 0.5;
                double py = entity.getBodyY(0.5) + e * entity.getHeight() * 0.5;
                double pz = entity.getZ() + f * entity.getWidth() * 0.5;

                Vec3d pos = new Vec3d(px, py, pz);

                double velocityScale = spreadValue * 0.18 * spreadMultiplier * speedMult;

                double initialUpward;
                if (Math.random() < 0.4) {
                    initialUpward = (0.15 + Math.random() * 0.2) * speedMult;
                } else {
                    initialUpward = (0.03 + Math.random() * 0.07) * speedMult;
                }

                Vec3d velocity = new Vec3d(
                        d * velocityScale,
                        initialUpward,
                        f * velocityScale
                );

                int[] totemColors = {
                        0xFF7CFC00,
                        0xFFFFD700,
                        0xFF32CD32,
                        0xFFFFA500,
                        0xFF00FF00,
                        0xFFADFF2F
                };
                int particleColor = totemColors[(int) (Math.random() * totemColors.length)];

                particles.add(new Particle3D(
                        pos,
                        velocity,
                        particleColor,
                        size.getValue() * 0.8f,
                        lifeTime.getValue() * 0.8f
                ).setGravity(getGravity()).setVelocityMultiplier(0.98f).setMode(getParticleMode()).setGlowMode(getGlowMode()));
            }
        }
    }

    @EventHandler
    public void onRender3D(WorldRenderEvent e) {
        if (particles.isEmpty()) return;

        MatrixStack stack = e.getStack();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();
        float partialTicks = e.getPartialTicks();
        float glow = glowSize.getValue();
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        float cameraYaw = mc.gameRenderer.getCamera().getYaw();
        float cameraPitch = mc.gameRenderer.getCamera().getPitch();
        long now = System.currentTimeMillis();

        for (int i = 0; i < particles.size(); i++) {
            particles.get(i).render(stack, immediate, cameraPos, cameraYaw, cameraPitch, glow, partialTicks, now);
        }

        immediate.draw();
    }
}