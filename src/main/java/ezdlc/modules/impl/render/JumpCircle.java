package ezdlc.modules.impl.render;

import ezdlc.IMinecraft;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.JumpEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.ColorUtil;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import ezdlc.util.timer.StopWatch;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class JumpCircle extends ModuleStructure implements IMinecraft {

    private final List<Circle> circles = new ArrayList<>();

    private static final Identifier CIRCLE_TEXTURE = Identifier.of("ezdlc", "images/circle/circle.png");
    private static final Identifier GLOW_TEXTURE = Identifier.of("ezdlc", "images/particle/glow.png");
    private static final RenderLayer CIRCLE_LAYER = ClientPipelines.BLOOM_ESP.apply(CIRCLE_TEXTURE);
    private static final RenderLayer GLOW_LAYER = ClientPipelines.BLOOM_ESP.apply(GLOW_TEXTURE);

    final SliderSettings maxSize = new SliderSettings("Max Size", "Maximum circle size")
            .setValue(2f)
            .range(1.0f, 2.0f);

    final SliderSettings speed = new SliderSettings("Speed", "Animation speed")
            .setValue(2000f)
            .range(1000f, 2000f);

    final BooleanSetting glow = new BooleanSetting("Glow", "Glow effect")
            .setValue(true);

    final ColorSetting color1 = new ColorSetting("Color 1", "First color")
            .value(ColorUtil.getColor(137, 97, 72, 255));

    final ColorSetting color2 = new ColorSetting("Color 2", "Second color")
            .value(ColorUtil.getColor(255, 255, 255, 255));

    private static final int SEGMENTS = 64;
    private static final float[] COS_64 = new float[65];
    private static final float[] SIN_64 = new float[65];
    private static final float[] COS_16 = new float[16];
    private static final float[] SIN_16 = new float[16];

    static {
        for (int i = 0; i <= 64; i++) {
            float angle = (float) (2 * Math.PI * i / 64);
            COS_64[i] = (float) Math.cos(angle);
            SIN_64[i] = (float) Math.sin(angle);
        }
        for (int i = 0; i < 16; i++) {
            float angle = (float) (2 * Math.PI * i / 16);
            COS_16[i] = (float) Math.cos(angle);
            SIN_16[i] = (float) Math.sin(angle);
        }
    }

    public JumpCircle() {
        super("JumpCircle", "Jump Circle", ModuleCategory.RENDER);
        settings(maxSize, speed, glow, color1, color2);
    }

    @EventHandler
    public void onJump(JumpEvent event) {
        if (mc.player == null || event.getPlayer() != mc.player) return;

        Vec3d pos = new Vec3d(
                mc.player.getX(),
                Math.floor(mc.player.getY()) + 0.001,
                mc.player.getZ()
        );
        circles.add(new Circle(pos, new StopWatch()));
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        long maxTime = (long) speed.getValue();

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

    private void renderSingleCircle(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Circle circle, Vec3d cameraPos) {
        float lifeTime = circle.timer.elapsedTime();
        float maxTime = speed.getValue();
        float progress = Math.min(lifeTime / maxTime, 1f);

        if (progress >= 1f) return;

        float easedProgress = bounceOut(progress);
        float scale = easedProgress * maxSize.getValue();

        float fadeInDuration = 0.15f;
        float glowStart = 0.65f;
        float fadeOutStart = 0.85f;
        float alpha;

        if (progress < fadeInDuration) {
            alpha = progress / fadeInDuration;
        } else if (progress >= fadeOutStart) {
            float fadeOutProgress = (progress - fadeOutStart) / (1f - fadeOutStart);
            alpha = 1f - fadeOutProgress;

            float glowProgress = (progress - glowStart) / (fadeOutStart - glowStart);
            float glowPulse = (float) (Math.sin(glowProgress * Math.PI * 3) * 0.3 + 0.3);
            alpha += glowPulse * (1f - fadeOutProgress);
        } else if (progress > glowStart) {
            float glowProgress = (progress - glowStart) / (fadeOutStart - glowStart);
            float glowPulse = (float) (Math.sin(glowProgress * Math.PI * 3) * 0.3 + 0.3);
            alpha = 1f + glowPulse;
        } else {
            alpha = 1f;
        }

        alpha = Math.max(0f, Math.min(1f, alpha));

        float rotationOffset = (lifeTime / 1000f) * 0.5f * 360f;

        Vec3d circlePos = circle.pos();

        if (glow.isValue()) {
            renderGradientGlow(matrices, immediate, circlePos, scale, alpha * 0.1f, rotationOffset, cameraPos);
        }

        renderGradientCircle(matrices, immediate, circlePos, scale, alpha, rotationOffset, cameraPos);
    }

    private void renderGradientCircle(MatrixStack matrices, VertexConsumerProvider.Immediate immediate,
                                      Vec3d pos, float size, float alpha, float rotationOffset, Vec3d cameraPos) {
        VertexConsumer buffer = immediate.getBuffer(CIRCLE_LAYER);

        matrices.push();

        float x = (float) (pos.x - cameraPos.x);
        float y = (float) (pos.y - cameraPos.y);
        float z = (float) (pos.z - cameraPos.z);

        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f));

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float radius = size / 2f;

        int c1 = color1.getColor();
        int c2 = color2.getColor();

        for (int i = 0; i < SEGMENTS; i++) {
            float t = (float) i / SEGMENTS;
            float tNext = (float) (i + 1) / SEGMENTS;

            float adjustedT = (t + rotationOffset / 360f) % 1f;
            float adjustedTNext = (tNext + rotationOffset / 360f) % 1f;

            int currentColor = getGradientColor(c1, c2, adjustedT, alpha);
            int nextColor = getGradientColor(c1, c2, adjustedTNext, alpha);

            float x1 = COS_64[i] * radius;
            float z1 = SIN_64[i] * radius;
            float x2 = COS_64[i + 1] * radius;
            float z2 = SIN_64[i + 1] * radius;

            float u1 = 0.5f + 0.5f * COS_64[i];
            float v1 = 0.5f + 0.5f * SIN_64[i];
            float u2 = 0.5f + 0.5f * COS_64[i + 1];
            float v2 = 0.5f + 0.5f * SIN_64[i + 1];

            int centerColor = ColorUtil.lerpColor(currentColor, nextColor, 0.5f);

            buffer.vertex(matrix, 0, 0, 0).texture(0.5f, 0.5f).color(centerColor);
            buffer.vertex(matrix, x1, z1, 0).texture(u1, v1).color(currentColor);
            buffer.vertex(matrix, x2, z2, 0).texture(u2, v2).color(nextColor);
            buffer.vertex(matrix, x2, z2, 0).texture(u2, v2).color(nextColor);
        }

        matrices.pop();
    }

    private void renderGradientGlow(MatrixStack matrices, VertexConsumerProvider.Immediate immediate,
                                    Vec3d pos, float scale, float alpha, float rotationOffset, Vec3d cameraPos) {
        int c1 = color1.getColor();
        int c2 = color2.getColor();

        matrices.push();
        float x = (float) (pos.x - cameraPos.x);
        float y = (float) (pos.y - cameraPos.y);
        float z = (float) (pos.z - cameraPos.z);
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f));
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        VertexConsumer buffer = immediate.getBuffer(GLOW_LAYER);

        for (int layer = 0; layer < 3; layer++) {
            float layerScale = scale * (1.3f + layer * 0.4f);
            float layerAlpha = alpha * (0.35f - layer * 0.1f);
            float radius = (layerScale / 2f) * 0.8f;
            float glowSize = layerScale * 0.4f;
            float half = glowSize / 2f;

            for (int i = 0; i < 16; i++) {
                float t = (float) i / 16f;
                float adjustedT = (t + rotationOffset / 360f) % 1f;
                int glowColor = getGradientColor(c1, c2, adjustedT, layerAlpha);

                float gx = COS_16[i] * radius;
                float gz = SIN_16[i] * radius;

                buffer.vertex(matrix, gx - half, gz - half, 0).texture(0, 0).color(glowColor);
                buffer.vertex(matrix, gx + half, gz - half, 0).texture(1, 0).color(glowColor);
                buffer.vertex(matrix, gx + half, gz + half, 0).texture(1, 1).color(glowColor);
                buffer.vertex(matrix, gx - half, gz + half, 0).texture(0, 1).color(glowColor);
            }
        }

        float coreAlpha = alpha * 0.2f;
        int coreColor1 = ColorUtil.multAlpha(c1, coreAlpha);
        int coreColor2 = ColorUtil.multAlpha(c2, coreAlpha);
        int mixedCore = ColorUtil.lerpColor(coreColor1, coreColor2, 0.5f);
        float coreHalf = (scale * 2.5f) / 2f;

        buffer.vertex(matrix, -coreHalf, -coreHalf, 0).texture(0, 0).color(mixedCore);
        buffer.vertex(matrix, coreHalf, -coreHalf, 0).texture(1, 0).color(mixedCore);
        buffer.vertex(matrix, coreHalf, coreHalf, 0).texture(1, 1).color(mixedCore);
        buffer.vertex(matrix, -coreHalf, coreHalf, 0).texture(0, 1).color(mixedCore);

        matrices.pop();
    }

    private int getGradientColor(int c1, int c2, float t, float alpha) {
        float gradientT = t <= 0.5f ? t * 2f : (1f - t) * 2f;
        int color = ColorUtil.lerpColor(c1, c2, gradientT);
        return ColorUtil.multAlpha(color, alpha);
    }

    private float bounceOut(float value) {
        float n1 = 7.5625f;
        float d1 = 2.75f;
        if (value < 1.0f / d1) {
            return n1 * value * value;
        } else if (value < 2.0f / d1) {
            return n1 * (value -= 1.5f / d1) * value + 0.75f;
        } else if (value < 2.5f / d1) {
            return n1 * (value -= 2.25f / d1) * value + 0.9375f;
        } else {
            return n1 * (value -= 2.625f / d1) * value + 0.984375f;
        }
    }

    public record Circle(Vec3d pos, StopWatch timer) {}
}