package ezdlc.countermine.debuggers;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import ezdlc.util.render.Render3D;
import lombok.Getter;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class CMDebugger implements IMinecraft {
    private final static boolean ACTIVE = true;
    @Getter
    private static boolean showMultipoints = false;
    @Getter
    private static String debugJsonPattern = null;

    public CMDebugger() {
        if (ACTIVE)
            EventManager.register(this);
    }

    public static void setShowMultipoints(boolean showMultipoints) {
        CMDebugger.showMultipoints = showMultipoints;
    }

    public static void setDebugJsonPattern(String debugJsonPattern) {
        CMDebugger.debugJsonPattern = debugJsonPattern;
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;

        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null) {
            CMData cmData = Initialization.getInstance().getManager().getCmData();
            if (cmData != null) {
                if (debugJsonPattern != null) {
                    for (CMPlayer player : cmData.getPlayers()) {
                        if (player == null || !player.isAlive()) continue;

                        List<ModelHitbox> hitboxes = PenetrationUtil.getTargetHitboxes(player, PenetrationUtil.ALL_POINTS);
                        if (hitboxes != null) {
                            for (ModelHitbox hitbox : hitboxes) {
                                if (matchesPattern(hitbox, debugJsonPattern)) {
                                    renderHitbox(hitbox);
                                }
                            }
                        }
                    }
                }

                if (showMultipoints) {
                    Vec3d eyePos = mc.player.getEyePos();
                    for (CMPlayer player : cmData.getPlayers()) {
                        if (player == null || !player.isAlive()) continue;
                        renderPlayerMultipoints(player, eyePos);
                    }
                }
            }
        }
    }

    private boolean matchesPattern(ModelHitbox hitbox, String targetPattern) {
        if (hitbox == null || hitbox.getPattern() == null || targetPattern == null || targetPattern.isEmpty()) return false;
        String p = hitbox.getPattern();
        String t = targetPattern.trim();
        if (p.equalsIgnoreCase(t) || p.contains(t) || t.contains(p)) {
            return true;
        }
        String cleanP = p.replace("\"", "").replace(" ", "");
        String cleanT = t.replace("\"", "").replace(" ", "");
        return cleanP.contains(cleanT) || cleanT.contains(cleanP);
    }

    private void renderPlayerMultipoints(CMPlayer player, Vec3d eyePos) {
        List<ModelHitbox> hitboxes = PenetrationUtil.getTargetHitboxes(player, PenetrationUtil.ALL_POINTS);
        if (hitboxes != null) {
            for (ModelHitbox hitbox : hitboxes) {
                renderHitbox(hitbox);
            }
        }

        List<PenetrationUtil.TargetPoint> targetPoints = PenetrationUtil.generateTargetPoints(player, PenetrationUtil.ALL_POINTS);
        if (targetPoints == null || targetPoints.isEmpty()) return;

        double[] thicknesses = new double[targetPoints.size()];
        double bestScore = Double.MAX_VALUE;
        int bestIndex = -1;

        for (int i = 0; i < targetPoints.size(); i++) {
            PenetrationUtil.TargetPoint point = targetPoints.get(i);
            if (point == null || point.pos() == null) continue;
            if (point.occluded()) {
                thicknesses[i] = -1;
                continue;
            }

            double th = PenetrationUtil.getThicknessFast(eyePos, point.pos());
            thicknesses[i] = th;
            double effective = th + PenetrationUtil.getHitboxPenalty(point.hitboxType()) - (point.isCenter() ? 0.05 : 0.0);

            if (effective < bestScore) {
                bestScore = effective;
                bestIndex = i;
            } else if (effective == bestScore && bestIndex != -1) {
                if (Settings.getInstance().getHitboxPriority(point.hitboxType()) <
                        Settings.getInstance().getHitboxPriority(targetPoints.get(bestIndex).hitboxType())) {
                    bestScore = effective;
                    bestIndex = i;
                } else if (point.isCenter() && !targetPoints.get(bestIndex).isCenter()) {
                    bestScore = effective;
                    bestIndex = i;
                }
            }
        }

        for (int i = 0; i < targetPoints.size(); i++) {
            PenetrationUtil.TargetPoint point = targetPoints.get(i);
            if (point == null || point.pos() == null) continue;
            boolean isBest = i == bestIndex;
            renderPoint(point, thicknesses[i], isBest);
        }

        AutoShoot autoShoot = AutoShoot.getInstance();
        if (autoShoot != null && autoShoot.isState() && !autoShoot.getPredictMode().isSelected("Off")) {
            Vec3d predictedBase = ShootExecutor.predictBasePos(player, autoShoot.getPredictTicks());
            Vec3d currentBase = player.getLerpedPos() != null ? player.getLerpedPos() : player.getPos();
            if (predictedBase != null && currentBase != null && predictedBase.squaredDistanceTo(currentBase) > 0.001) {
                GunType gun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
                double maxThickness = autoShoot.getCurrentMaxBlocks(gun);
                Vec3d delta = predictedBase.subtract(currentBase);

                if (hitboxes != null) {
                    for (ModelHitbox hitbox : hitboxes) {
                        renderPredictedHitbox(hitbox, delta);
                    }
                }

                double predBestScore = Double.MAX_VALUE;
                int predBestIndex = -1;
                double[] predThicknesses = new double[targetPoints.size()];

                for (int i = 0; i < targetPoints.size(); i++) {
                    PenetrationUtil.TargetPoint pt = targetPoints.get(i);
                    if (pt == null || pt.pos() == null) continue;
                    if (pt.occluded()) {
                        predThicknesses[i] = -1;
                        continue;
                    }

                    Vec3d predPos = pt.pos().add(delta);
                    double th = PenetrationUtil.getThicknessFast(eyePos, predPos, maxThickness);
                    predThicknesses[i] = th;

                    if (th <= maxThickness) {
                        double effective = th + PenetrationUtil.getHitboxPenalty(pt.hitboxType()) - (pt.isCenter() ? 0.05 : 0.0);
                        if (effective < predBestScore) {
                            predBestScore = effective;
                            predBestIndex = i;
                        } else if (effective == predBestScore && predBestIndex != -1) {
                            if (Settings.getInstance().getHitboxPriority(pt.hitboxType()) <
                                    Settings.getInstance().getHitboxPriority(targetPoints.get(predBestIndex).hitboxType())) {
                                predBestScore = effective;
                                predBestIndex = i;
                            } else if (pt.isCenter() && !targetPoints.get(predBestIndex).isCenter()) {
                                predBestScore = effective;
                                predBestIndex = i;
                            }
                        }
                    }
                }

                for (int i = 0; i < targetPoints.size(); i++) {
                    PenetrationUtil.TargetPoint pt = targetPoints.get(i);
                    if (pt == null || pt.pos() == null) continue;
                    Vec3d predPos = pt.pos().add(delta);
                    PenetrationUtil.TargetPoint predPoint = new PenetrationUtil.TargetPoint(predPos, pt.hitboxType(), pt.occluded(), pt.isCenter());
                    boolean isBest = i == predBestIndex;
                    renderPredictedPoint(predPoint, predThicknesses[i], isBest);
                }
            }
        }
    }

    private int getPartColor(String hitboxType) {
        if (hitboxType == null) return 0xFFFFFFFF;
        return switch (hitboxType) {
            case "Head" -> 0xFF00FFFF;
            case "Body" -> 0xFF00FF00;
            case "Arms" -> 0xFFFFFF00;
            case "Legs" -> 0xFFFF8800;
            default -> 0xFFFFFFFF;
        };
    }

    private void renderHitbox(ModelHitbox hitbox) {
        Vec3d[] c = hitbox.getCorners();
        if (c == null || c.length < 8) return;

        drawBoxLines(c, getPartColor(hitbox.getHitboxType()));
    }

    private void renderPredictedHitbox(ModelHitbox hitbox, Vec3d delta) {
        Vec3d[] raw = hitbox.getCorners();
        if (raw == null || raw.length < 8) return;

        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) {
            c[i] = raw[i].add(delta);
        }

        drawBoxLines(c, 0xFFAA00FF);
    }

    private void drawBoxLines(Vec3d[] c, int color) {
        Render3D.drawLine(c[0], c[1], color, 1.2f, false);
        Render3D.drawLine(c[1], c[5], color, 1.2f, false);
        Render3D.drawLine(c[5], c[4], color, 1.2f, false);
        Render3D.drawLine(c[4], c[0], color, 1.2f, false);

        Render3D.drawLine(c[2], c[3], color, 1.2f, false);
        Render3D.drawLine(c[3], c[7], color, 1.2f, false);
        Render3D.drawLine(c[7], c[6], color, 1.2f, false);
        Render3D.drawLine(c[6], c[2], color, 1.2f, false);

        Render3D.drawLine(c[0], c[2], color, 1.2f, false);
        Render3D.drawLine(c[1], c[3], color, 1.2f, false);
        Render3D.drawLine(c[4], c[6], color, 1.2f, false);
        Render3D.drawLine(c[5], c[7], color, 1.2f, false);
    }

    private void renderPoint(PenetrationUtil.TargetPoint point, double thickness, boolean isBest) {
        if (point == null || point.pos() == null) return;

        double size;
        int fillColor;
        int outlineColor;

        int rgb = getPartColor(point.hitboxType()) & 0x00FFFFFF;

        if (point.occluded()) {
            size = 0.012;
            fillColor = (0x30 << 24) | rgb;
            outlineColor = (0x60 << 24) | rgb;
        } else if (isBest) {
            size = 0.03;
            fillColor = (0xCC << 24) | rgb;
            outlineColor = 0xFFFFFFFF;
        } else {
            size = 0.018;
            fillColor = (0x80 << 24) | rgb;
            outlineColor = (0xFF << 24) | rgb;
        }

        Box box = new Box(
                point.pos().x - size, point.pos().y - size, point.pos().z - size,
                point.pos().x + size, point.pos().y + size, point.pos().z + size
        );

        Render3D.drawBox(box, fillColor, outlineColor, 1.0f, false);
    }

    private void renderPredictedPoint(PenetrationUtil.TargetPoint point, double thickness, boolean isBest) {
        if (point == null || point.pos() == null) return;

        double size;
        int fillColor;
        int outlineColor;

        int rgb = getPartColor(point.hitboxType()) & 0x00FFFFFF;

        if (point.occluded()) {
            size = 0.010;
            fillColor = (0x25 << 24) | rgb;
            outlineColor = (0x50 << 24) | rgb;
        } else if (isBest) {
            size = 0.03;
            fillColor = (0xCC << 24) | rgb;
            outlineColor = 0xFFFF00FF;
        } else {
            size = 0.015;
            fillColor = (0x60 << 24) | rgb;
            outlineColor = (0xCC << 24) | rgb;
        }

        Box box = new Box(
                point.pos().x - size, point.pos().y - size, point.pos().z - size,
                point.pos().x + size, point.pos().y + size, point.pos().z + size
        );

        Render3D.drawBox(box, fillColor, outlineColor, 1.0f, false);
    }
}
