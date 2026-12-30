package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.EasingFunctions;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.GuiTextures;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;
import org.joml.Matrix3x2fStack;

import java.util.*;

public class StaffList extends AbstractHudElement {

    private static final float MIN_WIDTH = 60.0f;
    private static final List<String> STAFF_PREFIXES = List.of(
            "staff", "helper", "хелпер", "модер", "moder", "админ", "admin",
            "developer", "ютуб", "youtube", "yt", "ют", "помощник", "сотрудник",
            "заместитель", "куратор", "стажер", "стажёр"
    );

    private final Map<String, StaffRow> rows = new LinkedHashMap<>();
    private long lastCheck = 0L;
    private long lastFrameTime = 0L;
    private float animatedWidth = MIN_WIDTH;
    private float animatedHeight = HudStyle.HEADER_HEIGHT;
    private float containerFade = 0.0f;

    public StaffList() {
        super("StaffList", 10, 100, (int) MIN_WIDTH, (int) HudStyle.HEADER_HEIGHT, true);
        startAnimation();
    }

    @Override
    public boolean visible() {
        return true;
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        if (now - lastCheck >= 300L) {
            lastCheck = now;
            updateStaff();
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float baseAlpha = alphaInt / 255.0f;
        long now = System.currentTimeMillis();

        float dt = lastFrameTime <= 0L ? 0.016f : Math.min(0.1f, (now - lastFrameTime) / 1000.0f);
        lastFrameTime = now;
        float k = (float) (1.0 - Math.pow(0.001, dt * 6.0f));

        boolean isChat = isChat(mc.currentScreen);
        boolean hasRealStaff = rows.values().stream().anyMatch(r -> r.active && !"DemoStaff".equals(r.name));

        if (!hasRealStaff && isChat) {
            StaffRow demo = rows.computeIfAbsent("DemoStaff", kName -> new StaffRow("DemoStaff", "Admin Demo", Status.ONLINE));
            demo.active = true;
            demo.fadeTarget = 1.0f;
        } else {
            StaffRow demo = rows.get("DemoStaff");
            if (demo != null) {
                demo.active = false;
                demo.fadeTarget = 0.0f;
            }
        }

        float rate = dt / 0.18f;
        for (StaffRow r : rows.values()) {
            if (r.fade < r.fadeTarget) {
                r.fade = Math.min(r.fadeTarget, r.fade + rate);
            } else if (r.fade > r.fadeTarget) {
                r.fade = Math.max(r.fadeTarget, r.fade - rate);
            }
        }

        boolean anyVisible = rows.values().stream().anyMatch(r -> r.fade > 0.005f);
        float targetFade = (!anyVisible && !isChat) ? 0.0f : 1.0f;
        containerFade += (targetFade - containerFade) * k;
        if (containerFade <= 0.01f && targetFade == 0.0f) {
            rows.values().removeIf(r -> !r.active && r.fade < 0.005f);
            return;
        }

        float alpha = baseAlpha * Math.min(1.0f, Math.max(0.0f, containerFade));
        float x = getX();
        float y = getY();

        float headerW = HudStyle.drawHeaderPill(context, x, y, "Staff", GuiTextures.IC_PLAYER, alpha);

        float maxRowW = headerW;
        float listHeight = 0.0f;

        for (StaffRow r : rows.values()) {
            if (r.fade <= 0.005f && r.fadeTarget <= 0.0f) continue;
            float sw = Fonts.INTER_MEDIUM.getWidth(r.status.label, 6.0f);
            float nw = Fonts.INTER_REGULAR.getWidth(r.displayName, 6.0f);
            float pillLeftW = 4.0f + sw + 4.0f;
            float pillRightW = 4.0f + nw + 4.0f;
            float rowW = pillLeftW + HudStyle.ROW_GAP + pillRightW;
            maxRowW = Math.max(maxRowW, rowW);
            listHeight += HudStyle.ROW_STEP * r.fade;
        }

        float targetW = Math.max(MIN_WIDTH, maxRowW);
        float targetH = HudStyle.HEADER_HEIGHT + (listHeight > 0.5f ? 2.0f + listHeight : 0.0f);

        animatedWidth += (targetW - animatedWidth) * k;
        animatedHeight += (targetH - animatedHeight) * k;

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(animatedHeight));

        if (listHeight > 0.5f) {
            float curY = y + 15.0f;
            Matrix3x2fStack matrices = context.getMatrices();

            for (StaffRow r : rows.values()) {
                if (r.fade <= 0.005f && r.fadeTarget <= 0.0f) continue;
                float eased = (float) EasingFunctions.expoOut.ease(r.fade);
                if (eased <= 0.001f) continue;

                float sw = Fonts.INTER_MEDIUM.getWidth(r.status.label, 6.0f);
                float nw = Fonts.INTER_REGULAR.getWidth(r.displayName, 6.0f);
                float pillLeftW = 4.0f + sw + 4.0f;
                float pillRightW = 4.0f + nw + 4.0f;
                float totalRowW = pillLeftW + HudStyle.ROW_GAP + pillRightW;

                float slideX = 5.0f * (1.0f - eased);
                float rowX = x - slideX;
                float rowY = curY;
                float rowAlpha = alpha * r.fade;

                matrices.pushMatrix();
                matrices.translate(rowX + totalRowW / 2.0f, rowY + HudStyle.ROW_HEIGHT / 2.0f);
                matrices.scale(eased, eased);
                matrices.translate(-(rowX + totalRowW / 2.0f), -(rowY + HudStyle.ROW_HEIGHT / 2.0f));

                HudStyle.drawPill(context, rowX, rowY, pillLeftW, HudStyle.ROW_HEIGHT, rowAlpha);
                int statusCol = ColorMath.withAlpha(r.status.color, (int) (255 * rowAlpha));
                Fonts.INTER_MEDIUM.draw(r.status.label, rowX + 4.0f, rowY + 2.5f, 6.0f, statusCol);

                float rightX = rowX + pillLeftW + HudStyle.ROW_GAP;
                HudStyle.drawPill(context, rightX, rowY, pillRightW, HudStyle.ROW_HEIGHT, rowAlpha);
                Fonts.INTER_REGULAR.draw(r.displayName, rightX + 4.0f, rowY + 2.5f, 6.0f,
                        UiColorUtils.withAlpha(UiColorUtils.getText(), rowAlpha));

                matrices.popMatrix();

                curY += HudStyle.ROW_STEP * r.fade;
            }
        }

        rows.values().removeIf(r -> !r.active && r.fade < 0.005f);
    }

    private void updateStaff() {
        if (mc.world == null || mc.player == null || mc.getNetworkHandler() == null) {
            return;
        }

        for (StaffRow r : rows.values()) {
            if (!"DemoStaff".equals(r.name)) {
                r.active = false;
            }
        }

        Scoreboard scoreboard = mc.world.getScoreboard();
        Set<String> tabPlayers = new HashSet<>();

        for (PlayerListEntry entry : mc.getNetworkHandler().getListedPlayerListEntries()) {
            String name = entry.getProfile().name();
            if (name == null || name.isEmpty()) continue;
            tabPlayers.add(name);

            Team team = scoreboard.getScoreHolderTeam(name);
            String prefix = team != null ? Formatting.strip(team.getPrefix().getString()).trim() : "";
            boolean isStaff = isStaffPrefix(prefix);

            if (entry.getGameMode() == GameMode.SPECTATOR) {
                putStaff(name, prefix, Status.SPECTATOR);
            } else if (isStaff) {
                putStaff(name, prefix, Status.ONLINE);
            }
        }

        for (Team team : scoreboard.getTeams()) {
            String prefix = Formatting.strip(team.getPrefix().getString()).trim();
            if (!isStaffPrefix(prefix)) continue;

            for (String pName : team.getPlayerList()) {
                String clean = Formatting.strip(pName).trim();
                if (!clean.isEmpty() && !tabPlayers.contains(clean)) {
                    putStaff(clean, prefix, Status.VANISH);
                }
            }
        }

        for (StaffRow r : rows.values()) {
            if (!"DemoStaff".equals(r.name)) {
                r.fadeTarget = r.active ? 1.0f : 0.0f;
            }
        }
    }

    private void putStaff(String name, String prefix, Status status) {
        String display = ezdlc.modules.impl.misc.NameProtect.filter((prefix != null && !prefix.isEmpty()) ? prefix + " " + name : name);
        StaffRow r = rows.computeIfAbsent(name, k -> new StaffRow(name, display, status));
        r.displayName = display;
        r.status = status;
        r.active = true;
    }

    private boolean isStaffPrefix(String prefix) {
        if (prefix == null || prefix.isEmpty()) return false;
        String lower = prefix.toLowerCase(Locale.ROOT);
        for (String p : STAFF_PREFIXES) {
            if (lower.contains(p)) return true;
        }
        return false;
    }

    private enum Status {
        ONLINE("Online", ColorMath.rgba(52, 199, 89, 255)),
        VANISH("Vanish", ColorMath.rgba(255, 69, 58, 255)),
        SPECTATOR("GM3", ColorMath.rgba(255, 204, 0, 255));

        final String label;
        final int color;

        Status(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    private static final class StaffRow {
        final String name;
        String displayName;
        Status status;
        boolean active = true;
        float fade = 0.0f;
        float fadeTarget = 1.0f;

        StaffRow(String name, String displayName, Status status) {
            this.name = name;
            this.displayName = displayName;
            this.status = status;
        }
    }
}
