package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.math.Projection;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.timer.StopWatch;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector4d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SoundESP extends ModuleStructure {
    public static SoundESP getInstance() {
        return Instance.get(SoundESP.class);
    }

    private final List<Circle> circles = Collections.synchronizedList(new ArrayList<>());
    private final List<SoundEntry> sounds = Collections.synchronizedList(new ArrayList<>());

    private static final Identifier CIRCLE_TEXTURE = Identifier.of("ezdlc", "images/circle/circle.png");
    private static final RenderLayer CIRCLE_LAYER = ClientPipelines.BLOOM_ESP_NO_DEPTH.apply(CIRCLE_TEXTURE);
    private static final Box SOUND_BOX = new Box(0, 0, 0, 0, 0.2, 0);

    private final SliderSettings maxRange = new SliderSettings("Max Range", "Maximum distance to display sounds")
            .range(0, 100)
            .setValue(30);

    private final SliderSettings maxSize = new SliderSettings("Max Size", "Maximum circle size")
            .range(0.5f, 5.0f)
            .setValue(2.0f);

    private final SliderSettings speed = new SliderSettings("Speed", "Animation speed in ms")
            .range(300f, 3000f)
            .setValue(1200f);

    private final SliderSettings minVolume = new SliderSettings("Min Volume", "Minimum sound volume to display")
            .range(0.0f, 1.0f)
            .setValue(0.05f);

    private final ColorSetting color1 = new ColorSetting("Color 1", "First color")
            .value(ColorUtil.getColor(255, 80, 80, 255));

    private final ColorSetting color2 = new ColorSetting("Color 2", "Second color")
            .value(ColorUtil.getColor(255, 255, 255, 255));

    private final BooleanSetting tags = new BooleanSetting("Tags", "Show sound name tag")
            .setValue(false);

    private final SliderSettings tagSize = new SliderSettings("Tag Size", "Tag size")
            .range(5f, 10f)
            .setValue(5.5f)
            .visible(tags::isValue);

    private final CMData cmData;

    public SoundESP() {
        super("SoundESP", "ESP for sounds", ModuleCategory.RENDER);
        settings(maxRange, maxSize, speed, minVolume, color1, color2, tags, tagSize);

        cmData = Initialization.getInstance().getManager().getCmData();
    }

    public void onPlaySound(SoundInstance sound) {
        if (!isState() || mc.player == null || mc.world == null || sound == null) return;

        if (sound.isRelative()) return;
        if (sound.getAttenuationType() == SoundInstance.AttenuationType.NONE) return;

        SoundCategory category = sound.getCategory();
        if (category == null || category == SoundCategory.MASTER || category == SoundCategory.MUSIC || category == SoundCategory.UI || category == SoundCategory.RECORDS) {
            return;
        }

        if (sound.getSound() == null) {
            sound.getSoundSet(mc.getSoundManager());
        }

        float volume;
        try {
            volume = sound.getVolume();
        } catch (Exception e) {
            volume = 1.0f;
        }

        if (volume < minVolume.getValue()) {
            return;
        }

        double x = sound.getX();
        double y = sound.getY();
        double z = sound.getZ();

        Vec3d soundPos = new Vec3d(x, y, z);
        if (!soundPos.isInRange(mc.player.getEntityPos(), maxRange.getValue())) return;

        boolean nearEnemy = false;
        for (CMPlayer player : cmData.getPlayers()) {
            if (!player.isAlive()) continue;
            if (soundPos.isInRange(player.getLerpedPos(), 2.5)) {
                if (player.isTeammate()) {
                    return;
                }
                nearEnemy = true;
            }
        }

        if (!nearEnemy && soundPos.isInRange(mc.player.getEntityPos(), 1.5)) return;

        synchronized (circles) {
            for (Circle c : circles) {
                if (c.pos().squaredDistanceTo(soundPos) < 0.5 && c.timer().elapsedTime() < 150) {
                    return;
                }
            }
        }

        double floorY = y;
        BlockPos blockPos = BlockPos.ofFloored(x, y, z);
        for (int dy = 0; dy <= 3; dy++) {
            BlockPos checkPos = blockPos.down(dy);
            VoxelShape shape = mc.world.getBlockState(checkPos).getCollisionShape(mc.world, checkPos);
            if (!shape.isEmpty()) {
                floorY = checkPos.getY() + shape.getMax(Direction.Axis.Y);
                break;
            }
        }

        Vec3d renderPos = new Vec3d(x, floorY + 0.02, z);
        circles.add(new Circle(renderPos, new StopWatch()));

        if (tags.isValue()) {
            Identifier id = sound.getId();
            String name = id != null ? id.getPath() : "sound";
            name = name.replace("block.", "").replace("entity.", "").replace(".", " ");
            sounds.add(new SoundEntry(x, floorY + 0.5, z, name));
        }
    }

    @EventHandler
    public void on(TickEvent e) {
        sounds.removeIf(SoundEntry::shouldRemove);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        long maxTime = (long) speed.getValue();

        synchronized (circles) {
            circles.removeIf(circle -> circle.timer.elapsedTime() > maxTime);

            if (circles.isEmpty()) return;

            MatrixStack matrices = e.getStack();
            VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();
            Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();

            for (Circle circle : circles) {
                renderSingleCircle(matrices, immediate, circle, cameraPos);
            }

            immediate.draw();
        }
    }

    private void renderSingleCircle(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Circle circle, Vec3d cameraPos) {
        float lifeTime = circle.timer.elapsedTime();
        float maxTime = speed.getValue();
        float progress = Math.min(lifeTime / maxTime, 1.0f);

        if (progress >= 1.0f) return;

        float scale = progress * maxSize.getValue();
        float alpha = 1.0f - progress;

        int c1 = color1.getColor();
        int c2 = color2.getColor();
        int blendedColor = ColorUtil.lerpColor(c1, c2, progress);
        int finalColor = ColorUtil.multAlpha(blendedColor, alpha);

        renderCircle(matrices, immediate, circle.pos(), scale, finalColor, cameraPos);
    }

    private void renderCircle(MatrixStack matrices, VertexConsumerProvider.Immediate immediate,
                              Vec3d pos, float size, int color, Vec3d cameraPos) {
        VertexConsumer buffer = immediate.getBuffer(CIRCLE_LAYER);

        matrices.push();

        float x = (float) (pos.x - cameraPos.x);
        float y = (float) (pos.y - cameraPos.y);
        float z = (float) (pos.z - cameraPos.z);

        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float half = size / 2.0f;

        buffer.vertex(matrix, -half, -half, 0).texture(0, 0).color(color);
        buffer.vertex(matrix, half, -half, 0).texture(1, 0).color(color);
        buffer.vertex(matrix, half, half, 0).texture(1, 1).color(color);
        buffer.vertex(matrix, -half, half, 0).texture(0, 1).color(color);

        matrices.pop();
    }

    @EventHandler
    public void on(DrawEvent e) {
        if (!tags.isValue()) return;

        synchronized (sounds) {
            for (SoundEntry s : sounds) {
                Vector4d tag4d = Projection.getVector4D(s.pos, SOUND_BOX);
                if (tag4d != null && !Projection.cantSee(tag4d)) {
                    drawTag(s, Projection.centerX(tag4d), tag4d.y - 2);
                }
            }
        }
    }

    @Override
    public void deactivate() {
        sounds.clear();
        circles.clear();
    }

    private void drawTag(SoundEntry s, double centerX, double startY) {
        if (mc.player == null) return;

        float size = this.tagSize.getValue();

        String text = s.name;
        float totalWidth = Fonts.TEST.getWidth(text, size);
        float height = Fonts.TEST.getHeight(size);

        float posX = (float) centerX - totalWidth / 2;
        float posY = (float) startY - height;

        Render2D.rect(posX - 4, posY - 1.25f, totalWidth + 8, height + 2, 0x80000000, 2f);

        Fonts.TEST.draw(text, posX, posY, size, 0xFFFFFFFF);
    }

    public record Circle(Vec3d pos, StopWatch timer) {}

    private static class SoundEntry {
        final Vec3d pos;
        String name;
        int ticks;

        public SoundEntry(double x, double y, double z, String name) {
            this.pos = new Vec3d(x, y, z);
            this.name = name;
            this.ticks = 40;
        }

        public boolean shouldRemove() {
            return ticks-- <= 0;
        }
    }
}