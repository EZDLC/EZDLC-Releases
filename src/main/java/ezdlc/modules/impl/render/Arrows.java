package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.animations.*;
import ezdlc.countermine.combat.PenetrationUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Arrows extends ModuleStructure {
    public static Arrows getInstance() {
        return Instance.get(Arrows.class);
    }

    private static final Identifier ARROW_TEXTURE = Identifier.of("ezdlc", "textures/world/arrow.png");

    public SliderSettings arrowsDistance = new SliderSettings("Distance", "Distance from crosshair")
            .range(1.0f, 20.0f)
            .setValue(20.0f);

    BooleanSetting onlyVisible = new BooleanSetting("Only Visible", "Show arrows only for visible players")
            .setValue(false);

    BooleanSetting notVisible = new BooleanSetting("Hide Visible", "Show arrows only for hidden players")
            .setValue(false)
            .visible(() -> !onlyVisible.isValue());

    ColorSetting enemyColor = new ColorSetting("Enemy Color", "Arrow color for enemies")
            .value(0xFFFB0000);

    ColorSetting enemySeeColor = new ColorSetting("Visible Enemy Color", "Arrow color for visible enemies")
            .value(0xFFFB0000)
            .visible(() -> !onlyVisible.isValue());

    ColorSetting enemySmokeColor = new ColorSetting("Smoke Enemy Color", "Arrow color for enemies in smoke")
            .value(0xFF5C5C5C)
            .visible(() -> !onlyVisible.isValue());

    BooleanSetting teammateRender = new BooleanSetting("Render Teammates", "Show arrows for teammates")
            .setValue(false);

    ColorSetting teammateColor = new ColorSetting("Teammate Color", "Arrow color for teammates")
            .value(0xFF00FF00)
            .visible(() -> teammateRender.isValue());

    private final SmoothAnimation animationStep = new SmoothAnimation();
    private final SmoothAnimation animatedYaw = new SmoothAnimation();
    private final SmoothAnimation animatedPitch = new SmoothAnimation();
    private final SmoothAnimation animatedCameraYaw = new SmoothAnimation();

    private final Map<UUID, Arrow> arrowMap = new HashMap<>();

    private final CMData cmData;

    public Arrows() {
        super("Arrows", "Shows arrows pointing towards players", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("Main"),
                arrowsDistance, onlyVisible, notVisible,
                new SeparatorSetting("Enemies"),
                enemyColor, enemySeeColor, enemySmokeColor,
                new SeparatorSetting("Teammates"),
                teammateRender, teammateColor
        );

        cmData = Initialization.getInstance().getManager().getCmData();
    }

    @Override
    public void deactivate() {
        arrowMap.clear();
    }

    @EventHandler
    public void onDraw(DrawEvent event) {
        if (mc.player == null || mc.world == null || mc.player.getGameMode() == GameMode.SPECTATOR) return;

        DrawContext context = event.getDrawContext();
        float partialTicks = event.getPartialTicks();

        animationStep.update();
        animatedYaw.update();
        animatedPitch.update();
        animatedCameraYaw.update();

        float size = 45 + arrowsDistance.getValue();

        if (mc.currentScreen instanceof InventoryScreen) {
            size += 80;
        }

        if (mc.player.isSneaking()) {
            size -= 20;
        }

        if (isMoving()) {
            size += 10;
        }

        float strafeInput = mc.player.input.getMovementInput().x;
        float forwardInput = mc.player.input.getMovementInput().y;

        animatedYaw.run(strafeInput * 5, 0.75, Easings.EXPO_OUT);
        animatedPitch.run(forwardInput * 5, 0.75, Easings.EXPO_OUT);
        animatedCameraYaw.run(mc.gameRenderer.getCamera().getYaw(), 0.75, Easings.EXPO_OUT, true);
        animationStep.run(size, 1.0, Easings.EXPO_OUT, false);

        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || !player.isAlive()) continue;

            Arrow arrow = arrowMap.computeIfAbsent(player.getUuid(), u -> new Arrow(player, createFadeAnimation()));
            arrow.updated = true;
        }

        arrowMap.values().removeIf(arrow -> {
            if (!arrow.updated) return true;
            arrow.updated = false;
            return false;
        });

        if (arrowMap.isEmpty()) return;

        int screenWidth = mc.getWindow().getScaledWidth();
        int screenHeight = mc.getWindow().getScaledHeight();
        float centerX = screenWidth / 2f;
        float centerY = screenHeight / 2f;

        double cameraYaw = animatedCameraYaw.getValue();
        float yawRad = (float) Math.toRadians(cameraYaw);
        double cos = MathHelper.cos(yawRad);
        double sin = MathHelper.sin(yawRad);

        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        double camX = cameraPos.x;
        double camZ = cameraPos.z;

        double animStep = animationStep.getValue();
        double animYaw = animatedYaw.getValue();
        double animPitch = animatedPitch.getValue();

        boolean onlyVis = onlyVisible.isValue();
        boolean notVis = notVisible.isValue();
        int visEnemyCol = enemySeeColor.getColor();
        int inVisEnemyCol = enemyColor.getColor();
        boolean distinctSeeColor = visEnemyCol != inVisEnemyCol;
        EffectTracker effectTracker = EffectTracker.getInstance();

        for (Arrow arrow : arrowMap.values()) {
            CMPlayer player = arrow.player;
            if (player == null) continue;

            if (player.getLerpedPos().isInRange(mc.player.getEntityPos(), 1.5)) continue;

            boolean isTeammate = player.isTeammate();
            if (isTeammate && !teammateRender.isValue()) continue;

            boolean canSee = false;
            if (!isTeammate) {
                boolean needsSeeCheck = onlyVis || notVis || distinctSeeColor;
                canSee = needsSeeCheck && PenetrationUtil.canSeeFast(player, 0.15);

                if (onlyVis && !canSee) continue;
                if (!onlyVis && notVis && !canSee) continue;
            }

            float animValue = arrow.fadeAnimation.getOutput().floatValue();
            if (animValue <= 0.001f) continue;

            Vec3d currentPos = player.getPos();
            Vec3d prevPos = player.getPrevPos();
            if (prevPos == null) prevPos = currentPos;

            double playerX = prevPos.x + (currentPos.x - prevPos.x) * partialTicks - camX;
            double playerZ = prevPos.z + (currentPos.z - prevPos.z) * partialTicks - camZ;

            double rotY = -(playerZ * cos - playerX * sin);
            double rotX = -(playerX * cos + playerZ * sin);

            double angleRad = Math.atan2(rotY, rotX);
            float angle = (float) Math.toDegrees(angleRad);

            double radius = animStep * animValue;
            double x2 = radius * MathHelper.cos((float) angleRad) + centerX + animYaw;
            double y2 = radius * MathHelper.sin((float) angleRad) + centerY + animPitch;

            int color = applyAlpha(isTeammate
                            ? teammateColor.getColor()
                            : (effectTracker != null && effectTracker.isEntityInSmoke(player)) ? enemySmokeColor.getColorWithAlpha() : canSee ? visEnemyCol : inVisEnemyCol,
                    animValue
            );

            drawArrow(context, (float) x2, (float) y2, angle, color, 1);
        }
    }

    private Animation createFadeAnimation() {
        Animation anim = new EaseInOutQuad().setMs(300).setValue(1.0);
        anim.setDirection(Direction.FORWARDS);
        return anim;
    }

    private void drawArrow(DrawContext context, float x, float y, float angle, int color, float scale) {
        float size = 17 * scale;
        float halfSize = size / 2.0f;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().rotate((float) Math.toRadians(angle + 90.0f));

        int intSize = (int) size;

        context.drawTexture(
                RenderPipelines.GUI_TEXTURED,
                ARROW_TEXTURE,
                (int) (1 - halfSize),
                (int) (-5.5f),
                0, 0,
                intSize, intSize,
                intSize, intSize,
                color
        );

        context.getMatrices().popMatrix();
    }

    private int applyAlpha(int color, float alpha) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (int) (alpha * 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private boolean isMoving() {
        return mc.player.input.getMovementInput().y != 0 || mc.player.input.getMovementInput().x != 0;
    }

    private static class Arrow {
        final CMPlayer player;
        final Animation fadeAnimation;
        boolean updated = true;

        Arrow(CMPlayer player, Animation fadeAnimation) {
            this.player = player;
            this.fadeAnimation = fadeAnimation;
        }
    }
}