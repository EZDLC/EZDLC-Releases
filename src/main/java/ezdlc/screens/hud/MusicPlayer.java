package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.Theme;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.media.LyricsService;
import ezdlc.util.media.MediaBridge;
import ezdlc.util.media.MediaInfo;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Font;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.shader.Scissor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MusicPlayer extends AbstractHudElement {

    private static final Identifier PREV_ICON = Identifier.of("ezdlc", "icons/mediaplayer/previous.png");
    private static final Identifier PLAY_ICON = Identifier.of("ezdlc", "icons/mediaplayer/play.png");
    private static final Identifier PAUSE_ICON = Identifier.of("ezdlc", "icons/mediaplayer/pause.png");
    private static final Identifier NEXT_ICON = Identifier.of("ezdlc", "icons/mediaplayer/next.png");

    private static final float W = 114.0f;
    private static final float H = 22.0f;
    private static final float ART = 15.0f;

    private boolean bridgeStarted = false;
    private String lastTitle = "";
    private long titleChangeAt = 0L;
    private String lastTrackKey = "";

    private final float[] prevBtn = new float[4];
    private final float[] playBtn = new float[4];
    private final float[] nextBtn = new float[4];

    private float prevHover = 0.0f;
    private float playHover = 0.0f;
    private float nextHover = 0.0f;

    private boolean lyricsOpen = false;
    private float lyricsAnim = 0.0f;
    private float hintHover = 0.0f;
    private int lyricLastIndex = -1;
    private float lyricProgress = 1.0f;
    private boolean lyricFading = false;
    private float lastLyricsHeight = 16.0f;

    public MusicPlayer() {
        super("MusicPlayer", 10, 40, (int) W, (int) H, true);
        setWidth((int) W);
        setHeight((int) H);
    }

    @Override
    public void tick() {
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float alpha = alphaInt / 255.0f;

        MediaBridge bridge = MediaBridge.getInstance();
        if (!bridgeStarted) {
            bridgeStarted = true;
            bridge.start();
        }
        MediaInfo info = bridge.getInfo();
        long now = System.currentTimeMillis();

        String currentTrackKey = info.title + "|" + info.artist;
        if (!currentTrackKey.equals(lastTrackKey)) {
            lastTrackKey = currentTrackKey;
            lyricLastIndex = -1;
            lyricProgress = 0.0f;
            lyricFading = false;
        }

        float dt = lastTickDelta > 0.0f ? Math.min(0.05f, lastTickDelta * 0.05f) : 0.016f;

        LyricsService lyrics = LyricsService.INSTANCE;
        if (info.hasTrack()) {
            lyrics.request(info.title, info.artist, info.durMs);
        }

        boolean chatOpen = isChat(mc.currentScreen);
        boolean showLyrics = lyricsOpen && ((info.hasTrack() && lyrics.hasLyrics()) || chatOpen);
        lyricsAnim = approach(lyricsAnim, showLyrics ? 1.0f : 0.0f, dt, 12.0f);

        boolean lyricsActive = showLyrics || lyricsAnim > 0.01f;
        if (lyricsActive && info.hasTrack()) {
            long posMs = info.livePosMs();
            int cur = lyrics.indexFor(posMs);
            if (cur != lyricLastIndex) {
                lyricLastIndex = cur;
                if (cur >= 0) {
                    lyricProgress = 0.0f;
                    lyricFading = true;
                }
            }
        }

        if (lyricFading) {
            lyricProgress += dt * 3.8f;
            if (lyricProgress >= 1.0f) {
                lyricProgress = 1.0f;
                lyricFading = false;
            }
        }

        float targetLyricsH = lyricsSectionHeight(lyrics);
        lastLyricsHeight = approach(lastLyricsHeight, targetLyricsH, dt, 14.0f);
        float totalH = H + lyricsAnim * lastLyricsHeight;

        setWidth((int) W);
        setHeight((int) Math.ceil(totalH));

        float x = getX();
        float y = getY();

        int accent = bridge.getAccentColor();
        if ((accent >>> 24) == 0) {
            accent = ThemeManager.get().currentAccent();
        }

        HudStyle.drawPill(context, x, y, W, totalH, alpha, HudStyle.PILL_RADIUS, HudStyle.HEADER_BG_ALPHA);

        float artX = x + 3.5f;
        float artY = y + 3.5f;
        drawArt(bridge, info, artX, artY, ART, accent, alpha, now);

        float cx = artX + ART + 4.5f;
        float cw = W - (cx - x) - 28.0f;

        boolean has = info.hasTrack();
        String title = has ? info.title : "Nothing playing";
        String artist = has ? buildSubtitle(info) : (bridge.isAvailable() ? "Start the music" : "Not available");

        if (!title.equals(lastTitle)) {
            lastTitle = title;
            titleChangeAt = now;
        }

        drawScrollingTitle(title, cx, y + 3.2f, cw, 5.5f,
                Theme.withAlpha(has ? 0xFFFFFFFF : Theme.HUD_TEXT_MUTED, alpha), now);

        drawClipped(artist, cx, y + 10.8f, cw, 4.5f,
                Theme.withAlpha(Theme.HUD_TEXT_MUTED, alpha));

        drawControls(info, x, y, accent, alpha);
        drawProgress(info, x, y, accent, alpha);

        if (lyricsActive) {
            Scissor.enable(x, y + H - 1.0f, W, lyricsAnim * lastLyricsHeight + 2.0f, Render2D.getFixedGuiScale());
            drawLyrics(x, y, W, alpha, lyricsAnim, lyrics, info.hasTrack());
            Scissor.disable();
        }

        double mx = mc.mouse != null && mc.getWindow() != null
                ? mc.mouse.getX() * (double) mc.getWindow().getScaledWidth() / (double) mc.getWindow().getWidth()
                : -100;
        double my = mc.mouse != null && mc.getWindow() != null
                ? mc.mouse.getY() * (double) mc.getWindow().getScaledHeight() / (double) mc.getWindow().getHeight()
                : -100;

        boolean inWidget = mx >= x && mx <= x + W && my >= y && my <= y + totalH;
        hintHover = approach(hintHover, inWidget ? 1.0f : 0.0f, dt, 12.0f);
        drawLyricsHint(x, y, W, totalH, alpha);
    }

    private void drawArt(MediaBridge bridge, MediaInfo info,
                         float x, float y, float size, int accent, float alpha, long now) {
        float r = 3.0f;
        Render2D.rect(x, y, size, size, Theme.withAlpha(0xFF1E1E1E, alpha * 0.85f), r);
        Render2D.outline(x, y, size, size, 0.5f, Theme.withAlpha(0xFFFFFFFF, alpha * 0.12f), r);

        if (bridge.isArtReady() && info.hasTrack()) {
            int white = ((int) (alpha * 255) << 24) | 0xFFFFFF;
            Render2D.texture(MediaBridge.ART_ID, x, y, size, size, 0.0f, r, white);
            Render2D.outline(x, y, size, size, 0.5f, Theme.withAlpha(0xFFFFFFFF, alpha * 0.15f), r);

            if (info.playing()) {
                float ew = 4.5f, eh = 4.0f;
                float ex = x + size - ew - 1.5f, ey = y + size - eh - 1.5f;
                Render2D.rect(ex - 1.0f, ey - 1.0f, ew + 2.0f, eh + 2.0f,
                        Theme.withAlpha(0xFF000000, alpha * 0.55f), 1.5f);
                miniWave(ex, ey, ew, eh, 0xFFFFFFFF, alpha * 0.9f, true, now);
            }
        } else {
            float iconSize = 7.0f;
            float ix = x + (size - iconSize) * 0.5f;
            float iy = y + (size - iconSize) * 0.5f;
            Render2D.textureLinear(PLAY_ICON, ix, iy, iconSize, iconSize,
                    Theme.withAlpha(0xFFFFFFFF, alpha * 0.28f));
        }
    }

    private void drawProgress(MediaInfo info, float x, float y, int accent, float alpha) {
        float progH = 1.2f;
        float progX = x + 3.0f;
        float progY = y + H - 1.5f;
        float progW = W - 6.0f;

        Render2D.rect(progX, progY, progW, progH, Theme.withAlpha(0xFFFFFFFF, alpha * 0.10f), 0.6f);

        float p = info.hasTrack() && info.durMs > 0
                ? (float) info.livePosMs() / info.durMs
                : 0.0f;
        float fw = Math.max(0.0f, Math.min(progW, progW * p));
        if (fw > 0.5f) {
            if (Theme.IS_GRADIENT) {
                Render2D.gradientRect(progX, progY, fw, progH,
                        UiColorUtils.getGradient(alpha, progX, progY, fw, progH), 0.6f);
            } else {
                Render2D.rect(progX, progY, fw, progH, Theme.withAlpha(accent, alpha), 0.6f);
            }
        }
    }

    private void drawControls(MediaInfo info, float x, float y, int accent, float alpha) {
        float playX = x + W - 14.0f;
        float ccy = y + (H - 1.5f) * 0.5f;
        float gap = 8.5f;
        float prevX = playX - gap;
        float nextX = playX + gap;

        double mx = mc.mouse != null && mc.getWindow() != null
                ? mc.mouse.getX() * (double) mc.getWindow().getScaledWidth() / (double) mc.getWindow().getWidth()
                : -100;
        double my = mc.mouse != null && mc.getWindow() != null
                ? mc.mouse.getY() * (double) mc.getWindow().getScaledHeight() / (double) mc.getWindow().getHeight()
                : -100;

        float dt = lastTickDelta > 0.0f ? Math.min(0.05f, lastTickDelta * 0.05f) : 0.016f;

        setBounds(prevBtn, prevX, ccy, 9.0f);
        boolean prevHov = hit(prevBtn, mx, my);
        prevHover = approach(prevHover, prevHov ? 1.0f : 0.0f, dt, 14.0f);
        int prevCol = Theme.mix(Theme.withAlpha(Theme.HUD_TEXT_MUTED, alpha), Theme.withAlpha(0xFFFFFFFF, alpha), prevHover);
        Render2D.textureLinear(PREV_ICON, prevX - 3.0f, ccy - 3.0f, 6.0f, 6.0f, prevCol);

        setBounds(playBtn, playX, ccy, 10.0f);
        boolean playHov = hit(playBtn, mx, my);
        playHover = approach(playHover, playHov ? 1.0f : 0.0f, dt, 14.0f);

        if (playHover > 0.01f) {
            Render2D.rect(playX - 4.5f, ccy - 4.5f, 9.0f, 9.0f,
                    Theme.withAlpha(0xFFFFFFFF, alpha * 0.12f * playHover), 4.5f);
        }

        Identifier pIcon = info.playing() ? PAUSE_ICON : PLAY_ICON;
        int playCol = Theme.mix(Theme.withAlpha(0xFFFFFFFF, alpha * 0.9f), Theme.withAlpha(accent, alpha), playHover);
        Render2D.textureLinear(pIcon, playX - 3.5f, ccy - 3.5f, 7.0f, 7.0f, playCol);

        setBounds(nextBtn, nextX, ccy, 9.0f);
        boolean nextHov = hit(nextBtn, mx, my);
        nextHover = approach(nextHover, nextHov ? 1.0f : 0.0f, dt, 14.0f);
        int nextCol = Theme.mix(Theme.withAlpha(Theme.HUD_TEXT_MUTED, alpha), Theme.withAlpha(0xFFFFFFFF, alpha), nextHover);
        Render2D.textureLinear(NEXT_ICON, nextX - 3.0f, ccy - 3.0f, 6.0f, 6.0f, nextCol);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float totalH = H + lyricsAnim * lastLyricsHeight;
        float x = getX();
        float y = getY();
        if (button == 1) {
            if (mouseX >= x && mouseX <= x + W && mouseY >= y && mouseY <= y + totalH) {
                lyricsOpen = !lyricsOpen;
                return true;
            }
        }
        if (button != 0) return false;
        MediaBridge b = MediaBridge.getInstance();
        if (hit(prevBtn, mouseX, mouseY)) { b.previous(); return true; }
        if (hit(playBtn, mouseX, mouseY)) { b.playPause(); return true; }
        if (hit(nextBtn, mouseX, mouseY)) { b.next(); return true; }
        return false;
    }

    private float lyricsSectionHeight(LyricsService lyrics) {
        if (!lyrics.hasLyrics()) {
            return 14.0f;
        }
        float maxW = W - 14.0f;
        int cur = Math.max(0, lyricLastIndex);

        List<String> curLines = wrapText(Fonts.INTER_SEMIBOLD, lyrics.lineText(cur), 5.5f, maxW);
        List<String> nextLines = cur + 1 < lyrics.lines().size()
                ? wrapText(Fonts.INTER_REGULAR, lyrics.lineText(cur + 1), 4.5f, maxW)
                : Collections.emptyList();

        float h = 4.0f;
        if (!curLines.isEmpty()) {
            h += curLines.size() * 7.0f;
        }
        if (!nextLines.isEmpty()) {
            h += 1.5f + nextLines.size() * 5.5f;
        }
        h += 3.5f;
        return h;
    }

    private void drawLyrics(float x, float y, float w, float alpha, float smooth, LyricsService lyrics, boolean hasTrack) {
        float maxW = w - 14.0f;
        float centerX = x + w * 0.5f;
        float yCursor = y + H + 3.0f;

        float eased = lyricFading ? (1.0f - (float) Math.pow(1.0f - Math.min(1.0f, lyricProgress), 3)) : 1.0f;
        float slide = (1.0f - eased) * 4.0f;

        if (!hasTrack || !lyrics.hasLyrics()) {
            String placeholder = !hasTrack ? "Lyrics..." : switch (lyrics.status()) {
                case LOADING -> "Searching...";
                case NOT_FOUND -> "No lyrics";
                case ERROR -> "Lyrics error";
                default -> "Lyrics...";
            };
            int col = Theme.withAlpha(Theme.HUD_TEXT_MUTED, alpha * smooth * 0.75f);
            Fonts.INTER_REGULAR.drawCentered(placeholder, centerX, yCursor + 2.5f + slide, 5.0f, col);
            return;
        }

        int cur = Math.max(0, lyricLastIndex);
        int white = Theme.withAlpha(0xFFFFFFFF, alpha * smooth * eased);
        int gray = Theme.withAlpha(Theme.HUD_TEXT_MUTED, alpha * smooth * eased * 0.85f);

        List<String> curLines = wrapText(Fonts.INTER_SEMIBOLD, lyrics.lineText(cur), 5.5f, maxW);
        for (String row : curLines) {
            Fonts.INTER_SEMIBOLD.drawCentered(row, centerX, yCursor + slide, 5.5f, white);
            yCursor += 7.0f;
        }

        if (cur + 1 < lyrics.lines().size()) {
            yCursor += 1.5f;
            List<String> nextLines = wrapText(Fonts.INTER_REGULAR, lyrics.lineText(cur + 1), 4.5f, maxW);
            for (String row : nextLines) {
                Fonts.INTER_REGULAR.drawCentered(row, centerX, yCursor + slide, 4.5f, gray);
                yCursor += 5.5f;
            }
        }
    }

    private void drawLyricsHint(float x, float y, float w, float totalH, float alpha) {
        if (hintHover <= 0.01f) return;
        float offset = (1.0f - hintHover) * 3.0f;
        int col = Theme.withAlpha(Theme.HUD_TEXT_MUTED, alpha * hintHover * 0.9f);
        String msg = lyricsOpen ? "RMB - Close text" : "RMB - Open text";
        Fonts.INTER_REGULAR.drawCentered(msg, x + w * 0.5f, y + totalH + 3.0f + offset, 4.5f, col);
    }

    private List<String> wrapText(Font font, String text, float size, float maxWidth) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }
        String[] words = text.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (line.isEmpty()) {
                line.append(word);
                continue;
            }
            String candidate = line + " " + word;
            if (font.getWidth(candidate, size) <= maxWidth) {
                line.append(" ").append(word);
            } else {
                result.add(line.toString());
                line = new StringBuilder(word);
            }
        }
        if (!line.isEmpty()) {
            result.add(line.toString());
        }
        return result;
    }

    private static void setBounds(float[] r, float cx, float cy, float s) {
        r[0] = cx - s * 0.5f;
        r[1] = cy - s * 0.5f;
        r[2] = s;
        r[3] = s;
    }

    private static boolean hit(float[] r, double mx, double my) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private void drawScrollingTitle(String text, float x, float y, float w,
                                    float size, int color, long now) {
        float tw = Fonts.INTER_SEMIBOLD.getWidth(text, size);
        if (tw <= w) {
            Fonts.INTER_SEMIBOLD.draw(text, x, y, size, color);
            return;
        }
        float overflow = tw - w + 6.0f;
        float speed = 16.0f;
        float pause = 1400.0f;
        float travel = overflow / speed * 1000.0f;
        float period = 2.0f * pause + 2.0f * travel;
        float phase = (now - titleChangeAt) % (long) period;
        float off;
        if (phase < pause) {
            off = 0.0f;
        } else if (phase < pause + travel) {
            off = (phase - pause) / travel * overflow;
        } else if (phase < 2.0f * pause + travel) {
            off = overflow;
        } else {
            off = overflow - (phase - (2.0f * pause + travel)) / travel * overflow;
        }

        Scissor.enable(x, y - 1.0f, w, size + 3.0f, Render2D.getFixedGuiScale());
        Fonts.INTER_SEMIBOLD.draw(text, x - off, y, size, color);
        Scissor.disable();
    }

    private void drawClipped(String text, float x, float y, float w, float size, int color) {
        Scissor.enable(x, y - 1.0f, w, size + 3.0f, Render2D.getFixedGuiScale());
        Fonts.INTER_REGULAR.draw(text, x, y, size, color);
        Scissor.disable();
    }

    private String buildSubtitle(MediaInfo info) {
        if (!info.artist.isEmpty()) return info.artist;
        return info.album;
    }

    private void miniWave(float x, float y, float w, float h,
                          int color, float alpha, boolean playing, long now) {
        int bars = 3;
        float bw = 1.0f;
        float step = (w - bw) / (bars - 1.0f);
        for (int i = 0; i < bars; i++) {
            float phase = now / 1000.0f * 6.0f + i * 1.5f;
            float amp = playing ? (0.35f + 0.65f * (float) Math.sin(phase)) : 0.25f;
            float bh = Math.max(h * 0.25f, h * amp);
            float bx = x + i * step;
            float by = y + (h - bh);
            Render2D.rect(bx, by, bw, bh, Theme.withAlpha(color, alpha), bw * 0.5f);
        }
    }
    private float approach(float cur, float target, float dt, float speed) {
        float d = target - cur;
        if (Math.abs(d) < 0.0004f) return target;
        return cur + d * Math.min(speed * dt, 1.0f);
    }
}
