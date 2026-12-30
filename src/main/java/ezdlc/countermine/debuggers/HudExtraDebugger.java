package ezdlc.countermine.debuggers;

import ezdlc.IMinecraft;
import ezdlc.countermine.hud.HudFontDecoder;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.mixin.BossBarHudAccessor;
import ezdlc.mixin.InGameHudAccessor;
import ezdlc.mixin.PlayerListHudAccessor;
import ezdlc.util.image.ImageFingerprint;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

import java.awt.Color;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class HudExtraDebugger implements IMinecraft {
    private static final HudExtraDebugger INSTANCE = new HudExtraDebugger();

    public record HudEntry(String id, String source, Text rawText, String extraMeta, HudFontDecoder.DecodedHudText decoded) {
    }

    private record KnownHudSource(String baseId, String source, Text rawText, String extraMeta, String cacheKey, String plainText) {
    }

    private record TextureMeta(Identifier textureId, String kind, int width, int height, int color) {
    }

    private record CapturedTextDraw(Text text, float x, float y, float scaleX, float scaleY, int color) {
    }

    private record CapturedTextureDraw(String kind, Identifier textureId, float x, float y, float w, float h, int color) {
    }

    private record HitRect(float x, float y, float w, float h, HudEntry entry, boolean isTexture, boolean isFallback, TextureMeta textureMeta) {
        boolean contains(float mx, float my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }

        float area() {
            return w * h;
        }
    }

    @Getter
    private final HudFontDecoder decoder = new HudFontDecoder();
    private final Map<String, HudFontDecoder.DecodedHudText> decodeCache = new ConcurrentHashMap<>();
    private final Map<String, List<HudFontDecoder.PositionedWidgetSlice>> positionedWidgetCache = new ConcurrentHashMap<>();
    private final List<CapturedTextDraw> frameTextDraws = new ArrayList<>();
    private final List<CapturedTextDraw> completedTextDraws = new ArrayList<>();
    private final List<CapturedTextureDraw> frameTextureDraws = new ArrayList<>();
    private final List<CapturedTextureDraw> completedTextureDraws = new ArrayList<>();
    private volatile List<HitRect> lastHitRects = Collections.emptyList();
    private volatile int lastHoveredCount = 0;
    private volatile int scrollIndex = 0;
    private volatile boolean active = false;
    private volatile boolean capturingHudPass = false;

    private HudExtraDebugger() {
        EventManager.register(this);
    }

    public static HudExtraDebugger getInstance() {
        return INSTANCE;
    }

    public static boolean isActive() {
        return INSTANCE.active;
    }

    public static void setActive(boolean active) {
        INSTANCE.active = active;
        if (!active) {
            INSTANCE.lastHitRects = Collections.emptyList();
            INSTANCE.lastHoveredCount = 0;
            INSTANCE.scrollIndex = 0;
            INSTANCE.frameTextDraws.clear();
            INSTANCE.completedTextDraws.clear();
            INSTANCE.frameTextureDraws.clear();
            INSTANCE.completedTextureDraws.clear();
            INSTANCE.capturingHudPass = false;
        } else {
            INSTANCE.decoder.ensureLoaded();
        }
    }

    public static boolean isCapturing() {
        return INSTANCE.active && INSTANCE.capturingHudPass;
    }

    public static void beginHudCapturePass() {
        if (!INSTANCE.active) return;
        INSTANCE.frameTextDraws.clear();
        INSTANCE.frameTextureDraws.clear();
        INSTANCE.capturingHudPass = true;
    }

    public static void endHudCapturePass() {
        if (!INSTANCE.capturingHudPass) return;
        INSTANCE.capturingHudPass = false;
        INSTANCE.completedTextDraws.clear();
        INSTANCE.completedTextDraws.addAll(INSTANCE.frameTextDraws);
        INSTANCE.frameTextDraws.clear();
        INSTANCE.completedTextureDraws.clear();
        INSTANCE.completedTextureDraws.addAll(INSTANCE.frameTextureDraws);
        INSTANCE.frameTextureDraws.clear();
    }

    public static void recordHudDrawText(DrawContext context, Text text, int x, int y, int color) {
        if (!isCapturing() || context == null || text == null || (color >>> 24) == 0) return;
        if (INSTANCE.frameTextDraws.size() >= 256) return;
        Matrix3x2fStack mat = context.getMatrices();
        float sx = mat.m00() * x + mat.m10() * y + mat.m20();
        float sy = mat.m01() * x + mat.m11() * y + mat.m21();
        float scaleX = Math.abs(mat.m00()) > 0.01f ? Math.abs(mat.m00()) : 1.0f;
        float scaleY = Math.abs(mat.m11()) > 0.01f ? Math.abs(mat.m11()) : 1.0f;
        INSTANCE.frameTextDraws.add(new CapturedTextDraw(text, sx, sy, scaleX, scaleY, color));
    }

    public static void recordHudDrawOrderedText(DrawContext context, OrderedText orderedText, int x, int y, int color) {
        if (!isCapturing() || context == null || orderedText == null || (color >>> 24) == 0) return;
        if (INSTANCE.frameTextDraws.size() >= 256) return;
        Text text = HudFontDecoder.orderedTextToText(orderedText);
        if (text.getString().isEmpty()) return;
        recordHudDrawText(context, text, x, y, color);
    }

    public static void recordHudDrawTexture(DrawContext context, String kind, Identifier textureId, int x, int y, int width, int height, int color) {
        if (!isCapturing() || context == null || textureId == null || width <= 0 || height <= 0 || (color >>> 24) == 0) return;
        if (INSTANCE.frameTextureDraws.size() >= 256) return;
        Matrix3x2fStack mat = context.getMatrices();
        float x1 = mat.m00() * x + mat.m10() * y + mat.m20();
        float y1 = mat.m01() * x + mat.m11() * y + mat.m21();
        float x2 = mat.m00() * (x + width) + mat.m10() * (y + height) + mat.m20();
        float y2 = mat.m01() * (x + width) + mat.m11() * (y + height) + mat.m21();
        float rx = Math.min(x1, x2);
        float ry = Math.min(y1, y2);
        float rw = Math.abs(x2 - x1);
        float rh = Math.abs(y2 - y1);
        if (rw < 2.0f || rh < 2.0f) return;
        INSTANCE.frameTextureDraws.add(new CapturedTextureDraw(kind, textureId, rx, ry, rw, rh, color));
    }

    public static void recordHudDrawTexturedQuad(DrawContext context, Identifier textureId, int x1, int x2, int y1, int y2) {
        int x = Math.min(x1, x2);
        int y = Math.min(y1, y2);
        int w = Math.abs(x2 - x1);
        int h = Math.abs(y2 - y1);
        recordHudDrawTexture(context, "TexturedQuad", textureId, x, y, w, h, 0xFFFFFFFF);
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clearCaches();
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        clearCaches();
    }

    public void clearCaches() {
        decoder.clear();
        decodeCache.clear();
        positionedWidgetCache.clear();
    }

    @EventHandler
    public void on(DrawEvent e) {
        if (!active || mc.player == null || mc.world == null) return;
        if (mc.currentScreen instanceof ChatScreen) return;
        renderOverlay(0, 0, false);
    }

    public void renderOnChatScreen(int mouseX, int mouseY) {
        if (!active || mc.player == null || mc.world == null) return;
        Render2D.beginOverlay();
        try {
            float fx = Render2D.toFixedCoord(mouseX);
            float fy = Render2D.toFixedCoord(mouseY);
            renderOverlay(fx, fy, true);
        } finally {
            Render2D.endOverlay();
        }
    }

    public boolean handleChatMouseScroll(double mouseX, double mouseY, double verticalAmount) {
        if (!active || verticalAmount == 0 || lastHoveredCount <= 1) return false;
        float fx = Render2D.toFixedCoord(mouseX);
        float fy = Render2D.toFixedCoord(mouseY);
        List<HitRect> hovered = collectHoveredRects(lastHitRects, fx, fy);
        if (hovered.size() <= 1) return false;
        scrollIndex += (verticalAmount > 0 ? -1 : 1);
        return true;
    }

    public boolean handleChatMouseClick(double mouseX, double mouseY, int button) {
        if (!active || button != 0 || mc.player == null) return false;
        float fx = Render2D.toFixedCoord(mouseX);
        float fy = Render2D.toFixedCoord(mouseY);

        List<HitRect> hovered = collectHoveredRects(lastHitRects, fx, fy);
        if (hovered.isEmpty()) return false;

        int idx = Math.floorMod(scrollIndex, hovered.size());
        HitRect selected = hovered.get(idx);
        if (selected.textureMeta() != null) {
            printTextureEntry(selected.entry(), selected.textureMeta());
        } else {
            printDetailedEntry(selected.entry());
        }
        return true;
    }

    public void dumpAllToChat() {
        dumpAllToChat(false);
    }

    public void dumpAllToChat(boolean includeDecor) {
        if (mc.player == null || mc.world == null) return;
        List<HudEntry> entries = collectHudEntries(includeDecor, true);
        if (entries.isEmpty()) {
            mc.player.sendMessage(Text.of("§7[HudExtra] §cАктивных HUD-элементов не найдено"), false);
            return;
        }
        mc.player.sendMessage(Text.of("§b[HudExtra] §fHUD-виджетов: §a" + entries.size()), false);
        for (HudEntry entry : entries) {
            String preview = entry.decoded().decoded().isEmpty() ? "<empty>" : entry.decoded().decoded();
            String meta = entry.extraMeta() != null ? " §8(" + entry.extraMeta() + ")" : "";
            mc.player.sendMessage(Text.of("§e[" + entry.id() + "] §7" + entry.source() + meta + " §8-> §f" + preview), false);
        }
        mc.player.sendMessage(Text.of("§7Открой чат и кликни по элементу (колёсико — выбор слоя) или §f.debug extra-hud <id>"), false);
    }

    public void dumpCaptureToChat() {
        if (mc.player == null) return;
        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§b[HudExtra] §fCapture: §a%d §ftext, §a%d §ftextures, §a%d §frects",
                completedTextDraws.size(), completedTextureDraws.size(), lastHitRects.size())), false);
        float screenW = Render2D.getFixedScaledWidth();
        float screenH = Render2D.getFixedScaledHeight();
        float toFixed = Render2D.toFixedCoord(1.0);
        float guiW = screenW / Math.max(0.01f, toFixed);
        float guiH = screenH / Math.max(0.01f, toFixed);
        int i = 0;
        for (CapturedTextDraw d : completedTextDraws) {
            i++;
            if (i > 15) break;
            String key = HudFontDecoder.buildCacheKey(d.text());
            List<HudFontDecoder.PositionedWidgetSlice> slices = getPositionedWidgetsCached(key, d.text());
            String decoded = decoder.decodeText(d.text(), false).decoded();
            mc.player.sendMessage(Text.of(String.format(Locale.US,
                    "  §e[T#%d] §7(%.0f, %.0f) slices=%d §f%s",
                    i, d.x(), d.y(), slices.size(), formatPreview(decoded, 44))), false);
            int s = 0;
            int shownOob = 0;
            for (HudFontDecoder.PositionedWidgetSlice pw : slices) {
                float[] resolved = resolveSliceScreenBox(d, pw, toFixed, guiW, guiH);
                float rx = resolved[0];
                float ry = resolved[1];
                float rw = resolved[2];
                float rh = resolved[3];
                boolean decor = isDecorOnly(pw.slice().decoded().decoded());
                boolean oob = rx + rw < 0 || ry + rh < 0 || rx > screenW || ry > screenH;
                if (s < 4 || (oob && !decor && shownOob < 8)) {
                    s++;
                    if (oob && !decor) shownOob++;
                    float rawX = d.x() + pw.relX() * d.scaleX();
                    float rawY = d.y() + pw.relY() * d.scaleY();
                    mc.player.sendMessage(Text.of(String.format(Locale.US,
                            "    §8#%d (%.0f,%.0f %.0fx%.0f) raw=(%.0f,%.0f) oob=%s §7%s",
                            s, rx, ry, rw, rh, rawX, rawY, oob, formatPreview(pw.slice().decoded().decoded(), 24))), false);
                }
            }
        }
        int j = 0;
        for (CapturedTextureDraw t : completedTextureDraws) {
            j++;
            if (j > 10) break;
            mc.player.sendMessage(Text.of(String.format(Locale.US,
                    "  §d[X#%d] §7%s (%.0f, %.0f %.0fx%.0f) §f%s",
                    j, t.kind(), t.x(), t.y(), t.w(), t.h(), t.textureId())), false);
        }
    }

    public void dumpTabToChat() {
        if (mc.player == null || mc.world == null) return;
        List<HudEntry> entries = new ArrayList<>();
        collectTabEntries(entries, true, true);
        if (entries.isEmpty()) {
            mc.player.sendMessage(Text.of("§7[HudExtra] §cТаблист пуст"), false);
            return;
        }
        mc.player.sendMessage(Text.of("§b[HudExtra] §fТаблист (записей: §a" + entries.size() + "§f):"), false);
        for (HudEntry entry : entries) {
            String preview = entry.decoded().decoded().isEmpty() ? "<empty>" : entry.decoded().decoded();
            String meta = entry.extraMeta() != null ? " §8(" + entry.extraMeta() + ")" : "";
            mc.player.sendMessage(Text.of("§e[" + entry.id() + "] §7" + entry.source() + meta + " §8-> §f" + preview), false);
        }
        mc.player.sendMessage(Text.of("§7Для подробного разбора напиши §f.debug extra-hud TAB#1 §7(или TAB-H / TAB-F)"), false);
    }

    public boolean inspectById(String query) {
        if (mc.player == null || mc.world == null || query == null) return false;
        List<HudEntry> entries = collectHudEntries(true, true);
        String norm = query.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < entries.size(); i++) {
            HudEntry entry = entries.get(i);
            if (entry.id().equalsIgnoreCase(norm) || String.valueOf(i + 1).equals(norm)) {
                printDetailedEntry(entry);
                return true;
            }
        }
        mc.player.sendMessage(Text.of("§7[HudExtra] §cЭлемент '" + query + "' не найден"), false);
        return false;
    }

    private void renderOverlay(float mouseX, float mouseY, boolean interactive) {
        boolean includeTabPlayers = mc.options != null && mc.options.playerListKey != null && mc.options.playerListKey.isPressed();
        List<KnownHudSource> knownSources = collectRawHudSources(includeTabPlayers);
        Map<String, KnownHudSource> knownByKey = new HashMap<>();
        Map<String, KnownHudSource> knownByPlain = new HashMap<>();
        for (KnownHudSource src : knownSources) {
            if (!src.cacheKey().isEmpty()) {
                knownByKey.putIfAbsent(src.cacheKey(), src);
            }
            if (!src.plainText().isEmpty()) {
                knownByPlain.putIfAbsent(src.plainText(), src);
            }
        }

        float screenW = Render2D.getFixedScaledWidth();
        float screenH = Render2D.getFixedScaledHeight();
        float toFixed = Render2D.toFixedCoord(1.0);
        float guiW = screenW / Math.max(0.01f, toFixed);
        float guiH = screenH / Math.max(0.01f, toFixed);

        List<HitRect> screenRects = new ArrayList<>();
        List<HudEntry> oobFallbackEntries = new ArrayList<>();
        Set<KnownHudSource> matchedSources = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<String> seenTextBoxes = new HashSet<>();
        int txtIdx = 0;

        for (CapturedTextDraw draw : completedTextDraws) {
            String key = HudFontDecoder.buildCacheKey(draw.text());
            if (key.isEmpty()) continue;

            KnownHudSource known = knownByKey.get(key);
            if (known == null) {
                known = knownByPlain.get(draw.text().getString());
            }
            if (known != null) {
                matchedSources.add(known);
            }

            List<HudFontDecoder.PositionedWidgetSlice> slices = getPositionedWidgetsCached(key, draw.text());
            if (slices.isEmpty()) continue;

            int subIdx = 0;
            for (HudFontDecoder.PositionedWidgetSlice pw : slices) {
                if (isDecorOnly(pw.slice().decoded().decoded())) continue;
                subIdx++;
                float[] resolved = resolveSliceScreenBox(draw, pw, toFixed, guiW, guiH);
                float rx = resolved[0];
                float ry = resolved[1];
                float rw = resolved[2];
                float rh = resolved[3];

                String id;
                String source;
                String meta;
                if (known != null) {
                    id = slices.size() > 1 ? known.baseId() + "." + subIdx : known.baseId();
                    source = known.source();
                    meta = pw.slice().primaryAscent() != Integer.MIN_VALUE
                            ? "asc=" + pw.slice().primaryAscent() + (known.extraMeta() != null ? " " + known.extraMeta() : "")
                            : known.extraMeta();
                } else {
                    txtIdx++;
                    id = "TXT#" + txtIdx;
                    source = "DrawText";
                    meta = pw.slice().primaryAscent() != Integer.MIN_VALUE ? "asc=" + pw.slice().primaryAscent() : null;
                }

                HudEntry entry = new HudEntry(id, source, pw.slice().sliceText(), meta, pw.slice().decoded());
                if (rx + rw < 0 || ry + rh < 0 || rx > screenW || ry > screenH) {
                    oobFallbackEntries.add(entry);
                    continue;
                }

                String dedupKey = Math.round(rx) + ":" + Math.round(ry) + ":" + Math.round(rw) + ":" + Math.round(rh) + ":" + pw.slice().decoded().decoded();
                if (!seenTextBoxes.add(dedupKey)) continue;

                screenRects.add(new HitRect(rx, ry, rw, rh, entry, false, false, null));
            }
        }

        Set<String> seenTexBoxes = new HashSet<>();
        int texIdx = 0;
        for (CapturedTextureDraw tex : completedTextureDraws) {
            float rx = tex.x() * toFixed;
            float ry = tex.y() * toFixed;
            float rw = tex.w() * toFixed;
            float rh = tex.h() * toFixed;
            if (rw < 2.0f || rh < 2.0f) continue;
            if (rx + rw < 0 || ry + rh < 0 || rx > screenW || ry > screenH) continue;

            String dedupKey = tex.textureId() + ":" + Math.round(rx) + ":" + Math.round(ry) + ":" + Math.round(rw) + ":" + Math.round(rh);
            if (!seenTexBoxes.add(dedupKey)) continue;

            texIdx++;
            String id = "TEX#" + texIdx;
            String shortName = shortenTextureId(tex.textureId());
            String meta = tex.textureId() + " (" + Math.round(tex.w()) + "x" + Math.round(tex.h()) + ")";
            HudFontDecoder.DecodedHudText decoded = new HudFontDecoder.DecodedHudText("", shortName, Collections.emptyList(), Collections.emptySet());
            HudEntry entry = new HudEntry(id, tex.kind(), Text.literal(shortName), meta, decoded);
            TextureMeta texMeta = new TextureMeta(tex.textureId(), tex.kind(), Math.round(tex.w()), Math.round(tex.h()), tex.color());
            screenRects.add(new HitRect(rx, ry, rw, rh, entry, true, false, texMeta));
        }

        List<HudEntry> fallbackEntries = new ArrayList<>(oobFallbackEntries);
        for (KnownHudSource src : knownSources) {
            if (!matchedSources.contains(src)) {
                addSplitEntries(fallbackEntries, src.baseId(), src.source(), src.rawText(), src.cacheKey(), src.extraMeta(), false);
            }
        }

        List<HitRect> allRects = new ArrayList<>(screenRects.size() + fallbackEntries.size());
        allRects.addAll(screenRects);

        if (!fallbackEntries.isEmpty()) {
            buildFallbackRects(fallbackEntries, allRects);
        }

        List<HitRect> hovered = interactive ? collectHoveredRects(allRects, mouseX, mouseY) : Collections.emptyList();
        lastHoveredCount = hovered.size();
        HitRect selected = hovered.isEmpty() ? null : hovered.get(Math.floorMod(scrollIndex, hovered.size()));
        Set<HitRect> hoveredSet = hovered.isEmpty() ? Collections.emptySet() : new HashSet<>(hovered);

        for (HitRect rect : allRects) {
            boolean isSelected = rect == selected;
            boolean isHovered = hoveredSet.contains(rect);
            int baseColor = getEntryColor(rect.entry().id());

            if (rect.isFallback()) {
                int bgColor = isSelected ? 0xE02A3446 : (isHovered ? 0xD0202836 : 0xA810141C);
                int borderColor = isSelected ? 0xFFFFD600 : (isHovered ? 0xFFFFFFFF : baseColor);
                float thickness = isSelected ? 1.5f : 0.8f;

                Render2D.rect(rect.x(), rect.y(), rect.w(), rect.h(), bgColor, 2.0f);
                Render2D.outline(rect.x(), rect.y(), rect.w(), rect.h(), thickness, borderColor, 2.0f);

                String label = "[" + rect.entry().id() + "] ";
                String preview = formatPreview(rect.entry().decoded().decoded(), 44);
                float labelW = Fonts.INTER_SEMIBOLD.getWidth(label, 5.2f);
                Fonts.INTER_SEMIBOLD.draw(label, rect.x() + 4.0f, rect.y() + 2.8f, 5.2f, baseColor);
                Fonts.INTER_MEDIUM.draw(preview, rect.x() + 4.0f + labelW, rect.y() + 2.8f, 5.2f, 0xFFF0F4F8);
            } else {
                if (isSelected) {
                    Render2D.rect(rect.x(), rect.y(), rect.w(), rect.h(), 0x2AFFD600, 1.5f);
                    Render2D.outline(rect.x(), rect.y(), rect.w(), rect.h(), 1.6f, 0xFFFFD600, 1.5f);
                } else if (isHovered) {
                    Render2D.outline(rect.x(), rect.y(), rect.w(), rect.h(), 1.0f, 0xB8FFFFFF, 1.5f);
                } else {
                    int subtleColor = (baseColor & 0x00FFFFFF) | (rect.isTexture() ? 0x80000000 : 0xB0000000);
                    Render2D.outline(rect.x(), rect.y(), rect.w(), rect.h(), 1.0f, subtleColor, 1.0f);
                }
            }
        }

        if (interactive && selected != null) {
            drawHoverTooltip(selected, Math.floorMod(scrollIndex, hovered.size()), hovered.size(), mouseX, mouseY, screenW, screenH);
        }

        lastHitRects = allRects;
    }

    private static final float[] BCS_ANCHOR_X = {0.0f, 0.0f, -0.5f, -0.5f, 0.5f, 0.0f, -0.5f, 0.0f, -0.5f, 0.5f, 0.5f};
    private static final float[] BCS_ANCHOR_Y = {0.0f, -1.0f, -1.0f, -1.0f, -1.0f, -0.5f, -0.5f, -0.25f, 0.0f, 0.0f, 0.0f};

    private static float[] resolveSliceScreenBox(CapturedTextDraw draw, HudFontDecoder.PositionedWidgetSlice pw, float toFixed, float guiW, float guiH) {
        float rawGuiX = draw.x() + pw.relX() * draw.scaleX();
        float rawGuiY = draw.y() + pw.relY() * draw.scaleY();
        float rw = Math.max(4.0f, pw.relW() * draw.scaleX() * toFixed);
        float rh = Math.max(4.0f, pw.relH() * draw.scaleY() * toFixed);

        if (rawGuiY >= 95_000.0f) {
            int anchor = -Math.round(rawGuiY);
            int mode = (-100_000 - anchor) / 10_000;
            if (mode >= 0) {
                float baseY = rawGuiY - (mode * 10_000.0f + 105_000.0f);
                if (mode == 0) {
                    return new float[]{rawGuiX * toFixed, baseY * toFixed, rw, rh};
                }
                if (mode >= 1 && mode <= 11) {
                    int code = Math.round(rawGuiX);
                    float gx = ((code & 4095) - 2048) + Math.round(guiW * BCS_ANCHOR_X[mode - 1]);
                    float gy = baseY + (((code >> 12) & 4095) - 2048) + Math.round(guiH * (-BCS_ANCHOR_Y[mode - 1]));
                    return new float[]{gx * toFixed, gy * toFixed, rw, rh};
                }
                if (mode == 13 || mode == 14) {
                    float scale = mc.getWindow() != null ? Math.max(1.0f, (float) mc.getWindow().getScaleFactor()) : 1.0f;
                    int code = Math.round(rawGuiX);
                    float px = (mode == 14 ? ((code & 4095) - 2048) : (rawGuiX - Math.round(guiW * 0.5f))) / scale + Math.round(guiW * 0.5f);
                    float py = (baseY + (mode == 14 ? (((code >> 12) & 4095) - 2048) : 0.0f)) / scale + Math.round(guiH * 0.5f);
                    return new float[]{px * toFixed, py * toFixed, Math.max(4.0f, rw / scale), Math.max(4.0f, rh / scale)};
                }
                if (mode == 19) {
                    return new float[]{rawGuiX * toFixed, (baseY + Math.round(guiH * 0.5f)) * toFixed, rw, rh};
                }
                if (mode == 22) {
                    return new float[]{(rawGuiX - Math.round(guiW * 0.5f)) * toFixed, baseY * toFixed, rw, rh};
                }
            }
        }

        return new float[]{rawGuiX * toFixed, rawGuiY * toFixed, rw, rh};
    }

    private void buildFallbackRects(List<HudEntry> fallbackEntries, List<HitRect> outRects) {
        float startX = 8.0f;
        float startY = Math.max(26.0f, Render2D.getFixedScaledHeight() * 0.28f);
        float maxScreenH = Render2D.getFixedScaledHeight() - 14.0f;
        float colW = Math.min(220.0f, Math.max(140.0f, Render2D.getFixedScaledWidth() * 0.34f));
        float rowH = 11.0f;
        float gap = 2.0f;
        float fontSize = 5.2f;

        String hint = "Fallback HUD (нет экранной позиции)";
        float hintW = Fonts.INTER_SEMIBOLD.getWidth(hint, 4.8f) + 8.0f;
        Render2D.rect(startX, startY - 12.0f, hintW, 10.0f, 0xB810141C, 2.0f);
        Fonts.INTER_SEMIBOLD.draw(hint, startX + 4.0f, startY - 9.5f, 4.8f, 0xFF7CE8FF);

        float x = startX;
        float y = startY;
        int col = 0;

        for (HudEntry entry : fallbackEntries) {
            if (y + rowH > maxScreenH) {
                col++;
                if (col > 1) break;
                x = startX + colW + 6.0f;
                y = startY;
            }
            String preview = formatPreview(entry.decoded().decoded(), 44);
            String label = "[" + entry.id() + "] ";
            float labelW = Fonts.INTER_SEMIBOLD.getWidth(label, fontSize);
            float textW = Fonts.INTER_MEDIUM.getWidth(preview, fontSize);
            float boxW = Math.min(colW, labelW + textW + 10.0f);
            outRects.add(new HitRect(x, y, boxW, rowH, entry, false, true, null));
            y += rowH + gap;
        }
    }

    private void drawHoverTooltip(HitRect selected, int idx, int total, float mouseX, float mouseY, float screenW, float screenH) {
        HudEntry entry = selected.entry();
        String layerSuffix = total > 1 ? " (" + (idx + 1) + "/" + total + " | колесо)" : "";
        String line1 = "[" + entry.id() + "] " + entry.source() + layerSuffix;
        String line2 = entry.extraMeta() != null && selected.isTexture()
                ? entry.extraMeta()
                : formatPreview(entry.decoded().decoded(), 64);

        float fontSize = 5.2f;
        float w1 = Fonts.INTER_SEMIBOLD.getWidth(line1, fontSize);
        float w2 = Fonts.INTER_MEDIUM.getWidth(line2, fontSize);
        float boxW = Math.max(w1, w2) + 10.0f;
        float boxH = 22.0f;

        float tx = mouseX + 8.0f;
        float ty = mouseY + 8.0f;
        if (tx + boxW > screenW - 4.0f) {
            tx = Math.max(4.0f, mouseX - boxW - 6.0f);
        }
        if (ty + boxH > screenH - 4.0f) {
            ty = Math.max(4.0f, mouseY - boxH - 6.0f);
        }

        Render2D.rect(tx, ty, boxW, boxH, 0xE810141C, 2.5f);
        Render2D.outline(tx, ty, boxW, boxH, 0.9f, 0xFFFFD600, 2.5f);
        Fonts.INTER_SEMIBOLD.draw(line1, tx + 5.0f, ty + 3.5f, fontSize, 0xFFFFD600);
        Fonts.INTER_MEDIUM.draw(line2, tx + 5.0f, ty + 12.0f, fontSize, 0xFFF0F4F8);
    }

    private static List<HitRect> collectHoveredRects(List<HitRect> rects, float mx, float my) {
        List<HitRect> hovered = new ArrayList<>();
        for (HitRect rect : rects) {
            if (rect.contains(mx, my)) {
                hovered.add(rect);
            }
        }
        hovered.sort(Comparator
                .comparingDouble((HitRect r) -> r.area())
                .thenComparing(HitRect::isTexture));
        return hovered;
    }

    private static String formatPreview(String text, int maxLen) {
        if (text == null || text.isEmpty()) return "<empty>";
        if (text.length() > maxLen) {
            return text.substring(0, maxLen - 3) + "...";
        }
        return text;
    }

    private static String shortenTextureId(Identifier id) {
        if (id == null) return "unknown";
        String path = id.getPath();
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        if (name.endsWith(".png")) {
            name = name.substring(0, name.length() - 4);
        }
        return name;
    }

    private List<KnownHudSource> collectRawHudSources(boolean includeTabPlayers) {
        List<KnownHudSource> sources = new ArrayList<>();

        if (mc.inGameHud != null && mc.inGameHud.getBossBarHud() instanceof BossBarHudAccessor bossAccessor) {
            int idx = 0;
            for (Object obj : bossAccessor.getBossBars().values()) {
                if (!(obj instanceof BossBar bar)) continue;
                idx++;
                Text name = bar.getName();
                String meta = String.format(Locale.US, "%.0f%% %s", bar.getPercent() * 100.0f, bar.getColor().name());
                sources.add(new KnownHudSource("BB#" + idx, "BossBar", name, meta, HudFontDecoder.buildCacheKey(name), name.getString()));
            }
        }

        if (mc.inGameHud instanceof InGameHudAccessor hudAcc) {
            if (hudAcc.getOverlayRemaining() > 0 && hudAcc.getOverlayMessage() != null) {
                Text msg = hudAcc.getOverlayMessage();
                sources.add(new KnownHudSource("AB", "ActionBar", msg, "ticks=" + hudAcc.getOverlayRemaining(), HudFontDecoder.buildCacheKey(msg), msg.getString()));
            }
            if (hudAcc.getTitleRemainTicks() > 0) {
                if (hudAcc.getTitle() != null) {
                    Text t = hudAcc.getTitle();
                    sources.add(new KnownHudSource("TITLE", "Title", t, null, HudFontDecoder.buildCacheKey(t), t.getString()));
                }
                if (hudAcc.getSubtitle() != null) {
                    Text sub = hudAcc.getSubtitle();
                    sources.add(new KnownHudSource("SUB", "Subtitle", sub, null, HudFontDecoder.buildCacheKey(sub), sub.getString()));
                }
            }
        }

        if (mc.world != null) {
            Scoreboard sb = mc.world.getScoreboard();
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj != null) {
                Text objName = obj.getDisplayName();
                sources.add(new KnownHudSource("SB#0", "ScoreboardTitle", objName, obj.getName(), HudFontDecoder.buildCacheKey(objName), objName.getString()));

                List<ScoreboardEntry> sbEntries = new ArrayList<>(sb.getScoreboardEntries(obj));
                sbEntries.sort(Comparator.comparingInt(ScoreboardEntry::value).reversed());
                int sbIdx = 0;
                for (ScoreboardEntry sbe : sbEntries) {
                    if (sbe.hidden()) continue;
                    sbIdx++;
                    if (sbIdx > 15) break;
                    Team team = sb.getScoreHolderTeam(sbe.owner());
                    Text lineText = sbe.display() != null ? sbe.display() : Team.decorateName(team, Text.literal(sbe.owner()));
                    sources.add(new KnownHudSource("SB#" + sbIdx, "Scoreboard", lineText, "score=" + sbe.value(), HudFontDecoder.buildCacheKey(lineText), lineText.getString()));
                }
            }
        }

        if (mc.inGameHud != null && mc.inGameHud.getPlayerListHud() instanceof PlayerListHudAccessor tabAcc) {
            PlayerListHud tabHud = mc.inGameHud.getPlayerListHud();
            if (tabAcc.getHeader() != null && !tabAcc.getHeader().getString().isEmpty()) {
                Text h = tabAcc.getHeader();
                sources.add(new KnownHudSource("TAB-H", "TabHeader", h, null, HudFontDecoder.buildCacheKey(h), h.getString()));
            }
            if (tabAcc.getFooter() != null && !tabAcc.getFooter().getString().isEmpty()) {
                Text f = tabAcc.getFooter();
                sources.add(new KnownHudSource("TAB-F", "TabFooter", f, null, HudFontDecoder.buildCacheKey(f), f.getString()));
            }
            if (includeTabPlayers) {
                List<PlayerListEntry> list = tabAcc.invokeCollectPlayerEntries();
                if (list != null) {
                    int idx = 0;
                    for (PlayerListEntry ple : list) {
                        if (ple == null) continue;
                        idx++;
                        Text playerName = tabHud.getPlayerName(ple);
                        String profileName = ple.getProfile() != null ? ple.getProfile().name() : "?";
                        String meta = profileName + " " + ple.getLatency() + "ms";
                        sources.add(new KnownHudSource("TAB#" + idx, "TabPlayer", playerName, meta, HudFontDecoder.buildCacheKey(playerName), playerName.getString()));
                    }
                }
            }
        }

        if (mc.player != null) {
            ItemStack mainHand = mc.player.getMainHandStack();
            if (mainHand != null && !mainHand.isEmpty()) {
                Text handName = mainHand.getName();
                sources.add(new KnownHudSource("HAND", "MainHand", handName, mainHand.getItem().toString(), HudFontDecoder.buildCacheKey(handName), handName.getString()));
            }
        }

        return sources;
    }

    private List<HudEntry> collectHudEntries(boolean includeDecor, boolean includeTabPlayers) {
        List<HudEntry> entries = new ArrayList<>();
        for (KnownHudSource src : collectRawHudSources(includeTabPlayers)) {
            if (src.source().startsWith("Scoreboard") || src.source().equals("TabPlayer") || src.source().equals("MainHand")) {
                entries.add(new HudEntry(src.baseId(), src.source(), src.rawText(), src.extraMeta(), getDecodedCached(src.cacheKey(), src.rawText())));
            } else {
                addSplitEntries(entries, src.baseId(), src.source(), src.rawText(), src.cacheKey(), src.extraMeta(), includeDecor);
            }
        }
        return entries;
    }

    private void collectTabEntries(List<HudEntry> entries, boolean includeDecor, boolean includeTabPlayers) {
        if (mc.inGameHud == null) return;
        PlayerListHud tabHud = mc.inGameHud.getPlayerListHud();
        if (tabHud instanceof PlayerListHudAccessor tabAcc) {
            if (tabAcc.getHeader() != null && !tabAcc.getHeader().getString().isEmpty()) {
                Text h = tabAcc.getHeader();
                String key = HudFontDecoder.buildCacheKey(h);
                addSplitEntries(entries, "TAB-H", "TabHeader", h, key, null, includeDecor);
            }
            if (tabAcc.getFooter() != null && !tabAcc.getFooter().getString().isEmpty()) {
                Text f = tabAcc.getFooter();
                String key = HudFontDecoder.buildCacheKey(f);
                addSplitEntries(entries, "TAB-F", "TabFooter", f, key, null, includeDecor);
            }
            if (includeTabPlayers) {
                List<PlayerListEntry> list = tabAcc.invokeCollectPlayerEntries();
                if (list != null) {
                    int idx = 0;
                    for (PlayerListEntry ple : list) {
                        if (ple == null) continue;
                        idx++;
                        Text playerName = tabHud.getPlayerName(ple);
                        String key = HudFontDecoder.buildCacheKey(playerName);
                        String profileName = ple.getProfile() != null ? ple.getProfile().name() : "?";
                        String meta = profileName + " " + ple.getLatency() + "ms";
                        entries.add(new HudEntry("TAB#" + idx, "TabPlayer", playerName, meta, getDecodedCached(key, playerName)));
                    }
                }
            }
        }
    }

    private void addSplitEntries(List<HudEntry> out, String baseId, String source, Text rawText, String cacheKey, String baseMeta, boolean includeDecor) {
        List<HudFontDecoder.PositionedWidgetSlice> widgets = getPositionedWidgetsCached(cacheKey, rawText);
        if (widgets.size() <= 1) {
            HudFontDecoder.DecodedHudText decoded = widgets.isEmpty() ? getDecodedCached(cacheKey, rawText) : widgets.get(0).slice().decoded();
            if (!includeDecor && isDecorOnly(decoded.decoded())) return;
            out.add(new HudEntry(baseId, source, rawText, baseMeta, decoded));
            return;
        }

        int subIdx = 0;
        for (HudFontDecoder.PositionedWidgetSlice pw : widgets) {
            HudFontDecoder.WidgetSlice slice = pw.slice();
            if (!includeDecor && isDecorOnly(slice.decoded().decoded())) continue;
            subIdx++;
            String ascMeta = slice.primaryAscent() != Integer.MIN_VALUE
                    ? "asc=" + slice.primaryAscent() + (baseMeta != null ? " " + baseMeta : "")
                    : baseMeta;
            out.add(new HudEntry(baseId + "." + subIdx, source, slice.sliceText(), ascMeta, slice.decoded()));
        }
        if (subIdx == 0) {
            out.add(new HudEntry(baseId, source, rawText, baseMeta, getDecodedCached(cacheKey, rawText)));
        }
    }

    private static boolean isDecorOnly(String decoded) {
        if (decoded == null || decoded.isEmpty()) return true;
        String stripped = decoded.replaceAll("\\[(?:bar|img):[^\\]]+\\]", "").replace("|", "").trim();
        if (!stripped.isEmpty()) return false;
        return decoded.contains("[bar:fl");
    }

    private List<HudFontDecoder.PositionedWidgetSlice> getPositionedWidgetsCached(String key, Text text) {
        List<HudFontDecoder.PositionedWidgetSlice> cached = positionedWidgetCache.get(key);
        if (cached != null) return cached;
        List<HudFontDecoder.PositionedWidgetSlice> slices = decoder.splitWidgetsWithBounds(text);
        if (positionedWidgetCache.size() >= 256) {
            positionedWidgetCache.clear();
        }
        positionedWidgetCache.put(key, slices);
        return slices;
    }

    private HudFontDecoder.DecodedHudText getDecodedCached(String key, Text text) {
        HudFontDecoder.DecodedHudText cached = decodeCache.get(key);
        if (cached != null) return cached;
        HudFontDecoder.DecodedHudText decoded = decoder.decodeText(text, false);
        if (decodeCache.size() >= 256) {
            decodeCache.clear();
        }
        decodeCache.put(key, decoded);
        return decoded;
    }

    private void printTextureEntry(HudEntry entry, TextureMeta tex) {
        int color = getEntryColor(entry.id()) & 0xFFFFFF;
        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§b[HudExtra] §e[%s] §f%s §7(§#%06X§7)",
                entry.id(), tex.kind(), color)), false);
        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§7Texture: §f%s §7size=§a%dx%d §7color=§f#%08X",
                tex.textureId(), tex.width(), tex.height(), tex.color())), false);

        if (mc.getResourceManager() != null) {
            Identifier pngId = Identifier.of(tex.textureId().getNamespace(),
                    tex.textureId().getPath().endsWith(".png")
                            ? tex.textureId().getPath()
                            : "textures/gui/sprites/" + tex.textureId().getPath() + ".png");
            var res = mc.getResourceManager().getResource(tex.textureId().getPath().endsWith(".png") ? tex.textureId() : pngId);
            if (res.isPresent()) {
                try (InputStream is = res.get().getInputStream();
                     NativeImage img = NativeImage.read(is)) {
                    String fp = ImageFingerprint.getFingerprint(img);
                    String shape = ImageFingerprint.getShapeFingerprint(img);
                    mc.player.sendMessage(Text.of("§7Fingerprint: §b" + fp + " §8(shape=" + shape + ")"), false);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void printDetailedEntry(HudEntry entry) {
        HudFontDecoder.DecodedHudText full = decoder.decodeText(entry.rawText(), true);
        int color = getEntryColor(entry.id()) & 0xFFFFFF;
        String meta = entry.extraMeta() != null ? " §7| " + entry.extraMeta() : "";
        StringBuilder fontsStr = new StringBuilder();
        for (Identifier f : full.fonts()) {
            if (!fontsStr.isEmpty()) fontsStr.append(", ");
            fontsStr.append(f);
        }

        mc.player.sendMessage(Text.of(String.format(Locale.US,
                "§b[HudExtra] §e[%s] §f%s §7(§#%06X§7)%s",
                entry.id(), entry.source(), color, meta)), false);
        mc.player.sendMessage(Text.of("§7Fonts: §f" + (fontsStr.isEmpty() ? "default" : fontsStr)), false);
        mc.player.sendMessage(Text.of("§7Decoded: §a" + (full.decoded().isEmpty() ? "<empty>" : full.decoded())), false);

        List<HudFontDecoder.GlyphToken> tokens = full.tokens();
        if (tokens.isEmpty()) return;

        StringBuilder runBuf = new StringBuilder();
        Identifier runFont = null;
        int runHeight = 0;
        int runAscent = 0;
        String runColor = "#FFFFFF";
        boolean runIsChar = false;
        Set<String> seenIcons = new LinkedHashSet<>();
        int printed = 0;

        for (HudFontDecoder.GlyphToken tok : tokens) {
            if ("TEXT".equals(tok.kind()) || "CHAR".equals(tok.kind())) {
                boolean isChar = "CHAR".equals(tok.kind());
                boolean sameRun = !runBuf.isEmpty()
                        && runIsChar == isChar
                        && Objects.equals(runFont, tok.fontId())
                        && (!isChar || (runHeight == tok.height() && runAscent == tok.ascent()));
                if (!sameRun && !runBuf.isEmpty()) {
                    printTextRun(runIsChar, runBuf.toString(), runFont, runHeight, runAscent, runColor);
                    runBuf.setLength(0);
                    printed++;
                    if (printed >= 25) break;
                }
                if (runBuf.isEmpty()) {
                    runIsChar = isChar;
                    runFont = tok.fontId();
                    runHeight = tok.height();
                    runAscent = tok.ascent();
                    runColor = tok.colorHex();
                }
                runBuf.append(tok.decoded());
                continue;
            }

            if ("SPACE".equals(tok.kind())) {
                if (tok.advance() >= 64.0f) {
                    if (!runBuf.isEmpty()) {
                        printTextRun(runIsChar, runBuf.toString(), runFont, runHeight, runAscent, runColor);
                        runBuf.setLength(0);
                        printed++;
                        if (printed >= 25) break;
                    }
                } else if (tok.advance() >= 3.0f && !runBuf.isEmpty() && runBuf.charAt(runBuf.length() - 1) != ' ') {
                    runBuf.append(' ');
                }
                continue;
            }

            if ("IMG".equals(tok.kind())) {
                if (!runBuf.isEmpty()) {
                    printTextRun(runIsChar, runBuf.toString(), runFont, runHeight, runAscent, runColor);
                    runBuf.setLength(0);
                    printed++;
                    if (printed >= 25) break;
                }
                String iconKey = tok.textureId() + "|" + tok.ascent();
                if (seenIcons.add(iconKey)) {
                    mc.player.sendMessage(Text.of(String.format(Locale.US,
                            "  §8[IMG] §d%s §7tex=§f%s §7h=%d asc=%d fp=§b%s",
                            tok.decoded(), tok.textureId(), tok.height(), tok.ascent(), tok.fingerprint())), false);
                    printed++;
                    if (printed >= 25) break;
                }
            }
        }
        if (!runBuf.isEmpty() && printed < 25) {
            printTextRun(runIsChar, runBuf.toString(), runFont, runHeight, runAscent, runColor);
        }
    }

    private void printTextRun(boolean isCustomChar, String text, Identifier font, int height, int ascent, String colorHex) {
        if (isCustomChar) {
            mc.player.sendMessage(Text.of(String.format(Locale.US,
                    "  §8[GLYPH h=%d asc=%d %s] §f\"%s\" §8(%s)",
                    height, ascent, colorHex, text, font)), false);
        } else {
            mc.player.sendMessage(Text.of("  §8[TEXT] §f\"" + text + "\""), false);
        }
    }

    private int getEntryColor(String id) {
        int hash = id.hashCode();
        float hue = (Math.abs(hash) % 360) / 360.0f;
        return Color.HSBtoRGB(hue, 0.85f, 1.0f) | 0xFF000000;
    }
}
