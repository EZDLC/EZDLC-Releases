package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.*;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.Instance;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.SmokeShellMesh;
import lombok.Getter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.*;

@Getter
public class NoRender extends ModuleStructure {
    public static NoRender getInstance() {
        return Instance.get(NoRender.class);
    }

    private final CMData cmData;

    BooleanSetting removeDead = new BooleanSetting("Remove dead", "Remove dead players")
            .setValue(false);

    BooleanSetting removeBlood = new BooleanSetting("Remove blood", "Remove blood from players")
            .setValue(false);

    BooleanSetting removeScope = new BooleanSetting("Remove Scope Edges", "Remove scope edges while scoped")
            .setValue(true);

    BooleanSetting removeSmoke = new BooleanSetting("Remove Smoke", "Remove smoke grenades")
            .setValue(true);
    BooleanSetting drawSmoke = new BooleanSetting("Render Smoke", "Show smoke boxes")
            .visible(() -> removeSmoke.isValue())
            .setValue(true);
    ColorSetting colorSmoke = new ColorSetting("Smoke Color", "Smoke box color")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue())
            .value(0xFF404040);
    SliderSettings smokeFillAlpha = new SliderSettings("Smoke Fill Opacity", "Smoke box fill opacity")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue())
            .setValue(0.16F)
            .range(0.0F, 1.0F);
    SliderSettings smokeOutlineAlpha = new SliderSettings("Smoke Outline Opacity", "Smoke box outline opacity")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue())
            .setValue(0.5F)
            .range(0.0F, 1.0F);

    SelectSetting smokeAnimation = new SelectSetting("Smoke Animation", "Animation style for smoke shell")
            .value("Wave", "Breathe", "Pop", "Pulse", "Rise", "None")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue());

    SliderSettings animSpeed = new SliderSettings("Animation Speed", "Speed of smoke animations")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue() && !smokeAnimation.isSelected("None"))
            .setValue(1.0F)
            .range(0.2F, 3.0F);
    BooleanSetting smokeGlow = new BooleanSetting("Smoke Glow", "ESP-style glow outline around smoke")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue())
            .setValue(true);
    ColorSetting smokeGlowColor = new ColorSetting("Glow Color", "Smoke glow color")
            .visible(() -> removeSmoke.isValue() && drawSmoke.isValue() && smokeGlow.isValue())
            .value(0xFF80C0FF);

    BooleanSetting antiFlash = new BooleanSetting("Anti-Flash", "Remove flashbang effect")
            .setValue(true);

    BooleanSetting removeArms = new BooleanSetting("Remove Arms", "Remove arms")
            .setValue(false);

    BooleanSetting removeFire = new BooleanSetting("Remove Fire", "Remove fire particles")
            .setValue(false);
    BooleanSetting drawFire = new BooleanSetting("Render Fire", "Show fire boxes")
            .visible(() -> removeFire.isValue())
            .setValue(false);
    ColorSetting colorFire = new ColorSetting("Fire Color", "Normal fire box color")
            .visible(() -> drawFire.isValue())
            .value(0xFFFF6600);
    ColorSetting colorSoulFire = new ColorSetting("Soul Fire Color", "Soul fire box color")
            .visible(() -> drawFire.isValue())
            .value(0xFF00FFFF);
    SliderSettings fireFillAlpha = new SliderSettings("Fire Fill Opacity", "Fire box fill opacity")
            .visible(() -> drawFire.isValue())
            .setValue(0.3F)
            .range(0.0F, 1.0F);
    SliderSettings fireOutlineAlpha = new SliderSettings("Fire Outline Opacity", "Fire box outline opacity")
            .visible(() -> drawFire.isValue())
            .setValue(1.0F)
            .range(0.0F, 1.0F);

    BooleanSetting noF5 = new BooleanSetting("Remove F5 Restrictions", "Remove F5 black screen restriction").setValue(true);

    public NoRender() {
        super("NoRender", "Disables selected visual effects and overlays", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("General"),
                removeDead,
                removeBlood,
                removeScope,
                antiFlash,
                removeArms,
                noF5,
                new SeparatorSetting("Smoke"),
                removeSmoke, drawSmoke, colorSmoke, smokeFillAlpha, smokeOutlineAlpha, smokeAnimation, animSpeed,
                new SeparatorSetting("Smoke Glow").setVisible(() -> removeSmoke.isValue() && drawSmoke.isValue()),
                smokeGlow, smokeGlowColor
        );

        cmData = Initialization.getInstance().getManager().getCmData();
    }

    public boolean isSmokeGlowActive() {
        return isState() && removeSmoke.isValue() && drawSmoke.isValue() && smokeGlow.isValue();
    }

    public int getSmokeGlowOutlineColor() {
        return 0xFF000000 | (smokeGlowColor.getColorNoAlpha() & 0xFFFFFF);
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (antiFlash.isValue() && e.getPacket() instanceof TitleS2CPacket) {
            Notifications.getInstance().addNotification("Flashbang!", 2000, 0xFFFFFFFF);
            e.setCancelled(true);
            return;
        }

        if (!removeFire.isValue()) return;
        if (!(e.getPacket() instanceof ParticleS2CPacket p)) return;

        ParticleEffect parameters = p.getParameters();
        if (parameters.getType() == ParticleTypes.FLAME || parameters.getType() == ParticleTypes.SOUL_FIRE_FLAME) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void on(BossBarEvent e) {
        if (!removeScope.isValue()) return;

        for (BossBar bossBar : e.getBossBars()) {
            String str = bossBar.getName().getString();

            for (char c : str.toCharArray()) {
                String character = String.valueOf(c);
                String fingerprint = cmData.getGlyphManager().getFingerprint(character);
                String scopeFp = cmData.getServerManager().getActiveServer().getScopeFingerprint();
                if (fingerprint == null || !fingerprint.equals(scopeFp)) continue;

                List<Text> siblings = bossBar.getName().getSiblings();
                MutableText newText = Text.literal("");

                for (Text text : siblings) {
                    String siblingText = text.getString();
                    if (!siblingText.contains(character)) {
                        newText.append(text);
                    }
                }

                bossBar.setName(newText);
            }
        }
    }

    @EventHandler
    public void on(TickEvent e) {
        if (noF5.isValue()) {
            if (mc.player.getGameMode() == GameMode.SPECTATOR) {
                Entity cameraEntity = mc.getCameraEntity();
                if (cameraEntity instanceof PlayerEntity playerEntity) {
                    clearArmorSlots(playerEntity);
                }
            }

            clearArmorSlots(mc.player);
        }
    }

    private void clearArmorSlots(PlayerEntity player) {
        for (int slot = 36; slot <= 39; slot++) {
            if (!player.getInventory().getStack(slot).isEmpty()) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
            }
        }
    }

    @EventHandler
    public void draw(WorldRenderEvent e) {
        EffectTracker effectTracker = EffectTracker.getInstance();
        if (effectTracker == null) return;

        if (removeSmoke.isValue() && drawSmoke.isValue()) {
            String anim = smokeAnimation.getSelected();
            float speedVal = animSpeed.getValue();
            int baseColor = colorSmoke.getColorNoAlpha();
            float baseFillAlpha = smokeFillAlpha.getValue();
            float baseOutlineAlpha = smokeOutlineAlpha.getValue();

            Iterator<Map.Entry<UUID, EffectTracker.SmokeCluster>> it = effectTracker.getSmokeClusters().entrySet().iterator();
            while (it.hasNext()) {
                EffectTracker.SmokeCluster cluster = it.next().getValue();
                cluster.updateAnimation(anim, speedVal);
                if (cluster.isFullyFaded(anim, speedVal)) {
                    it.remove();
                    continue;
                }
                renderSmokeCluster(cluster, anim, speedVal, baseColor, baseFillAlpha, baseOutlineAlpha);
            }
        }

        if (removeFire.isValue() && drawFire.isValue()) {
            int fillAlphaVal = (int) (fireFillAlpha.getValue() * 255);
            int outlineAlphaVal = (int) (fireOutlineAlpha.getValue() * 255);

            for (EffectTracker.FireCluster cluster : effectTracker.getFireClusters().values()) {
                int baseColor = cluster.getType() == EffectTracker.FireType.FIRE
                        ? colorFire.getColorNoAlpha()
                        : colorSoulFire.getColorNoAlpha();

                int fillColor = (baseColor & 0x00FFFFFF) | (fillAlphaVal << 24);
                int outlineColor = (baseColor & 0x00FFFFFF) | (outlineAlphaVal << 24);

                Render3D.drawBox(cluster.getBoundingBox(), fillColor, outlineColor, 1.0f, false);
            }
        }
    }

    private void renderSmokeCluster(
            EffectTracker.SmokeCluster cluster,
            String animMode,
            float speedVal,
            int baseColor,
            float baseFillAlpha,
            float baseOutlineAlpha
    ) {
        SmokeShellMesh mesh = cluster.getMesh();
        if (mesh == null) return;

        float alpha = cluster.getCurrentAlpha();
        float scale = cluster.getCurrentScale();
        if (alpha <= 0.001f || scale <= 0.001f) return;

        Vec3d[] baseVerts = mesh.getVertices();
        int vertCount = baseVerts.length;
        int quadCount = mesh.getQuadCount();
        if (vertCount < 4 || quadCount < 1) return;

        Vec3d camPos = Render3D.lastCameraPos != null && !Render3D.lastCameraPos.equals(Vec3d.ZERO)
                ? Render3D.lastCameraPos
                : mc.player.getEyePos();

        Vec3d meshCenter = mesh.getCenter();
        double minY = mesh.getMinY();
        double elapsedSec = (System.currentTimeMillis() - cluster.getSpawnTime()) * 0.001 * Math.max(0.1f, speedVal);

        boolean isWave = "Wave".equals(animMode);
        boolean isBreathe = "Breathe".equals(animMode);
        boolean isRise = "Rise".equals(animMode);
        float riseYScale = cluster.getCurrentYScale();
        float riseXzScale = cluster.getCurrentXzScale();
        float waveWeight = cluster.getWaveWeight();

        Vec3d[] animVerts = new Vec3d[vertCount];
        for (int i = 0; i < vertCount; i++) {
            Vec3d v = baseVerts[i];
            double vx;
            double vy;
            double vz;

            if (isRise) {
                vx = meshCenter.x + (v.x - meshCenter.x) * riseXzScale;
                vy = minY + (v.y - minY) * riseYScale + Math.sin(elapsedSec * 2.0 + v.x * 0.4) * 0.03 * waveWeight * riseYScale;
                vz = meshCenter.z + (v.z - meshCenter.z) * riseXzScale;
            } else {
                double dx = v.x - meshCenter.x;
                double dy = v.y - meshCenter.y;
                double dz = v.z - meshCenter.z;
                vx = meshCenter.x + dx * scale;
                vy = meshCenter.y + dy * scale;
                vz = meshCenter.z + dz * scale;

                if (isWave && waveWeight > 0.001f) {
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist > 1e-4) {
                        double wave = Math.sin(v.y * 1.65 - elapsedSec * 3.8 + v.x * 0.65 + v.z * 0.65) * 0.12 * waveWeight * scale;
                        double inv = wave / dist;
                        vx += dx * inv;
                        vy += dy * inv;
                        vz += dz * inv;
                    }
                } else if (isBreathe && waveWeight > 0.001f) {
                    vy += Math.cos(elapsedSec * 2.2 + v.x * 0.45 + v.z * 0.45) * 0.035 * waveWeight * scale;
                }
            }

            animVerts[i] = new Vec3d(vx, vy, vz);
        }

        boolean insideSmoke = mesh.isInside(camPos) || cluster.containsPoint(camPos);

        int rgb = baseColor & 0x00FFFFFF;
        float fillScale = insideSmoke ? 0.45f : 1.0f;
        float baseFill = baseFillAlpha * fillScale * 255.0f * alpha;
        int outlineAlphaVal = Math.min(255, Math.max(0, (int) (baseOutlineAlpha * 255.0f * alpha)));
        if (baseFill < 0.5f && outlineAlphaVal == 0) return;

        int[] quads = mesh.getQuads();
        boolean[] frontFacing = new boolean[quadCount];

        for (int q = 0; q < quadCount; q++) {
            Vec3d va = animVerts[quads[q * 4]];
            Vec3d vb = animVerts[quads[q * 4 + 1]];
            Vec3d vc = animVerts[quads[q * 4 + 2]];
            Vec3d vd = animVerts[quads[q * 4 + 3]];

            Vec3d fc = new Vec3d(
                    (va.x + vb.x + vc.x + vd.x) * 0.25,
                    (va.y + vb.y + vc.y + vd.y) * 0.25,
                    (va.z + vb.z + vc.z + vd.z) * 0.25
            );
            Vec3d normal = vc.subtract(va).crossProduct(vd.subtract(vb));
            Vec3d view = camPos.subtract(fc);
            double dot = normal.dotProduct(view);
            boolean front = dot > 0.0;
            frontFacing[q] = front;

            boolean drawFace = insideSmoke ? !front : front;
            if (drawFace && baseFill >= 0.5f) {
                double nLen = normal.length();
                double vLen = view.length();
                double ndotv = (nLen > 1e-6 && vLen > 1e-6) ? Math.min(1.0, Math.abs(dot) / (nLen * vLen)) : 0.5;
                double grazing = 1.0 - ndotv;
                float fresnel = (float) (0.65 + 0.70 * grazing * grazing);
                int quadAlpha = Math.min(255, Math.max(1, (int) (baseFill * fresnel)));
                Render3D.drawQuadNoDepth(va, vb, vc, vd, rgb | (quadAlpha << 24));
            }
        }

        if (outlineAlphaVal > 0) {
            int edgeCount = mesh.getEdgeCount();
            int[] eV0 = mesh.getEdgeV0();
            int[] eV1 = mesh.getEdgeV1();
            int[] eQA = mesh.getEdgeQuadA();
            int[] eQB = mesh.getEdgeQuadB();
            boolean[] eCrease = mesh.getEdgeCrease();

            if (insideSmoke) {
                int rimAlpha = Math.min(255, Math.max(1, (int) (outlineAlphaVal * 0.90f)));
                int innerAlpha = Math.min(255, Math.max(1, (int) (outlineAlphaVal * 0.55f)));
                int rimColor = rgb | (rimAlpha << 24);
                int innerColor = rgb | (innerAlpha << 24);
                for (int e = 0; e < edgeCount; e++) {
                    boolean fA = frontFacing[eQA[e]];
                    boolean fB = eQB[e] >= 0 && frontFacing[eQB[e]];
                    if (fA && fB) continue;
                    if (fA != fB) {
                        Render3D.drawLineNoDepth(animVerts[eV0[e]], animVerts[eV1[e]], rimColor, 1.5f);
                    } else if (eCrease[e]) {
                        Render3D.drawLineNoDepth(animVerts[eV0[e]], animVerts[eV1[e]], innerColor, 1.0f);
                    }
                }
            } else {
                int silhouetteColor = rgb | (outlineAlphaVal << 24);
                int creaseAlpha = Math.max(1, (int) (outlineAlphaVal * 0.42f));
                int creaseColor = rgb | (creaseAlpha << 24);
                for (int e = 0; e < edgeCount; e++) {
                    boolean fA = frontFacing[eQA[e]];
                    boolean fB = eQB[e] >= 0 && frontFacing[eQB[e]];
                    if (!fA && !fB) continue;
                    if (fA != fB) {
                        Render3D.drawLineNoDepth(animVerts[eV0[e]], animVerts[eV1[e]], silhouetteColor, 1.6f);
                    } else if (eCrease[e]) {
                        Render3D.drawLineNoDepth(animVerts[eV0[e]], animVerts[eV1[e]], creaseColor, 1.0f);
                    }
                }
            }
        }
    }
}
