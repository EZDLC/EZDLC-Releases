package ezdlc.countermine.debuggers;

import ezdlc.IMinecraft;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.model.ModelHitboxCalculator;
import ezdlc.countermine.model.ModelUtil;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.ClickEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.util.render.Render3D;
import lombok.Getter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class ModelExtraDebugger implements IMinecraft {
    @Getter
    private static boolean active = false;

    public ModelExtraDebugger() {
        EventManager.register(this);
    }

    public static void setActive(boolean active) {
        ModelExtraDebugger.active = active;
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (!active || mc.player == null || mc.world == null) return;
        renderModelExtraHitboxes();
    }

    @EventHandler
    public void on(ClickEvent e) {
        if (!active || e.getType() != ClickEvent.ClickType.ATTACK) return;
        if (mc.player == null || mc.world == null || mc.currentScreen != null) return;

        Vec3d start = mc.player.getEyePos();
        Vec3d look = mc.player.getRotationVec(1.0f);
        Vec3d end = start.add(look.multiply(128.0));

        DisplayEntity.ItemDisplayEntity bestDisplay = null;
        ModelHitboxCalculator.DisplayDebugInfo bestInfo = null;
        ModelHitboxCalculator.DebugLayerHitbox bestLayer = null;
        Vec3d bestHitPos = null;
        double bestDistSq = Double.MAX_VALUE;

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof DisplayEntity.ItemDisplayEntity display)) continue;
            if (mc.player.getPassengerList().contains(display)) continue;

            ModelHitboxCalculator.DisplayDebugInfo info = ModelHitboxCalculator.calculateDebugHitboxesForDisplay(display, true);
            if (info == null) continue;

            for (ModelHitboxCalculator.DebugLayerHitbox layerHitbox : info.hitboxes()) {
                Optional<Vec3d> hit = layerHitbox.hitbox().raycast(start, end);
                if (hit.isPresent()) {
                    double distSq = hit.get().squaredDistanceTo(start);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        bestDisplay = display;
                        bestInfo = info;
                        bestLayer = layerHitbox;
                        bestHitPos = hit.get();
                    }
                }
            }
        }

        if (bestDisplay == null) {
            mc.player.sendMessage(Text.of("§7[ModelExtra] §cЛуч не попал ни в одну модель"), false);
            return;
        }

        e.setCancelled(true);
        printModelExtraInfo(bestDisplay, bestInfo, bestLayer, Math.sqrt(bestDistSq), bestHitPos);
    }

    private void renderModelExtraHitboxes() {
        Vec3d camPos = Render3D.lastCameraPos != null && !Render3D.lastCameraPos.equals(Vec3d.ZERO)
                ? Render3D.lastCameraPos
                : mc.player.getEyePos();
        double maxRenderDistSq = 128.0 * 128.0;

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof DisplayEntity.ItemDisplayEntity display)) continue;
            if (mc.player.getPassengerList().contains(display)) continue;

            ModelHitboxCalculator.DisplayDebugInfo info = ModelHitboxCalculator.calculateDebugHitboxesForDisplay(display, true);
            if (info == null) continue;

            int color = getDisplayColor(display);
            for (ModelHitboxCalculator.DebugLayerHitbox layerHitbox : info.hitboxes()) {
                ModelHitbox hitbox = layerHitbox.hitbox();
                if (hitbox.getCenter().squaredDistanceTo(camPos) > maxRenderDistSq) continue;
                Vec3d[] c = hitbox.getCorners();
                if (c != null && c.length >= 8) {
                    drawBoxLinesFast(c, color);
                }
            }
        }
    }

    private void drawBoxLinesFast(Vec3d[] c, int color) {
        var entry = Render3D.lastWorldSpaceEntry;
        List<Render3D.Line> lines = Render3D.LINE_NO_DEPTH;
        lines.add(new Render3D.Line(entry, c[0], c[1], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[1], c[5], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[5], c[4], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[4], c[0], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[2], c[3], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[3], c[7], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[7], c[6], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[6], c[2], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[0], c[2], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[1], c[3], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[4], c[6], color, color, 1.2f));
        lines.add(new Render3D.Line(entry, c[5], c[7], color, color, 1.2f));
    }

    private int getDisplayColor(DisplayEntity.ItemDisplayEntity display) {
        int hash = display.getUuid().hashCode();
        float hue = ((hash & 0xFFFF) / 65535.0f);
        return Color.HSBtoRGB(hue, 0.9f, 1.0f) | 0xFF000000;
    }

    private void printModelExtraInfo(
            DisplayEntity.ItemDisplayEntity display,
            ModelHitboxCalculator.DisplayDebugInfo info,
            ModelHitboxCalculator.DebugLayerHitbox layerHitbox,
            double dist,
            Vec3d hitPos
    ) {
        ItemStack stack = display.getItemStack();
        if ((stack == null || stack.isEmpty()) && display.getData() != null && display.getData().itemStack() != null) {
            stack = display.getData().itemStack();
        }

        String modelId = (stack != null && !stack.isEmpty())
                ? ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager())
                : null;
        String modelJson = modelId != null ? ModelUtil.findHashedModel(modelId) : null;

        ItemDisplayContext ctx = display.getData() != null && display.getData().itemTransform() != null
                ? display.getData().itemTransform()
                : ItemDisplayContext.NONE;
        DisplayEntity.RenderState rs = display.getRenderState();
        String billboard = rs != null && rs.billboardConstraints() != null
                ? rs.billboardConstraints().name()
                : "FIXED";

        Vec3d entPos = display.getEntityPos();
        Vec3d visPos = layerHitbox.hitbox().getCenter();
        double shift = entPos.distanceTo(visPos);
        Vector3f scale = info.scale();
        int color = getDisplayColor(display) & 0xFFFFFF;

        StringBuilder flags = new StringBuilder();
        if (layerHitbox.is2D()) flags.append(" §d[2D]");
        if (info.totalQuads() >= 100 || info.jsonElements() >= 30) flags.append(" §c[МНОГО МЕЛКИХ]");
        if (shift > 0.15) flags.append(String.format(Locale.US, " §6[СДВИГ %.2fm]", shift));

        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§b[ModelExtra] §f#%d §7(§#%06X§7) | dist=§a%.2fm §7| ctx=§e%s §7| bb=§e%s%s",
                display.getId(), color, dist, ctx.name(), billboard, flags)), false);
        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§7Complexity: layers=§f%d §7| quads=§f%d §7| elements=§f%d §7| scale=§f[%.2f, %.2f, %.2f]",
                info.layerCount(), info.totalQuads(), info.jsonElements(), scale.x(), scale.y(), scale.z())), false);
        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§7EntityPos: §f[%.2f, %.2f, %.2f] §7| VisualPos: §f[%.2f, %.2f, %.2f] §7| Hit: §f[%.2f, %.2f, %.2f]",
                entPos.x, entPos.y, entPos.z, visPos.x, visPos.y, visPos.z, hitPos.x, hitPos.y, hitPos.z)), false);
        mc.player.sendMessage(Text.of("§7Model ID: §f" + (modelId != null ? modelId : "null")
                + " §7| Item: §f" + (stack != null ? stack.getItem() : "null")), false);
        mc.player.sendMessage(Text.of("§7Model JSON: §f" + (modelJson != null ? modelJson : "null")), false);
    }
}
