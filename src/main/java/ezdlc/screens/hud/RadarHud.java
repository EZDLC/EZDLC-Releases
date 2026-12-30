package ezdlc.screens.hud;

import ezdlc.Initialization;
import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.trackers.item.ItemType;
import ezdlc.modules.impl.render.RadarHack;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.util.animations.Direction;
import ezdlc.util.render.Render2D;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class RadarHud extends AbstractHudElement {

    private static final Identifier BOMB_TEXTURE = Identifier.of("ezdlc", "textures/cm/grenades/bomb.png");
    private static final float RADIUS = 5.5f;
    private static final float PADDING = 5.0f;
    private static final float FADE_SPEED = 8.0f;

    private final Map<UUID, DotState> dotStates = new HashMap<>();
    private long lastDrawNs = 0L;

    public RadarHud() {
        super("Radar", 12, 160, 110, 110, true);
        stopAnimation();
    }

    @Override
    public float getRoundingRadius() {
        return RADIUS;
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        RadarHack radar = RadarHack.getInstance();
        boolean active = radar != null && radar.isState();
        if (active) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        RadarHack radar = RadarHack.getInstance();
        if (radar == null) return;
        if (mc.player == null || mc.world == null) return;

        float alpha = alphaInt / 255.0f;
        long nowNs = System.nanoTime();
        float dt = lastDrawNs > 0L
                ? (float) Math.min(0.05, Math.max(0.001, (nowNs - lastDrawNs) / 1_000_000_000.0))
                : 0.016f;
        lastDrawNs = nowNs;
        float blend = Math.min(1.0f, dt * FADE_SPEED);

        float size = radar.size.getValue();
        int intSize = Math.round(size);
        setWidth(intSize);
        setHeight(intSize);

        float x = getX();
        float y = getY();
        float cx = x + size * 0.5f;
        float cy = y + size * 0.5f;
        float innerHalf = Math.max(8.0f, size * 0.5f - PADDING);

        HudStyle.drawPill(context, x, y, size, size, alpha, RADIUS, HudStyle.ROW_BG_ALPHA);

        int lineColor = ColorMath.rgba(255, 255, 255, (int) (22 * alpha));
        Render2D.rect(x + PADDING, cy - 0.25f, size - PADDING * 2.0f, 0.5f, lineColor);
        Render2D.rect(cx - 0.25f, y + PADDING, 0.5f, size - PADDING * 2.0f, lineColor);

        int ringColor = ColorMath.rgba(255, 255, 255, (int) (26 * alpha));
        Render2D.drawCircle(cx, cy, innerHalf * 0.5f, 0.5f, ringColor);
        Render2D.drawCircle(cx, cy, innerHalf, 0.5f, ringColor);

        boolean rotate = radar.rotate.isValue();
        float tickDelta = mc.getRenderTickCounter().getTickProgress(false);
        double playerX = MathHelper.lerp(tickDelta, mc.player.lastX, mc.player.getX());
        double playerZ = MathHelper.lerp(tickDelta, mc.player.lastZ, mc.player.getZ());
        float yaw = MathHelper.lerpAngleDegrees(tickDelta, mc.player.lastYaw, mc.player.getYaw());
        double yawRad = Math.toRadians(yaw);
        double sinYaw = Math.sin(yawRad);
        double cosYaw = Math.cos(yawRad);

        if (radar.showViewCone.isValue()) {
            float coneRadius = Math.min(20.0f, innerHalf * 0.45f);
            float startAngle = rotate ? -130.0f : yaw + 50.0f;
            int coneColor = ColorMath.withAlpha(radar.selfColor.getColor(), (int) (75 * alpha));
            Render2D.drawArc(cx, cy, coneRadius, 1.5f, startAngle, 80.0f, coneColor);
        }

        float range = Math.max(5.0f, radar.range.getValue());
        int enemyCol = radar.enemyColor.getColor();
        int teammateCol = radar.teammateColor.getColor();
        boolean drawEnemies = radar.showEnemies.isValue();
        boolean drawTeammates = radar.showTeammates.isValue();

        CMData cmData = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                ? Initialization.getInstance().getManager().getCmData()
                : null;
        List<CMPlayer> cmPlayers = cmData != null ? cmData.getPlayers() : List.of();

        for (DotState state : dotStates.values()) {
            state.seen = false;
        }

        if (!cmPlayers.isEmpty()) {
            for (CMPlayer player : cmPlayers) {
                if (player == null || !player.isAlive()) continue;
                boolean teammate = player.isTeammate();
                if (teammate && !drawTeammates) continue;
                if (!teammate && !drawEnemies) continue;

                Vec3d pos = player.getLerpedPos() != null ? player.getLerpedPos() : player.getPos();
                if (pos == null) continue;

                updateTargetDot(player.getUuid(), innerHalf, range, rotate, sinYaw, cosYaw,
                        pos.x - playerX, pos.z - playerZ,
                        teammate ? teammateCol : enemyCol, blend, false);
            }
        }

        if (radar.showBomb.isValue()) {
            ItemDetector itemDetector = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                    ? Initialization.getInstance().getManager().getItemDetector()
                    : null;
            if (itemDetector != null) {
                int bombCol = radar.bombColor.getColor();
                for (Map.Entry<DisplayEntity.ItemDisplayEntity, ItemType> entry : itemDetector.getDetectedItems().entrySet()) {
                    if (entry.getValue() != ItemType.BOMB) continue;
                    DisplayEntity.ItemDisplayEntity entity = entry.getKey();
                    if (entity == null || entity.isRemoved()) continue;

                    Vec3d pos = CMPlayer.getLerpedPos(entity, tickDelta);
                    if (pos == null) continue;

                    updateTargetDot(entity.getUuid(), innerHalf, range, rotate, sinYaw, cosYaw,
                            pos.x - playerX, pos.z - playerZ,
                            bombCol, blend, true);
                }
            }
        }

        Iterator<Map.Entry<UUID, DotState>> it = dotStates.entrySet().iterator();
        while (it.hasNext()) {
            DotState state = it.next().getValue();
            if (!state.seen) {
                state.alpha += (0.0f - state.alpha) * blend;
            }
            if (state.alpha <= 0.01f && (!state.seen || state.targetAlpha <= 0.01f)) {
                if (!state.seen) {
                    it.remove();
                } else {
                    state.alpha = 0.0f;
                }
                continue;
            }
            if (state.isBomb) {
                float iconSize = 7.0f;
                float drawX = cx + state.relX - iconSize * 0.5f;
                float drawY = cy + state.relY - iconSize * 0.5f;
                float totalAlpha = alpha * state.alpha;
                int shadowCol = ColorMath.rgba(0, 0, 0, (int) (180 * totalAlpha));
                int iconCol = ColorMath.withAlpha(state.color, (int) (255 * totalAlpha));
                Render2D.texture(BOMB_TEXTURE, drawX + 0.5f, drawY + 0.5f, iconSize, iconSize, shadowCol);
                Render2D.texture(BOMB_TEXTURE, drawX, drawY, iconSize, iconSize, iconCol);
            } else {
                HudStyle.dot(cx + state.relX, cy + state.relY, 2.0f, state.color, alpha * state.alpha);
            }
        }

        HudStyle.dot(cx, cy, 2.2f, radar.selfColor.getColor(), alpha);
    }

    private void updateTargetDot(UUID uuid, float innerHalf, float range, boolean rotate,
                                 double sinYaw, double cosYaw, double dx, double dz,
                                 int color, float blend, boolean isBomb) {
        double relX;
        double relY;

        if (rotate) {
            double forward = dx * -sinYaw + dz * cosYaw;
            double right = dx * -cosYaw + dz * -sinYaw;
            relX = (right / range) * innerHalf;
            relY = (-forward / range) * innerHalf;
        } else {
            relX = (dx / range) * innerHalf;
            relY = (dz / range) * innerHalf;
        }

        double dist = Math.hypot(relX, relY);
        float maxDotOffset = innerHalf - (isBomb ? 4.0f : 2.5f);
        float fadeStart = maxDotOffset * 0.85f;
        float targetAlpha;
        if (dist <= fadeStart) {
            targetAlpha = 1.0f;
        } else if (dist >= maxDotOffset) {
            targetAlpha = 0.0f;
        } else {
            float t = (float) ((dist - fadeStart) / Math.max(0.001f, maxDotOffset - fadeStart));
            targetAlpha = 1.0f - t * t * (3.0f - 2.0f * t);
        }

        if (dist > maxDotOffset && dist > 0.001) {
            double scale = maxDotOffset / dist;
            relX *= scale;
            relY *= scale;
        }

        DotState state = dotStates.computeIfAbsent(uuid, id -> new DotState());
        state.relX = (float) relX;
        state.relY = (float) relY;
        state.color = color;
        state.isBomb = isBomb;
        state.targetAlpha = targetAlpha;
        state.alpha += (targetAlpha - state.alpha) * blend;
        state.seen = true;
    }

    private static final class DotState {
        float relX;
        float relY;
        int color;
        float alpha;
        float targetAlpha;
        boolean seen;
        boolean isBomb;
    }
}
