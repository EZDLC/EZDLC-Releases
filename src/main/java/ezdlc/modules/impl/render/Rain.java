package ezdlc.modules.impl.render;

import ezdlc.IMinecraft;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.Instance;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import ezdlc.util.render.wet.WetSurfaceRenderer;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.ChunkStatus;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class Rain extends ModuleStructure implements IMinecraft {
    private static final double GRAVITY = 22.0;
    private static final double TERMINAL_VELOCITY = 34.0;
    private static final int RIPPLE_SEGMENTS = 14;
    private static final int MAX_DROPS = 4200;
    private static final int MAX_MIST = 90;
    private static final int GROUND_CACHE_SIZE = 4096;
    private static final int GROUND_CACHE_MASK = GROUND_CACHE_SIZE - 1;

    private static final float[] RIPPLE_COS = new float[RIPPLE_SEGMENTS + 1];
    private static final float[] RIPPLE_SIN = new float[RIPPLE_SEGMENTS + 1];

    static {
        for (int i = 0; i <= RIPPLE_SEGMENTS; i++) {
            double angle = (Math.PI * 2.0 / RIPPLE_SEGMENTS) * i;
            RIPPLE_COS[i] = (float) Math.cos(angle);
            RIPPLE_SIN[i] = (float) Math.sin(angle);
        }
    }

    public static Rain getInstance() {
        return Instance.get(Rain.class);
    }

    public final SelectSetting preset = new SelectSetting("Preset", "Type of precipitation")
            .value("Drizzle", "Rain", "Downpour", "Storm")
            .selected("Rain");

    public final SliderSettings density = new SliderSettings("Density", "Rain density")
            .range(0.1f, 3.0f)
            .setValue(1.0f);

    public final SliderSettings radius = new SliderSettings("Radius", "Precipitation radius")
            .range(8.0f, 64.0f)
            .setValue(26.0f);

    public final SliderSettings altitude = new SliderSettings("Altitude", "Drop spawn height")
            .range(6.0f, 40.0f)
            .setValue(16.0f);

    public final SliderSettings dropSize = new SliderSettings("Drop Size", "Drop scale")
            .range(0.3f, 2.5f)
            .setValue(1.0f);

    public final SliderSettings fallSpeed = new SliderSettings("Fall Speed", "Falling speed")
            .range(0.3f, 2.5f)
            .setValue(1.0f);

    public final SliderSettings wind = new SliderSettings("Wind", "Wind strength")
            .range(0.0f, 3.0f)
            .setValue(1.0f);

    public final SliderSettings opacity = new SliderSettings("Opacity", "Drop visibility")
            .range(0.1f, 2.0f)
            .setValue(1.0f);

    public final BooleanSetting splashes = new BooleanSetting("Splashes", "Impact ripples and splashes")
            .setValue(true);

    public final BooleanSetting droplets = new BooleanSetting("Splash Droplets", "Bouncing droplets")
            .setValue(true)
            .visible(() -> splashes.isValue());

    public final BooleanSetting groundMist = new BooleanSetting("Ground Mist", "Mist near ground")
            .setValue(true);

    public final BooleanSetting lightning = new BooleanSetting("Lightning", "Thunder flashes")
            .setValue(false);

    public final BooleanSetting skyCheck = new BooleanSetting("Sky Check", "Do not rain under roofs")
            .setValue(true);

    public final BooleanSetting onlyWhenRaining = new BooleanSetting("Only When Raining", "Active only during world rain")
            .setValue(false);

    public final SelectSetting colorMode = new SelectSetting("Color Mode", "Precipitation color mode")
            .value("Realistic", "Client", "Custom")
            .selected("Realistic");

    public final ColorSetting customColor = new ColorSetting("Color", "Custom drop color")
            .value(0xFFBFD8E6)
            .visible(() -> colorMode.isSelected("Custom"));

    public final BooleanSetting wetGround = new BooleanSetting("Wet Ground", "Wet surfaces and puddle reflections")
            .setValue(true);

    public final SliderSettings wetness = new SliderSettings("Wetness", "Overall wetness strength")
            .range(0.1f, 2.0f)
            .setValue(1.25f)
            .visible(() -> wetGround.isValue());

    public final SliderSettings puddleCoverage = new SliderSettings("Puddle Coverage", "Puddle size and coverage")
            .range(0.05f, 1.0f)
            .setValue(0.90f)
            .visible(() -> wetGround.isValue());

    public final SliderSettings reflectionStrength = new SliderSettings("Reflections", "Reflection strength")
            .range(0.1f, 2.0f)
            .setValue(1.55f)
            .visible(() -> wetGround.isValue());

    public final SliderSettings reflectionDistance = new SliderSettings("Reflection Distance", "Wet reflection draw distance")
            .range(12.0f, 96.0f)
            .setValue(56.0f)
            .visible(() -> wetGround.isValue());

    public final SelectSetting reflectionQuality = new SelectSetting("Reflection Quality", "Trace steps")
            .value("Performance", "Balanced", "High")
            .selected("Balanced")
            .visible(() -> wetGround.isValue());

    public final BooleanSetting puddleRipples = new BooleanSetting("Puddle Ripples", "Raindrop ripples and distortion")
            .setValue(true)
            .visible(() -> wetGround.isValue());

    public final SliderSettings rippleStrength = new SliderSettings("Ripple Strength", "Ripple amplitude")
            .range(0.0f, 1.6f)
            .setValue(0.8f)
            .visible(() -> wetGround.isValue() && puddleRipples.isValue());

    public final SliderSettings rippleSize = new SliderSettings("Ripple Size", "Size of puddle rings")
            .range(0.35f, 2.5f)
            .setValue(1.0f)
            .visible(() -> wetGround.isValue() && puddleRipples.isValue());

    public final SliderSettings rippleSpeed = new SliderSettings("Ripple Speed", "Expansion speed of puddle rings")
            .range(0.25f, 2.5f)
            .setValue(1.0f)
            .visible(() -> wetGround.isValue() && puddleRipples.isValue());

    public final SliderSettings rippleDensity = new SliderSettings("Ripple Density", "Frequency of puddle rings")
            .range(0.0f, 1.0f)
            .setValue(0.85f)
            .visible(() -> wetGround.isValue() && puddleRipples.isValue());

    public final SliderSettings rippleWidth = new SliderSettings("Ripple Thickness", "Ring wave thickness")
            .range(0.4f, 2.0f)
            .setValue(1.0f)
            .visible(() -> wetGround.isValue() && puddleRipples.isValue());

    private final List<Drop> drops = new ArrayList<>();
    private final List<Splash> splashList = new ArrayList<>();
    private final List<Droplet> dropletList = new ArrayList<>();
    private final List<Mist> mistList = new ArrayList<>();

    private final ArrayDeque<Drop> dropPool = new ArrayDeque<>(MAX_DROPS);
    private final ArrayDeque<Splash> splashPool = new ArrayDeque<>(750);
    private final ArrayDeque<Droplet> dropletPool = new ArrayDeque<>(1500);
    private final ArrayDeque<Mist> mistPool = new ArrayDeque<>(MAX_MIST + 10);

    private final long[] groundCacheKeys = new long[GROUND_CACHE_SIZE];
    private final int[] groundCacheValues = new int[GROUND_CACHE_SIZE];

    private final BlockPos.Mutable scratchPos = new BlockPos.Mutable();
    private final float[] resolvedColor = new float[3];
    private final WetSurfaceRenderer.Parameters wetParameters = new WetSurfaceRenderer.Parameters();

    private long lastFrameNanos;
    private float clock;
    private float flash;
    private float nextFlashIn = 9.0f;
    private int cacheTicks;

    public Rain() {
        super("Rain", "Custom realistic rain and wet surfaces", ModuleCategory.RENDER);
        settings(
                preset,
                density,
                radius,
                altitude,
                dropSize,
                fallSpeed,
                wind,
                opacity,
                splashes,
                droplets,
                groundMist,
                lightning,
                skyCheck,
                onlyWhenRaining,
                colorMode,
                customColor,
                wetGround,
                wetness,
                puddleCoverage,
                reflectionStrength,
                reflectionDistance,
                reflectionQuality,
                puddleRipples,
                rippleStrength,
                rippleSize,
                rippleSpeed,
                rippleDensity,
                rippleWidth
        );
    }

    @Override
    public void activate() {
        super.activate();
        lastFrameNanos = 0L;
        WetSurfaceRenderer.getInstance().reset();
        clearAll();
    }

    @Override
    public void deactivate() {
        super.deactivate();
        WetSurfaceRenderer.getInstance().reset();
        clearAll();
    }

    private void clearAll() {
        synchronized (drops) {
            for (int i = 0; i < drops.size(); i++) {
                dropPool.addLast(drops.get(i));
            }
            drops.clear();
        }
        for (int i = 0; i < splashList.size(); i++) {
            splashPool.addLast(splashList.get(i));
        }
        splashList.clear();
        for (int i = 0; i < dropletList.size(); i++) {
            dropletPool.addLast(dropletList.get(i));
        }
        dropletList.clear();
        for (int i = 0; i < mistList.size(); i++) {
            mistPool.addLast(mistList.get(i));
        }
        mistList.clear();
        Arrays.fill(groundCacheKeys, 0L);
        flash = 0.0f;
    }

    private Drop obtainDrop() {
        Drop drop = dropPool.pollFirst();
        return drop != null ? drop : new Drop();
    }

    private void recycleDrop(Drop d) {
        d.dead = false;
        dropPool.addLast(d);
    }

    private Splash obtainSplash() {
        Splash s = splashPool.pollFirst();
        return s != null ? s : new Splash();
    }

    private void recycleSplash(Splash s) {
        splashPool.addLast(s);
    }

    private Droplet obtainDroplet() {
        Droplet d = dropletPool.pollFirst();
        return d != null ? d : new Droplet();
    }

    private void recycleDroplet(Droplet d) {
        dropletPool.addLast(d);
    }

    private Mist obtainMist() {
        Mist m = mistPool.pollFirst();
        return m != null ? m : new Mist();
    }

    private void recycleMist(Mist m) {
        mistPool.addLast(m);
    }

    private float presetDensity() {
        if (preset.isSelected("Drizzle")) return 0.45f;
        if (preset.isSelected("Downpour")) return 1.9f;
        if (preset.isSelected("Storm")) return 2.8f;
        return 1.0f;
    }

    private float presetWind() {
        if (preset.isSelected("Drizzle")) return 0.5f;
        if (preset.isSelected("Downpour")) return 1.35f;
        if (preset.isSelected("Storm")) return 2.4f;
        return 1.0f;
    }

    private float presetMass() {
        if (preset.isSelected("Drizzle")) return 0.55f;
        if (preset.isSelected("Downpour")) return 1.25f;
        if (preset.isSelected("Storm")) return 1.5f;
        return 1.0f;
    }

    private int targetDropCount() {
        float r = radius.getValue();
        float area = r * r * 0.0155f;
        int count = (int) (area * density.getValue() * presetDensity() * 26.0f);
        return MathHelper.clamp(count, 40, MAX_DROPS);
    }

    private float[] resolveColor() {
        int color;
        if (colorMode.isSelected("Custom")) {
            color = customColor.getColor();
        } else if (colorMode.isSelected("Client")) {
            color = ThemeManager.get().currentAccent();
        } else {
            color = 0xFFC8DCE8;
        }
        resolvedColor[0] = ((color >> 16) & 0xFF) / 255.0f;
        resolvedColor[1] = ((color >> 8) & 0xFF) / 255.0f;
        resolvedColor[2] = (color & 0xFF) / 255.0f;
        return resolvedColor;
    }

    private float random(float min, float max) {
        return min + ThreadLocalRandom.current().nextFloat() * (max - min);
    }

    private boolean isIgnoredBlock(BlockState state) {
        return state.isAir() || state.isOf(Blocks.BARRIER) || state.isOf(Blocks.GLOW_LICHEN);
    }

    private int surfaceY(int x, int z) {
        long key = (((long) x) << 32) | (z & 0xFFFFFFFFL);
        int idx = (int) (((key ^ (key >>> 32)) * 0x9E3779B97F4A7C15L) & GROUND_CACHE_MASK);
        if (groundCacheKeys[idx] == key && key != 0L) {
            return groundCacheValues[idx];
        }

        if (mc.world == null) {
            return 0;
        }

        int top;
        try {
            if (!mc.world.isChunkLoaded(x >> 4, z >> 4)) {
                return mc.world.getBottomY();
            }
            top = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
            int bottom = mc.world.getBottomY();
            if (top > bottom) {
                scratchPos.set(x, top - 1, z);
                if (isIgnoredBlock(mc.world.getBlockState(scratchPos))) {
                    int y = top - 1;
                    while (y >= bottom) {
                        scratchPos.set(x, y, z);
                        BlockState state = mc.world.getBlockState(scratchPos);
                        if (!isIgnoredBlock(state)) {
                            break;
                        }
                        y--;
                    }
                    top = y + 1;
                }
            }
        } catch (Throwable ignored) {
            top = mc.world.getBottomY();
        }
        groundCacheKeys[idx] = key;
        groundCacheValues[idx] = top;
        return top;
    }

    private boolean isBlocking(double x, double y, double z) {
        if (mc.world == null) return false;
        int bx = MathHelper.floor(x);
        int by = MathHelper.floor(y);
        int bz = MathHelper.floor(z);
        if (!mc.world.isChunkLoaded(bx >> 4, bz >> 4)) {
            return false;
        }
        scratchPos.set(bx, by, bz);
        BlockState state = mc.world.getBlockState(scratchPos);
        if (isIgnoredBlock(state)) return false;
        if (!state.getFluidState().isEmpty()) return true;
        if (state.isOpaqueFullCube()) return true;
        try {
            return !state.getCollisionShape(mc.world, scratchPos).isEmpty();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private boolean isWater(double x, double y, double z) {
        if (mc.world == null) return false;
        scratchPos.set(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z));
        try {
            BlockState state = mc.world.getBlockState(scratchPos);
            if (isIgnoredBlock(state)) return false;
            return !state.getFluidState().isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean skyVisible(double y, int ground) {
        if (!skyCheck.isValue() || mc.world == null) return true;
        return MathHelper.floor(y) >= ground;
    }

    private void spawnDrop(Vec3d center, boolean fromTop) {
        float r = radius.getValue();
        ThreadLocalRandom rand = ThreadLocalRandom.current();
        double angle = rand.nextDouble() * Math.PI * 2.0;
        double dist = Math.sqrt(rand.nextDouble()) * r;

        double x = center.x + MathHelper.cos((float) angle) * dist;
        double z = center.z + MathHelper.sin((float) angle) * dist;
        double y = fromTop
                ? center.y + altitude.getValue() * random(0.75f, 1.0f)
                : center.y + random(-4.0f, altitude.getValue());

        int ground = surfaceY(MathHelper.floor(x), MathHelper.floor(z));
        if (!skyVisible(y, ground)) return;

        Drop drop = obtainDrop();
        drop.x = x;
        drop.y = y;
        drop.z = z;
        drop.mass = random(0.6f, 1.4f) * presetMass();
        drop.vy = -random(6.0f, 11.0f) * drop.mass;
        drop.vx = 0.0;
        drop.vz = 0.0;
        drop.phase = random(0.0f, 62.8f);
        drop.brightness = random(0.55f, 1.0f);
        drop.ground = ground;
        drop.dead = false;
        drops.add(drop);
    }

    private void updateDrops(Vec3d center, float dt) {
        int target = targetDropCount();
        float maxR = radius.getValue() + 6.0f;
        float maxRSq = maxR * maxR;
        double minY = center.y - altitude.getValue() - 12.0;

        for (int i = drops.size() - 1; i >= 0; i--) {
            Drop d = drops.get(i);
            double dx = d.x - center.x;
            double dz = d.z - center.z;
            if (d.dead || dx * dx + dz * dz > maxRSq || d.y < minY) {
                int lastIdx = drops.size() - 1;
                Drop last = drops.remove(lastIdx);
                if (i < lastIdx) {
                    drops.set(i, last);
                }
                recycleDrop(d);
            }
        }

        boolean fill = drops.size() < target / 2;
        int spawnBudget = fill ? Math.min(target - drops.size(), 900) : Math.min(target - drops.size(), 260);
        for (int i = 0; i < spawnBudget; i++) {
            spawnDrop(center, !fill);
        }

        float speedMul = fallSpeed.getValue();
        float windMul = wind.getValue() * presetWind();

        for (int i = 0, size = drops.size(); i < size; i++) {
            Drop d = drops.get(i);

            float gust = 0.65f + 0.35f * MathHelper.sin(clock * 0.55f + d.phase * 0.15f)
                    + 0.18f * MathHelper.sin(clock * 1.7f + d.phase);
            double windX = windMul * 3.1f * gust;
            double windZ = windMul * 1.7f * MathHelper.sin(clock * 0.31f + d.phase * 0.05f) * gust;

            double drag = 1.0 - Math.min(0.92, Math.abs(d.vy) / (TERMINAL_VELOCITY * d.mass));
            d.vy -= GRAVITY * d.mass * drag * dt;
            if (d.vy < -TERMINAL_VELOCITY * d.mass) d.vy = -TERMINAL_VELOCITY * d.mass;

            d.vx += (windX - d.vx) * Math.min(1.0, dt * 3.2);
            d.vz += (windZ - d.vz) * Math.min(1.0, dt * 3.2);

            double nx = d.x + d.vx * dt * speedMul;
            double ny = d.y + d.vy * dt * speedMul;
            double nz = d.z + d.vz * dt * speedMul;

            d.prevX = d.x;
            d.prevY = d.y;
            d.prevZ = d.z;

            boolean hit = false;
            if (ny <= d.ground + 2.5) {
                if (isBlocking(nx, ny, nz)) {
                    hit = true;
                } else if (ny <= d.ground - 3.0) {
                    d.dead = true;
                }
            }

            if (hit) {
                if (splashes.isValue()) addSplash(nx, ny, nz, d);
                d.dead = true;
                continue;
            }

            d.x = nx;
            d.y = ny;
            d.z = nz;
        }
    }

    private void addSplash(double x, double y, double z, Drop d) {
        if (splashList.size() > 700) return;

        double impactY = Math.floor(y) + 1.0005;
        Splash splash = obtainSplash();
        splash.x = x;
        splash.y = impactY;
        splash.z = z;
        splash.life = 0.0f;
        splash.maxLife = random(0.30f, 0.52f);
        splash.scale = (float) (0.32 + 0.22 * d.mass);
        splash.water = isWater(x, y - 0.15, z);
        splashList.add(splash);

        if (!droplets.isValue() || dropletList.size() > 1400) return;

        ThreadLocalRandom rand = ThreadLocalRandom.current();
        int shards = splash.water ? 4 : 3;
        for (int i = 0; i < shards; i++) {
            double a = rand.nextDouble() * Math.PI * 2.0;
            double sp = random(1.1f, 2.6f) * d.mass;
            Droplet drop = obtainDroplet();
            drop.x = x;
            drop.y = impactY + 0.02;
            drop.z = z;
            drop.vx = MathHelper.cos((float) a) * sp * 0.45 + d.vx * 0.08;
            drop.vz = MathHelper.sin((float) a) * sp * 0.45 + d.vz * 0.08;
            drop.vy = random(1.9f, 4.1f);
            drop.life = 0.0f;
            drop.maxLife = random(0.28f, 0.5f);
            dropletList.add(drop);
        }
    }

    private void updateDroplets(float dt) {
        for (int i = dropletList.size() - 1; i >= 0; i--) {
            Droplet dr = dropletList.get(i);
            dr.life += dt;
            if (dr.life >= dr.maxLife) {
                int lastIdx = dropletList.size() - 1;
                Droplet last = dropletList.remove(lastIdx);
                if (i < lastIdx) {
                    dropletList.set(i, last);
                }
                recycleDroplet(dr);
                continue;
            }
            dr.prevX = dr.x;
            dr.prevY = dr.y;
            dr.prevZ = dr.z;
            dr.vy -= GRAVITY * 0.55 * dt;
            dr.x += dr.vx * dt;
            dr.y += dr.vy * dt;
            dr.z += dr.vz * dt;
        }
    }

    private void updateSplashes(float dt) {
        for (int i = splashList.size() - 1; i >= 0; i--) {
            Splash s = splashList.get(i);
            s.life += dt;
            if (s.life >= s.maxLife) {
                int lastIdx = splashList.size() - 1;
                Splash last = splashList.remove(lastIdx);
                if (i < lastIdx) {
                    splashList.set(i, last);
                }
                recycleSplash(s);
            }
        }
    }

    private void updateMist(Vec3d center, float dt) {
        if (!groundMist.isValue()) {
            for (int i = 0; i < mistList.size(); i++) {
                mistPool.addLast(mistList.get(i));
            }
            mistList.clear();
            return;
        }

        int target = (int) MathHelper.clamp(22 * density.getValue() * presetDensity(), 6, MAX_MIST);
        float r = radius.getValue();
        float rSq = r * r;

        for (int i = mistList.size() - 1; i >= 0; i--) {
            Mist m = mistList.get(i);
            m.life += dt;
            double dx = m.x - center.x;
            double dz = m.z - center.z;
            m.x += m.vx * dt;
            m.z += m.vz * dt;
            if (m.life > m.maxLife || dx * dx + dz * dz > rSq) {
                int lastIdx = mistList.size() - 1;
                Mist last = mistList.remove(lastIdx);
                if (i < lastIdx) {
                    mistList.set(i, last);
                }
                recycleMist(m);
            }
        }

        ThreadLocalRandom rand = ThreadLocalRandom.current();
        while (mistList.size() < target) {
            double angle = rand.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(rand.nextDouble()) * radius.getValue() * 0.85;
            double x = center.x + MathHelper.cos((float) angle) * dist;
            double z = center.z + MathHelper.sin((float) angle) * dist;
            int ground = surfaceY(MathHelper.floor(x), MathHelper.floor(z));

            Mist m = obtainMist();
            m.x = x;
            m.z = z;
            m.y = ground + random(0.05f, 0.9f);
            m.size = random(2.2f, 5.6f);
            m.maxLife = random(2.4f, 5.5f);
            m.life = random(0.0f, 1.0f);
            m.vx = random(-0.35f, 0.35f) * wind.getValue();
            m.vz = random(-0.35f, 0.35f) * wind.getValue();
            mistList.add(m);
        }
    }

    private void updateLightning(float dt) {
        if (!lightning.isValue()) {
            flash = 0.0f;
            return;
        }
        flash = Math.max(0.0f, flash - dt * 3.4f);
        nextFlashIn -= dt;
        if (nextFlashIn <= 0.0f) {
            flash = random(0.55f, 1.0f);
            nextFlashIn = random(6.0f, 16.0f);
        }
    }

    public void renderWetSurfaceFrame(Camera camera, Matrix4f viewMatrix, Matrix4f projectionMatrix) {
        if (!isState() || !wetGround.isValue() || mc.player == null || mc.world == null) return;
        if (onlyWhenRaining.isValue() && !mc.world.isRaining()) return;

        wetParameters.wetness = wetness.getValue();
        wetParameters.puddleCoverage = puddleCoverage.getValue();
        wetParameters.reflectionStrength = reflectionStrength.getValue();
        wetParameters.maxDistance = reflectionDistance.getValue();
        wetParameters.rippleStrength = rippleStrength.getValue();
        wetParameters.rainAmount = MathHelper.clamp(
                0.55f + density.getValue() * presetDensity() * 0.28f,
                0.55f,
                1.45f
        );
        wetParameters.ripples = puddleRipples.isValue();
        wetParameters.reflectionSteps = reflectionQuality.isSelected("High")
                ? 56
                : (reflectionQuality.isSelected("Performance") ? 20 : 36);
        wetParameters.ambient = ambientLight(camera);
        wetParameters.time = clock;
        wetParameters.lightningFlash = flash;
        wetParameters.windSpeed = wind.getValue() * presetWind();
        wetParameters.skyCheck = skyCheck.isValue();
        wetParameters.rippleSize = rippleSize.getValue();
        wetParameters.rippleSpeed = rippleSpeed.getValue();
        wetParameters.rippleDensity = rippleDensity.getValue();
        wetParameters.rippleWidth = rippleWidth.getValue();

        WetSurfaceRenderer.getInstance().apply(mc, camera, viewMatrix, projectionMatrix, wetParameters);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (!isState() || mc.player == null || mc.world == null) {
            clearAll();
            return;
        }
        if (++cacheTicks > 30) {
            cacheTicks = 0;
            Arrays.fill(groundCacheKeys, 0L);
        }
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        StreamproofManager streamproof = StreamproofManager.getInstance();
        int savedCapture = streamproof.suspendCapture();
        try {
            renderWorldInternal(event);
        } finally {
            streamproof.resumeCapture(savedCapture);
        }
    }

    private void renderWorldInternal(WorldRenderEvent event) {
        if (!isState() || mc.player == null || mc.world == null || mc.gameRenderer == null) return;

        if (onlyWhenRaining.isValue() && !mc.world.isRaining()) {
            clearAll();
            return;
        }

        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) return;

        Matrix4f viewMatrix = event.getModelViewMatrix() != null ? event.getModelViewMatrix() : Render3D.lastModMat;
        Matrix4f projectionMatrix = event.getProjectionMatrix() != null ? event.getProjectionMatrix() : Render3D.lastProjMat;

        long now = System.nanoTime();
        if (lastFrameNanos == 0L) lastFrameNanos = now;
        float dt = (float) ((now - lastFrameNanos) / 1_000_000_000.0);
        lastFrameNanos = now;
        dt = MathHelper.clamp(dt, 0.0f, 0.05f);
        clock += dt;

        Vec3d cam = camera.getCameraPos();

        updateDrops(cam, dt);
        updateSplashes(dt);
        updateDroplets(dt);
        updateMist(cam, dt);
        updateLightning(dt);

        renderWetSurfaceFrame(camera, viewMatrix, projectionMatrix);
        if (drops.isEmpty() && splashList.isEmpty() && dropletList.isEmpty() && mistList.isEmpty()) return;

        float[] rgb = resolveColor();
        float ambient = ambientLight(camera);
        float brightnessMul = MathHelper.clamp(ambient + flash * 0.9f, 0.0f, 1.65f);
        float alphaMul = opacity.getValue() * brightnessMul;

        MatrixStack.Entry entry = event.getStack().peek();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

        VertexConsumer translucentBuffer = immediate.getBuffer(ClientPipelines.CRYSTAL_FILLED);
        if (groundMist.isValue()) drawMist(entry, translucentBuffer, camera, cam, rgb, alphaMul);
        drawStreaks(entry, translucentBuffer, camera, cam, rgb, alphaMul, false);
        if (splashes.isValue()) drawRipples(entry, translucentBuffer, cam, rgb, alphaMul);

        VertexConsumer additiveBuffer = immediate.getBuffer(ClientPipelines.CRYSTAL_GLOW);
        drawStreaks(entry, additiveBuffer, camera, cam, rgb, alphaMul, true);
        if (splashes.isValue()) {
            drawCrowns(entry, additiveBuffer, camera, cam, rgb, alphaMul);
            if (droplets.isValue()) drawDroplets(entry, additiveBuffer, camera, cam, rgb, alphaMul);
        }

        immediate.draw();
    }

    private void drawStreaks(MatrixStack.Entry entry, VertexConsumer buffer, Camera camera, Vec3d cam,
                             float[] rgb, float alphaMul, boolean highlight) {
        if (drops.isEmpty()) return;

        float sizeMul = dropSize.getValue();
        float r = radius.getValue();
        float fadeStart = r * 0.62f;
        float maxDist = r + 4.0f;
        float maxDistSq = maxDist * maxDist;
        float fadeStartSq = fadeStart * fadeStart;
        float invDistRange = 1.0f / (r - fadeStart + 1.0f);

        float yawRad = (float) Math.toRadians(camera.getYaw());
        float rx = (float) Math.cos(yawRad);
        float rz = (float) Math.sin(yawRad);

        for (int i = 0, size = drops.size(); i < size; i++) {
            Drop d = drops.get(i);

            double dx = d.x - cam.x;
            double dy = d.y - cam.y;
            double dz = d.z - cam.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > maxDistSq) continue;

            float distanceFade;
            float nearFade;
            if (distSq <= fadeStartSq) {
                distanceFade = 1.0f;
                if (distSq >= 0.49) {
                    nearFade = 1.0f;
                } else {
                    double dist = Math.sqrt(distSq);
                    nearFade = (float) (dist / 0.7);
                }
            } else {
                double dist = Math.sqrt(distSq);
                distanceFade = 1.0f - MathHelper.clamp((float) ((dist - fadeStart) * invDistRange), 0.0f, 1.0f);
                if (distanceFade <= 0.02f) continue;
                nearFade = 1.0f;
            }

            double speed = Math.sqrt(d.vx * d.vx + d.vy * d.vy + d.vz * d.vz);
            if (speed < 0.0001) continue;

            float length = (float) MathHelper.clamp(speed * 0.055 * sizeMul, 0.16, 2.6);
            float width = (float) (0.014 + 0.019 * d.mass) * sizeMul * (highlight ? 0.45f : 1.0f);

            float alpha = alphaMul * d.brightness * distanceFade * nearFade * (highlight ? 0.30f : 0.42f);
            if (alpha <= 0.006f) continue;
            alpha = Math.min(alpha, 0.95f);

            float half = width * 0.5f;
            float top = length * 0.5f;
            float bottom = -length * 0.5f;

            float headAlpha = alpha;
            float tailAlpha = 0.0f;
            float headWidth = half;
            float tailWidth = half * 0.35f;

            float dirX = (float) (d.vx / speed);
            float dirY = (float) (d.vy / speed);
            float dirZ = (float) (d.vz / speed);

            float topX = (float) dx - dirX * top;
            float topY = (float) dy - dirY * top;
            float topZ = (float) dz - dirZ * top;

            float botX = (float) dx - dirX * bottom;
            float botY = (float) dy - dirY * bottom;
            float botZ = (float) dz - dirZ * bottom;

            buffer.vertex(entry, topX - rx * tailWidth, topY, topZ - rz * tailWidth).color(rgb[0], rgb[1], rgb[2], tailAlpha);
            buffer.vertex(entry, topX + rx * tailWidth, topY, topZ + rz * tailWidth).color(rgb[0], rgb[1], rgb[2], tailAlpha);
            buffer.vertex(entry, botX + rx * headWidth, botY, botZ + rz * headWidth).color(rgb[0], rgb[1], rgb[2], headAlpha);
            buffer.vertex(entry, botX - rx * headWidth, botY, botZ - rz * headWidth).color(rgb[0], rgb[1], rgb[2], headAlpha);

            if (!highlight) {
                float halo = half * 2.6f;
                float haloAlpha = alpha * 0.22f;
                buffer.vertex(entry, topX - rx * halo * 0.5f, topY, topZ - rz * halo * 0.5f).color(rgb[0], rgb[1], rgb[2], 0.0f);
                buffer.vertex(entry, topX + rx * halo * 0.5f, topY, topZ + rz * halo * 0.5f).color(rgb[0], rgb[1], rgb[2], 0.0f);
                buffer.vertex(entry, botX + rx * halo, botY, botZ + rz * halo).color(rgb[0], rgb[1], rgb[2], haloAlpha);
                buffer.vertex(entry, botX - rx * halo, botY, botZ - rz * halo).color(rgb[0], rgb[1], rgb[2], haloAlpha);
            } else {
                float lensTop = bottom + length * 0.34f;
                float lensWidth = half * 1.25f;
                float ltopX = (float) dx - dirX * lensTop;
                float ltopY = (float) dy - dirY * lensTop;
                float ltopZ = (float) dz - dirZ * lensTop;
                buffer.vertex(entry, ltopX - rx * lensWidth, ltopY, ltopZ - rz * lensWidth).color(1.0f, 1.0f, 1.0f, 0.0f);
                buffer.vertex(entry, ltopX + rx * lensWidth, ltopY, ltopZ + rz * lensWidth).color(1.0f, 1.0f, 1.0f, 0.0f);
                buffer.vertex(entry, botX + rx * lensWidth, botY, botZ + rz * lensWidth).color(1.0f, 1.0f, 1.0f, alpha * 0.85f);
                buffer.vertex(entry, botX - rx * lensWidth, botY, botZ - rz * lensWidth).color(1.0f, 1.0f, 1.0f, alpha * 0.85f);
            }
        }
    }

    private void drawRipples(MatrixStack.Entry entry, VertexConsumer buffer, Vec3d cam, float[] rgb, float alphaMul) {
        if (splashList.isEmpty()) return;

        for (int i = 0, size = splashList.size(); i < size; i++) {
            Splash s = splashList.get(i);
            float progress = MathHelper.clamp(s.life / s.maxLife, 0.0f, 1.0f);
            float eased = 1.0f - (1.0f - progress) * (1.0f - progress);

            float outer = s.scale * (0.18f + eased * (s.water ? 1.35f : 0.85f));
            float inner = outer * (0.55f + 0.35f * eased);
            float alpha = alphaMul * (1.0f - progress) * (s.water ? 0.5f : 0.38f);
            if (alpha <= 0.01f) continue;

            float dx = (float) (s.x - cam.x);
            float dy = (float) (s.y - cam.y);
            float dz = (float) (s.z - cam.z);

            for (int seg = 0; seg < RIPPLE_SEGMENTS; seg++) {
                float ix0 = RIPPLE_COS[seg] * inner;
                float iz0 = RIPPLE_SIN[seg] * inner;
                float ix1 = RIPPLE_COS[seg + 1] * inner;
                float iz1 = RIPPLE_SIN[seg + 1] * inner;
                float ox0 = RIPPLE_COS[seg] * outer;
                float oz0 = RIPPLE_SIN[seg] * outer;
                float ox1 = RIPPLE_COS[seg + 1] * outer;
                float oz1 = RIPPLE_SIN[seg + 1] * outer;

                buffer.vertex(entry, dx + ix0, dy, dz + iz0).color(rgb[0], rgb[1], rgb[2], alpha);
                buffer.vertex(entry, dx + ix1, dy, dz + iz1).color(rgb[0], rgb[1], rgb[2], alpha);
                buffer.vertex(entry, dx + ox1, dy, dz + oz1).color(rgb[0], rgb[1], rgb[2], 0.0f);
                buffer.vertex(entry, dx + ox0, dy, dz + oz0).color(rgb[0], rgb[1], rgb[2], 0.0f);
            }
        }
    }

    private void drawCrowns(MatrixStack.Entry entry, VertexConsumer buffer, Camera camera, Vec3d cam, float[] rgb, float alphaMul) {
        if (splashList.isEmpty()) return;

        float yawRad = (float) Math.toRadians(camera.getYaw());
        float rx = (float) Math.cos(yawRad);
        float rz = (float) Math.sin(yawRad);

        for (int i = 0, size = splashList.size(); i < size; i++) {
            Splash s = splashList.get(i);
            float progress = MathHelper.clamp(s.life / s.maxLife, 0.0f, 1.0f);
            if (progress > 0.55f) continue;

            float local = progress / 0.55f;
            float height = s.scale * (0.55f * MathHelper.sin(local * (float) Math.PI));
            float alpha = alphaMul * (1.0f - local) * 0.32f;
            if (alpha <= 0.01f || height <= 0.005f) continue;

            float dx = (float) (s.x - cam.x);
            float dy = (float) (s.y - cam.y);
            float dz = (float) (s.z - cam.z);

            float base = s.scale * 0.16f;
            float topW = base * 0.25f;

            buffer.vertex(entry, dx - rx * topW, dy + height, dz - rz * topW).color(rgb[0], rgb[1], rgb[2], 0.0f);
            buffer.vertex(entry, dx + rx * topW, dy + height, dz + rz * topW).color(rgb[0], rgb[1], rgb[2], 0.0f);
            buffer.vertex(entry, dx + rx * base, dy, dz + rz * base).color(rgb[0], rgb[1], rgb[2], alpha);
            buffer.vertex(entry, dx - rx * base, dy, dz - rz * base).color(rgb[0], rgb[1], rgb[2], alpha);
        }
    }

    private void drawDroplets(MatrixStack.Entry entry, VertexConsumer buffer, Camera camera, Vec3d cam, float[] rgb, float alphaMul) {
        if (dropletList.isEmpty()) return;

        float sizeMul = dropSize.getValue();
        float yawRad = (float) Math.toRadians(camera.getYaw());
        float rx = (float) Math.cos(yawRad);
        float rz = (float) Math.sin(yawRad);

        for (int i = 0, size = dropletList.size(); i < size; i++) {
            Droplet d = dropletList.get(i);
            float progress = MathHelper.clamp(d.life / d.maxLife, 0.0f, 1.0f);
            float alpha = alphaMul * (1.0f - progress) * 0.5f;
            if (alpha <= 0.01f) continue;

            double speed = Math.sqrt(d.vx * d.vx + d.vy * d.vy + d.vz * d.vz);
            float length = (float) MathHelper.clamp(speed * 0.03 * sizeMul, 0.04, 0.4);
            float width = 0.016f * sizeMul;

            float dx = (float) (d.x - cam.x);
            float dy = (float) (d.y - cam.y);
            float dz = (float) (d.z - cam.z);

            float dirX = speed > 0.0001 ? (float) (d.vx / speed) : 0.0f;
            float dirY = speed > 0.0001 ? (float) (d.vy / speed) : -1.0f;
            float dirZ = speed > 0.0001 ? (float) (d.vz / speed) : 0.0f;

            float halfLen = length * 0.5f;
            float topX = dx - dirX * halfLen;
            float topY = dy - dirY * halfLen;
            float topZ = dz - dirZ * halfLen;
            float botX = dx + dirX * halfLen;
            float botY = dy + dirY * halfLen;
            float botZ = dz + dirZ * halfLen;

            float topW = width * 0.4f;

            buffer.vertex(entry, topX - rx * topW, topY, topZ - rz * topW).color(rgb[0], rgb[1], rgb[2], 0.0f);
            buffer.vertex(entry, topX + rx * topW, topY, topZ + rz * topW).color(rgb[0], rgb[1], rgb[2], 0.0f);
            buffer.vertex(entry, botX + rx * width, botY, botZ + rz * width).color(rgb[0], rgb[1], rgb[2], alpha);
            buffer.vertex(entry, botX - rx * width, botY, botZ - rz * width).color(rgb[0], rgb[1], rgb[2], alpha);
        }
    }

    private void drawMist(MatrixStack.Entry entry, VertexConsumer buffer, Camera camera, Vec3d cam, float[] rgb, float alphaMul) {
        if (mistList.isEmpty()) return;

        float yawRad = (float) Math.toRadians(camera.getYaw());
        float rx = (float) Math.cos(yawRad);
        float rz = (float) Math.sin(yawRad);

        for (int i = 0, size = mistList.size(); i < size; i++) {
            Mist mist = mistList.get(i);
            float progress = MathHelper.clamp(mist.life / mist.maxLife, 0.0f, 1.0f);
            float fade = MathHelper.sin(progress * (float) Math.PI);
            float alpha = alphaMul * fade * 0.05f;
            if (alpha <= 0.004f) continue;

            float dx = (float) (mist.x - cam.x);
            float dy = (float) (mist.y - cam.y);
            float dz = (float) (mist.z - cam.z);

            float half = mist.size * 0.5f;
            float top = mist.size * 0.42f;

            buffer.vertex(entry, dx - rx * half, dy + top, dz - rz * half).color(rgb[0], rgb[1], rgb[2], 0.0f);
            buffer.vertex(entry, dx + rx * half, dy + top, dz + rz * half).color(rgb[0], rgb[1], rgb[2], 0.0f);
            buffer.vertex(entry, dx + rx * half, dy, dz + rz * half).color(rgb[0], rgb[1], rgb[2], alpha);
            buffer.vertex(entry, dx - rx * half, dy, dz - rz * half).color(rgb[0], rgb[1], rgb[2], alpha);
        }
    }

    private float ambientLight(Camera camera) {
        try {
            Vec3d pos = camera.getCameraPos();
            scratchPos.set(MathHelper.floor(pos.x), MathHelper.floor(pos.y), MathHelper.floor(pos.z));
            int light = mc.world.getBaseLightLevel(scratchPos, 0);
            return MathHelper.clamp(light / 15.0f, 0.3f, 1.0f);
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }

    private static final class Drop {
        double x, y, z;
        double prevX, prevY, prevZ;
        double vx, vy, vz;
        double mass = 1.0;
        double ground;
        float phase;
        float brightness = 1.0f;
        boolean dead;
    }

    private static final class Droplet {
        double x, y, z;
        double prevX, prevY, prevZ;
        double vx, vy, vz;
        float life;
        float maxLife = 0.4f;
    }

    private static final class Splash {
        double x, y, z;
        float life;
        float maxLife = 0.4f;
        float scale = 0.4f;
        boolean water;
    }

    private static final class Mist {
        double x, y, z;
        double vx, vz;
        float size = 3.0f;
        float life;
        float maxLife = 4.0f;
    }
}
