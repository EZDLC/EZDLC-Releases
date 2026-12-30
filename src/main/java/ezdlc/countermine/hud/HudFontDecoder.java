package ezdlc.countermine.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.IMinecraft;
import ezdlc.util.image.ImageFingerprint;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HudFontDecoder implements IMinecraft {
    private static final Identifier DEFAULT_FONT = Identifier.ofVanilla("default");
    private static final String[] MINECRAFT_FONT_ROWS = {
            "€!\"#$%&'()*+,-./",
            "0123456789:;<=>?",
            "@ABCDEFGHIJKLMNO",
            "PQRSTUVWXYZ[\\]^_",
            "`abcdefghijklmno",
            "pqrstuvwxyz{|}~₣",
            "БГДЖЗИЛПУФЦЧШЩЪЫ",
            "ЬЭЮЯбвгджзиклмнп",
            "тфцчшщъыьэюяЙйЁё",
            "ҐґЄєЇїЎўӘәҒғҚқҢң",
            "ӨөҰұҮүҺһİı¿     ",
            "ÉéÂâÊêÎîÔôÛûÀàÈè",
            "ÙùÜüŸÿÇçÄäÖößẞÑñ",
            "ÌìÒòÓóĄąĆćĘęŁłŃń",
            "ŚśŹźŻżĞğŞşÁáÃãÍí",
            "ÕõÚú            "
    };
    private static final String[] ASCII_FONT_ROWS = {
            "                ",
            "                ",
            " !\"#$%&'()*+,-./",
            "0123456789:;<=>?",
            "@ABCDEFGHIJKLMNO",
            "PQRSTUVWXYZ[\\]^_",
            "`abcdefghijklmno",
            "pqrstuvwxyz{|}~ ",
            "                ",
            "                ",
            "                ",
            "                ",
            "                ",
            "                ",
            "                ",
            "                "
    };

    public record GlyphDef(boolean mappedChar, char decodedChar, Identifier textureId, int height, int ascent) {
    }

    public record GlyphToken(
            Identifier fontId,
            int codePoint,
            String kind,
            String decoded,
            Identifier textureId,
            int height,
            int ascent,
            float advance,
            String colorHex,
            String fingerprint,
            String shapeFingerprint
    ) {
    }

    public record DecodedHudText(String raw, String decoded, List<GlyphToken> tokens, Set<Identifier> fonts) {
    }

    public record WidgetSlice(Text sliceText, DecodedHudText decoded, int primaryAscent, int primaryHeight, Identifier primaryFont) {
    }

    public record PositionedWidgetSlice(WidgetSlice slice, float relX, float relY, float relW, float relH) {
    }

    private static final class FontTable {
        final Map<Integer, Float> spaceAdvances = new HashMap<>();
        final Map<Integer, GlyphDef> glyphs = new HashMap<>();
        final Map<Long, Map<Character, Integer>> reverseByLayout = new HashMap<>();
        final Map<Character, Integer> reverseFallback = new HashMap<>();
        final List<Identifier> references = new ArrayList<>();
        boolean hasTtf = false;
        float ttfShiftX = 0.0f;
        float ttfShiftY = 0.0f;
        float ttfSize = 11.0f;
    }

    private static long packLayoutKey(int height, int ascent) {
        return (((long) height) << 32) | (ascent & 0xFFFFFFFFL);
    }

    private final Map<Identifier, FontTable> fontTables = new ConcurrentHashMap<>();
    private final Map<Identifier, String[]> fingerprintCache = new ConcurrentHashMap<>();
    private final Map<Identifier, String[]> sheetLayoutCache = new ConcurrentHashMap<>();
    private volatile boolean loaded = false;

    public void ensureLoaded() {
        if (loaded || mc.getResourceManager() == null) return;
        synchronized (this) {
            if (loaded) return;
            loadAllFonts();
            loaded = true;
        }
    }

    public void clear() {
        fontTables.clear();
        fingerprintCache.clear();
        sheetLayoutCache.clear();
        loaded = false;
    }

    private void loadAllFonts() {
        try {
            var resources = mc.getResourceManager().findResources("font", id -> id.getPath().endsWith(".json"));
            for (var entry : resources.entrySet()) {
                Identifier resId = entry.getKey();
                String path = resId.getPath();
                if (!path.startsWith("font/") || !path.endsWith(".json")) continue;
                String fontName = path.substring(5, path.length() - 5);
                Identifier fontId = Identifier.of(resId.getNamespace(), fontName);

                try (InputStream is = entry.getValue().getInputStream();
                     InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    JsonArray providers = root.getAsJsonArray("providers");
                    if (providers == null) continue;

                    FontTable table = new FontTable();
                    for (JsonElement provEl : providers) {
                        if (!provEl.isJsonObject()) continue;
                        JsonObject prov = provEl.getAsJsonObject();
                        String type = prov.has("type") ? prov.get("type").getAsString() : "";

                        if ("space".equals(type) && prov.has("advances") && prov.get("advances").isJsonObject()) {
                            JsonObject advances = prov.getAsJsonObject("advances");
                            for (var advEntry : advances.entrySet()) {
                                String key = advEntry.getKey();
                                if (key == null || key.isEmpty()) continue;
                                int cp = key.codePointAt(0);
                                table.spaceAdvances.put(cp, advEntry.getValue().getAsFloat());
                            }
                        } else if ("bitmap".equals(type) && prov.has("file") && prov.has("chars")) {
                            Identifier texId = parseTexturePath(prov.get("file").getAsString());
                            String texPath = texId.getPath();
                            boolean isVanillaFontTex = "minecraft".equals(texId.getNamespace())
                                    && (texPath.equals("textures/font/ascii.png")
                                    || texPath.equals("textures/font/nonlatin_european.png")
                                    || texPath.equals("textures/font/accented.png"));
                            int height = prov.has("height") ? prov.get("height").getAsInt() : 8;
                            int ascent = prov.has("ascent") ? prov.get("ascent").getAsInt() : 7;
                            if (isVanillaFontTex && height == 8 && ascent == 7) {
                                continue;
                            }

                            JsonArray charsArr = prov.getAsJsonArray("chars");
                            String[] sheetTable = resolveSheetTable(texId, charsArr);
                            int firstRowCols = charsArr.isEmpty() ? 0 : charsArr.get(0).getAsString().codePoints().toArray().length;
                            boolean multiCellGrid = charsArr.size() >= 2 && firstRowCols >= 8;

                            for (int row = 0; row < charsArr.size(); row++) {
                                String rowStr = charsArr.get(row).getAsString();
                                int[] cps = rowStr.codePoints().toArray();
                                for (int col = 0; col < cps.length; col++) {
                                    int cp = cps[col];
                                    if (cp == 0 || cp == ' ') continue;
                                    if (sheetTable == null && multiCellGrid && cp < 0xA000 && ascent == 7 && height == 8) continue;
                                    char decodedChar = 0;
                                    boolean mapped = false;
                                    if (sheetTable != null && row < sheetTable.length) {
                                        String refRow = sheetTable[row];
                                        if (col < refRow.length()) {
                                            char candidate = refRow.charAt(col);
                                            if (candidate != ' ') {
                                                decodedChar = candidate;
                                                mapped = true;
                                            }
                                        }
                                    } else if (cp < 0xA000 && !Character.isISOControl(cp)) {
                                        decodedChar = (char) cp;
                                        mapped = true;
                                    }
                                    table.glyphs.putIfAbsent(cp, new GlyphDef(mapped, decodedChar, texId, height, ascent));
                                    if (mapped) {
                                        long layoutKey = packLayoutKey(height, ascent);
                                        table.reverseByLayout
                                                .computeIfAbsent(layoutKey, k -> new HashMap<>())
                                                .putIfAbsent(decodedChar, cp);
                                        table.reverseFallback.putIfAbsent(decodedChar, cp);
                                    }
                                }
                            }
                        } else if ("ttf".equals(type)) {
                            table.hasTtf = true;
                            if (prov.has("size")) {
                                table.ttfSize = prov.get("size").getAsFloat();
                            }
                            if (prov.has("shift") && prov.get("shift").isJsonArray()) {
                                JsonArray shiftArr = prov.getAsJsonArray("shift");
                                if (shiftArr.size() >= 2) {
                                    table.ttfShiftX = shiftArr.get(0).getAsFloat();
                                    table.ttfShiftY = shiftArr.get(1).getAsFloat();
                                }
                            }
                        } else if ("reference".equals(type) && prov.has("id")) {
                            Identifier refId = Identifier.tryParse(prov.get("id").getAsString());
                            if (refId != null) {
                                table.references.add(refId);
                            }
                        }
                    }
                    fontTables.put(fontId, table);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private String[] resolveSheetTable(Identifier texId, JsonArray charsArr) {
        if (texId == null || charsArr == null || charsArr.size() < 2) return null;
        int firstRowCols = charsArr.get(0).getAsString().codePoints().toArray().length;
        if (firstRowCols < 8) return null;
        if (!isEncodedCipherSheet(charsArr)) return null;

        String path = texId.getPath();
        if (path.endsWith("minecraft_font.png")) {
            return MINECRAFT_FONT_ROWS;
        }
        if (path.endsWith("ascii.png")) {
            return ASCII_FONT_ROWS;
        }

        return sheetLayoutCache.computeIfAbsent(texId, id -> detectSheetLayout(id, charsArr.size(), firstRowCols));
    }

    private static boolean isEncodedCipherSheet(JsonArray charsArr) {
        int total = 0;
        for (int r = 0; r < charsArr.size(); r++) {
            int[] cps = charsArr.get(r).getAsString().codePoints().toArray();
            for (int cp : cps) {
                if (cp == 0 || cp == ' ') continue;
                if (cp < 0xA000) {
                    return false;
                }
                total++;
            }
        }
        return total >= 16;
    }

    private String[] detectSheetLayout(Identifier texId, int rows, int cols) {
        if (mc.getResourceManager() == null) return MINECRAFT_FONT_ROWS;
        try {
            var res = mc.getResourceManager().getResource(texId);
            if (res.isEmpty()) return MINECRAFT_FONT_ROWS;
            try (InputStream is = res.get().getInputStream();
                 NativeImage img = NativeImage.read(is)) {
                int cellW = Math.max(1, img.getWidth() / Math.max(1, cols));
                int cellH = Math.max(1, img.getHeight() / Math.max(1, rows));
                boolean row0HasPixels = cellHasOpaquePixels(img, 0, 0, cellW, cellH)
                        || (cols > 1 && cellHasOpaquePixels(img, cellW, 0, cellW, cellH));
                return row0HasPixels ? MINECRAFT_FONT_ROWS : ASCII_FONT_ROWS;
            }
        } catch (Exception e) {
            return MINECRAFT_FONT_ROWS;
        }
    }

    private static boolean cellHasOpaquePixels(NativeImage img, int startX, int startY, int w, int h) {
        int endX = Math.min(img.getWidth(), startX + w);
        int endY = Math.min(img.getHeight(), startY + h);
        for (int y = startY; y < endY; y++) {
            for (int x = startX; x < endX; x++) {
                if ((img.getColorArgb(x, y) >>> 24) > 16) {
                    return true;
                }
            }
        }
        return false;
    }

    private Identifier parseTexturePath(String file) {
        String clean = file.trim();
        String ns = "minecraft";
        String path = clean;
        int colon = clean.indexOf(':');
        if (colon >= 0) {
            ns = clean.substring(0, colon);
            path = clean.substring(colon + 1);
        }
        if (!path.startsWith("textures/")) {
            path = "textures/" + path;
        }
        return Identifier.of(ns, path);
    }

    private Float findSpaceAdvance(Identifier fontId, int cp, int depth) {
        if (depth > 4 || fontId == null) return null;
        FontTable table = fontTables.get(fontId);
        if (table == null) return null;
        Float adv = table.spaceAdvances.get(cp);
        if (adv != null) return adv;
        for (Identifier ref : table.references) {
            Float refAdv = findSpaceAdvance(ref, cp, depth + 1);
            if (refAdv != null) return refAdv;
        }
        return null;
    }

    private GlyphDef findGlyph(Identifier fontId, int cp, int depth) {
        if (depth > 4 || fontId == null) return null;
        FontTable table = fontTables.get(fontId);
        if (table == null) return null;
        GlyphDef def = table.glyphs.get(cp);
        if (def != null) return def;
        for (Identifier ref : table.references) {
            GlyphDef refDef = findGlyph(ref, cp, depth + 1);
            if (refDef != null) return refDef;
        }
        return null;
    }

    private Integer encodeChar(Identifier fontId, int height, int ascent, char ch, int depth) {
        if (depth > 4 || fontId == null) return null;
        FontTable table = fontTables.get(fontId);
        if (table == null) return null;
        Map<Character, Integer> byLayout = table.reverseByLayout.get(packLayoutKey(height, ascent));
        if (byLayout != null) {
            Integer cp = byLayout.get(ch);
            if (cp != null) return cp;
        }
        Integer fallback = table.reverseFallback.get(ch);
        if (fallback != null) return fallback;
        for (Identifier ref : table.references) {
            Integer refCp = encodeChar(ref, height, ascent, ch, depth + 1);
            if (refCp != null) return refCp;
        }
        return null;
    }

    public boolean hasCustomFontOrGlyphs(Text text) {
        if (text == null) return false;
        final boolean[] found = {false};
        text.visit((style, segment) -> {
            if (!resolveFontId(style).equals(DEFAULT_FONT)) {
                found[0] = true;
                return Optional.of(Boolean.TRUE);
            }
            for (int i = 0; i < segment.length(); i++) {
                if (segment.charAt(i) >= '\uA000') {
                    found[0] = true;
                    return Optional.of(Boolean.TRUE);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return found[0];
    }

    public Text replaceDecoded(Text original, Map<String, String> replacements, boolean ignoreCase) {
        return replaceDecoded(original, replacements, ignoreCase, true);
    }

    public Text replaceDecoded(Text original, Map<String, String> replacements, boolean ignoreCase, boolean compensateWidth) {
        if (original == null || replacements == null || replacements.isEmpty()) return original;
        ensureLoaded();

        List<String> keys = new ArrayList<>(replacements.keySet());
        keys.removeIf(k -> k == null || k.isEmpty());
        if (keys.isEmpty()) return original;
        keys.sort((a, b) -> Integer.compare(b.length(), a.length()));

        return transformTextRuns(original, (decodedStr) -> {
            String out = decodedStr;
            for (String key : keys) {
                String rep = replacements.get(key);
                if (rep == null) rep = "";
                out = replaceLiteral(out, key, rep, ignoreCase);
            }
            return out;
        }, compensateWidth);
    }

    public Text replacePattern(Text original, Pattern regex, String replacement) {
        return replacePattern(original, regex, replacement, true);
    }

    public Text replacePattern(Text original, Pattern regex, String replacement, boolean compensateWidth) {
        if (original == null || regex == null) return original;
        ensureLoaded();
        String rep = replacement == null ? "" : replacement;
        return transformTextRuns(original, decodedStr -> regex.matcher(decodedStr).replaceAll(Matcher.quoteReplacement(rep)), compensateWidth);
    }

    private interface RunTransformer {
        String transform(String decoded);
    }

    private record Span(Style style, String raw, String origRaw, boolean customEncoded, int height, int ascent) {
    }

    private Text transformTextRuns(Text original, RunTransformer transformer, boolean compensateWidth) {
        List<Span> spans = new ArrayList<>();
        original.visit((style, segment) -> {
            if (segment == null || segment.isEmpty()) return Optional.empty();
            Identifier fontId = resolveFontId(style);
            int[] cps = segment.codePoints().toArray();
            StringBuilder runBuf = new StringBuilder();
            StringBuilder origBuf = new StringBuilder();
            boolean runCustom = false;
            int runHeight = 0;
            int runAscent = 0;

            for (int cp : cps) {
                Float spaceAdv = findSpaceAdvance(fontId, cp, 0);
                GlyphDef def = spaceAdv == null ? findGlyph(fontId, cp, 0) : null;

                if (spaceAdv != null || (def != null && !def.mappedChar())) {
                    if (!runBuf.isEmpty()) {
                        spans.add(new Span(style, runBuf.toString(), origBuf.toString(), runCustom, runHeight, runAscent));
                        runBuf.setLength(0);
                        origBuf.setLength(0);
                    }
                    String rawChar = new String(Character.toChars(cp));
                    spans.add(new Span(style, rawChar, rawChar, false, 0, 0));
                    runCustom = false;
                    runHeight = 0;
                    runAscent = 0;
                    continue;
                }

                if (def != null) {
                    if (!runBuf.isEmpty() && (!runCustom || runHeight != def.height() || runAscent != def.ascent())) {
                        spans.add(new Span(style, runBuf.toString(), origBuf.toString(), runCustom, runHeight, runAscent));
                        runBuf.setLength(0);
                        origBuf.setLength(0);
                    }
                    runCustom = true;
                    runHeight = def.height();
                    runAscent = def.ascent();
                    runBuf.append(def.decodedChar());
                    origBuf.appendCodePoint(cp);
                } else {
                    if (!runBuf.isEmpty() && runCustom) {
                        spans.add(new Span(style, runBuf.toString(), origBuf.toString(), true, runHeight, runAscent));
                        runBuf.setLength(0);
                        origBuf.setLength(0);
                    }
                    runCustom = false;
                    runHeight = 0;
                    runAscent = 0;
                    runBuf.appendCodePoint(cp);
                    origBuf.appendCodePoint(cp);
                }
            }
            if (!runBuf.isEmpty()) {
                spans.add(new Span(style, runBuf.toString(), origBuf.toString(), runCustom, runHeight, runAscent));
            }
            return Optional.empty();
        }, Style.EMPTY);

        if (spans.isEmpty()) return original;

        boolean changed = false;
        MutableText result = Text.empty();
        for (Span span : spans) {
            if (span.height() == 0 && span.ascent() == 0 && !span.customEncoded() && span.raw().length() <= 2) {
                int cp = span.raw().codePointAt(0);
                Identifier fontId = resolveFontId(span.style());
                if (findSpaceAdvance(fontId, cp, 0) != null) {
                    result.append(Text.literal(span.origRaw()).setStyle(span.style()));
                    continue;
                }
                GlyphDef g = findGlyph(fontId, cp, 0);
                if (g != null && !g.mappedChar()) {
                    result.append(Text.literal(span.origRaw()).setStyle(span.style()));
                    continue;
                }
            }

            String updated = transformer.transform(span.raw());
            boolean spanChanged = !updated.equals(span.raw());
            if (spanChanged) {
                changed = true;
            }
            if (span.customEncoded()) {
                if (!spanChanged) {
                    result.append(Text.literal(span.origRaw()).setStyle(span.style()));
                } else {
                    Identifier fontId = resolveFontId(span.style());
                    StringBuilder reencoded = new StringBuilder(updated.length());
                    for (int i = 0; i < updated.length(); i++) {
                        char ch = updated.charAt(i);
                        Integer encodedCp = encodeChar(fontId, span.height(), span.ascent(), ch, 0);
                        if (encodedCp != null) {
                            reencoded.appendCodePoint(encodedCp);
                        } else {
                            reencoded.append(ch);
                        }
                    }
                    String newEncStr = reencoded.toString();
                    int deltaPx = 0;
                    if (compensateWidth && mc.textRenderer != null) {
                        int origW = mc.textRenderer.getWidth(Text.literal(span.origRaw()).setStyle(span.style()));
                        int newW = mc.textRenderer.getWidth(Text.literal(newEncStr).setStyle(span.style()));
                        deltaPx = origW - newW;
                    }
                    result.append(Text.literal(newEncStr).setStyle(span.style()));
                    if (deltaPx != 0) {
                        Text padAfter = buildSpacePaddingText(fontId, deltaPx);
                        if (padAfter != null) result.append(padAfter);
                    }
                }
            } else {
                Identifier fontId = resolveFontId(span.style());
                int deltaPx = 0;
                if (compensateWidth && spanChanged && mc.textRenderer != null && !fontId.equals(DEFAULT_FONT)) {
                    int origW = mc.textRenderer.getWidth(Text.literal(span.origRaw()).setStyle(span.style()));
                    int newW = mc.textRenderer.getWidth(Text.literal(updated).setStyle(span.style()));
                    deltaPx = origW - newW;
                }
                result.append(Text.literal(updated).setStyle(span.style()));
                if (deltaPx != 0) {
                    Text padAfter = buildSpacePaddingText(fontId, deltaPx);
                    if (padAfter != null) result.append(padAfter);
                }
            }
        }

        return changed ? result : original;
    }

    private Text buildSpacePaddingText(Identifier preferredFontId, int pixels) {
        if (pixels == 0) return null;

        Identifier spaceFontId = null;
        FontTable spaceTable = null;
        Identifier[] candidates = {
                preferredFontId,
                Identifier.of("glyphs", "font"),
                Identifier.of("bcs", "font"),
                DEFAULT_FONT
        };
        for (Identifier cand : candidates) {
            if (cand == null) continue;
            FontTable t = fontTables.get(cand);
            if (t != null && hasMatchingSignSpace(t, pixels)) {
                spaceFontId = cand;
                spaceTable = t;
                break;
            }
        }
        if (spaceTable == null) {
            for (var entry : fontTables.entrySet()) {
                if (hasMatchingSignSpace(entry.getValue(), pixels)) {
                    spaceFontId = entry.getKey();
                    spaceTable = entry.getValue();
                    break;
                }
            }
        }
        if (spaceTable == null) return null;

        boolean positive = pixels > 0;
        int remaining = pixels;
        StringBuilder sb = new StringBuilder();

        for (int step = 0; step < 16 && remaining != 0; step++) {
            int bestCp = 0;
            int bestAdv = 0;
            for (var advEntry : spaceTable.spaceAdvances.entrySet()) {
                int adv = Math.round(advEntry.getValue());
                if (adv == 0 || (adv > 0) != positive) continue;
                if (Math.abs(adv) <= Math.abs(remaining) && Math.abs(adv) > Math.abs(bestAdv)) {
                    bestAdv = adv;
                    bestCp = advEntry.getKey();
                }
            }
            if (bestCp == 0) break;
            sb.appendCodePoint(bestCp);
            remaining -= bestAdv;
        }

        if (sb.isEmpty()) return null;
        return Text.literal(sb.toString()).setStyle(Style.EMPTY.withFont(new StyleSpriteSource.Font(spaceFontId)));
    }

    private static boolean hasMatchingSignSpace(FontTable table, int pixels) {
        if (table.spaceAdvances.isEmpty()) return false;
        boolean positive = pixels > 0;
        for (float v : table.spaceAdvances.values()) {
            int adv = Math.round(v);
            if (adv != 0 && (adv > 0) == positive && Math.abs(adv) <= 32) {
                return true;
            }
        }
        return false;
    }

    private static String replaceLiteral(String source, String target, String replacement, boolean ignoreCase) {
        if (!ignoreCase) {
            return source.replace(target, replacement);
        }
        return Pattern.compile(Pattern.quote(target), Pattern.CASE_INSENSITIVE).matcher(source).replaceAll(Matcher.quoteReplacement(replacement));
    }

    public DecodedHudText decodeText(Text text, boolean includeDetails) {
        if (text == null) {
            return new DecodedHudText("", "", Collections.emptyList(), Collections.emptySet());
        }
        ensureLoaded();

        String raw = text.getString();
        StringBuilder out = new StringBuilder();
        List<GlyphToken> tokens = includeDetails ? new ArrayList<>() : Collections.emptyList();
        Set<Identifier> fonts = new LinkedHashSet<>();
        final int[] lastAscent = {Integer.MIN_VALUE};
        final String[] lastImgGroup = {null};
        final int[] lastImgCount = {0};

        text.visit((style, segment) -> {
            if (segment == null || segment.isEmpty()) return Optional.empty();
            Identifier fontId = resolveFontId(style);
            fonts.add(fontId);
            TextColor tc = style.getColor();
            String colorHex = tc != null ? String.format("#%06X", tc.getRgb() & 0xFFFFFF) : "#FFFFFF";

            int[] cps = segment.codePoints().toArray();
            for (int cp : cps) {
                Float spaceAdv = findSpaceAdvance(fontId, cp, 0);
                if (spaceAdv != null) {
                    flushCollapsedImg(out, lastImgGroup, lastImgCount);
                    if (spaceAdv >= 64.0f) {
                        appendSeparator(out, " | ");
                    } else if (spaceAdv >= 3.0f) {
                        appendSeparator(out, " ");
                    }
                    if (includeDetails) {
                        tokens.add(new GlyphToken(fontId, cp, "SPACE", String.format(Locale.US, "space(%.0f)", spaceAdv),
                                null, 0, 0, spaceAdv, colorHex, null, null));
                    }
                    continue;
                }

                GlyphDef def = findGlyph(fontId, cp, 0);
                if (def != null) {
                    if (lastAscent[0] != Integer.MIN_VALUE && Math.abs(def.ascent() - lastAscent[0]) >= 1000) {
                        flushCollapsedImg(out, lastImgGroup, lastImgCount);
                        appendSeparator(out, " | ");
                    }
                    lastAscent[0] = def.ascent();

                    if (def.mappedChar()) {
                        flushCollapsedImg(out, lastImgGroup, lastImgCount);
                        out.append(def.decodedChar());
                        if (includeDetails) {
                            tokens.add(new GlyphToken(fontId, cp, "CHAR", String.valueOf(def.decodedChar()),
                                    def.textureId(), def.height(), def.ascent(), 0, colorHex, null, null));
                        }
                    } else {
                        String shortName = shortenTextureName(def.textureId());
                        String groupKey = shortName.startsWith("fl_") ? "bar:fl" : shortName;
                        if (groupKey.equals(lastImgGroup[0])) {
                            lastImgCount[0]++;
                        } else {
                            flushCollapsedImg(out, lastImgGroup, lastImgCount);
                            lastImgGroup[0] = groupKey;
                            lastImgCount[0] = 1;
                        }
                        String marker = "[img:" + shortName + "]";
                        if (includeDetails) {
                            String[] fps = getTextureFingerprints(def.textureId());
                            tokens.add(new GlyphToken(fontId, cp, "IMG", marker,
                                    def.textureId(), def.height(), def.ascent(), 0, colorHex, fps[0], fps[1]));
                        }
                    }
                    continue;
                }

                flushCollapsedImg(out, lastImgGroup, lastImgCount);
                if (cp == ' ' || cp == '\t' || cp == '\n') {
                    appendSeparator(out, " ");
                } else if (!Character.isISOControl(cp)) {
                    out.appendCodePoint(cp);
                    if (includeDetails) {
                        tokens.add(new GlyphToken(fontId, cp, "TEXT", new String(Character.toChars(cp)),
                                null, 0, 0, 0, colorHex, null, null));
                    }
                }
            }
            return Optional.empty();
        }, Style.EMPTY);

        flushCollapsedImg(out, lastImgGroup, lastImgCount);
        String decoded = out.toString().trim();
        while (decoded.endsWith("|")) {
            decoded = decoded.substring(0, decoded.length() - 1).trim();
        }
        return new DecodedHudText(raw, decoded, tokens, fonts);
    }

    public List<WidgetSlice> splitWidgets(Text text) {
        List<PositionedWidgetSlice> positioned = splitWidgetsInternal(text, 4096.0f, 1000);
        if (positioned.isEmpty()) return Collections.emptyList();
        List<WidgetSlice> out = new ArrayList<>(positioned.size());
        for (PositionedWidgetSlice pw : positioned) {
            out.add(pw.slice());
        }
        return out;
    }

    public List<PositionedWidgetSlice> splitWidgetsWithBounds(Text text) {
        return splitWidgetsInternal(text, 48.0f, 10);
    }

    private FontTable findTtfTable(Identifier fontId, int depth) {
        if (depth > 4) return null;
        FontTable table = fontTables.get(fontId);
        if (table == null) return null;
        if (table.hasTtf) return table;
        for (Identifier ref : table.references) {
            FontTable found = findTtfTable(ref, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private List<PositionedWidgetSlice> splitWidgetsInternal(Text text, float spaceSplitThreshold, int ascentSplitThreshold) {
        if (text == null) return Collections.emptyList();
        ensureLoaded();

        List<PositionedWidgetSlice> widgets = new ArrayList<>();
        final MutableText[] curText = {Text.empty()};
        final int[] curAscent = {Integer.MIN_VALUE};
        final int[] curHeight = {0};
        final Identifier[] curFont = {DEFAULT_FONT};
        final boolean[] curHasContent = {false};
        final float[] curX = {0.0f};
        final float[] minX = {Float.POSITIVE_INFINITY};
        final float[] maxX = {Float.NEGATIVE_INFINITY};
        final float[] minY = {Float.POSITIVE_INFINITY};
        final float[] maxY = {Float.NEGATIVE_INFINITY};

        text.visit((style, segment) -> {
            if (segment == null || segment.isEmpty()) return Optional.empty();
            Identifier fontId = resolveFontId(style);
            FontTable ttfTable = findTtfTable(fontId, 0);
            int[] cps = segment.codePoints().toArray();
            StringBuilder chunk = new StringBuilder();

            for (int cp : cps) {
                Float spaceAdv = findSpaceAdvance(fontId, cp, 0);
                if (spaceAdv != null) {
                    if (Math.abs(spaceAdv) >= spaceSplitThreshold && curHasContent[0]) {
                        if (!chunk.isEmpty()) {
                            curText[0].append(Text.literal(chunk.toString()).setStyle(style));
                            chunk.setLength(0);
                        }
                        flushPositionedSlice(widgets, curText[0], curAscent[0], curHeight[0], curFont[0], minX[0], maxX[0], minY[0], maxY[0]);
                        curText[0] = Text.empty();
                        curAscent[0] = Integer.MIN_VALUE;
                        curHeight[0] = 0;
                        curFont[0] = DEFAULT_FONT;
                        curHasContent[0] = false;
                        minX[0] = Float.POSITIVE_INFINITY;
                        maxX[0] = Float.NEGATIVE_INFINITY;
                        minY[0] = Float.POSITIVE_INFINITY;
                        maxY[0] = Float.NEGATIVE_INFINITY;
                    }
                    curX[0] += spaceAdv;
                    chunk.appendCodePoint(cp);
                    continue;
                }

                GlyphDef def = findGlyph(fontId, cp, 0);
                if (def != null) {
                    if (curAscent[0] != Integer.MIN_VALUE && Math.abs(def.ascent() - curAscent[0]) >= ascentSplitThreshold && curHasContent[0]) {
                        if (!chunk.isEmpty()) {
                            curText[0].append(Text.literal(chunk.toString()).setStyle(style));
                            chunk.setLength(0);
                        }
                        flushPositionedSlice(widgets, curText[0], curAscent[0], curHeight[0], curFont[0], minX[0], maxX[0], minY[0], maxY[0]);
                        curText[0] = Text.empty();
                        curAscent[0] = Integer.MIN_VALUE;
                        curHeight[0] = 0;
                        curFont[0] = DEFAULT_FONT;
                        curHasContent[0] = false;
                        minX[0] = Float.POSITIVE_INFINITY;
                        maxX[0] = Float.NEGATIVE_INFINITY;
                        minY[0] = Float.POSITIVE_INFINITY;
                        maxY[0] = Float.NEGATIVE_INFINITY;
                    }
                    if (curAscent[0] == Integer.MIN_VALUE) {
                        curAscent[0] = def.ascent();
                        curHeight[0] = def.height();
                        curFont[0] = fontId;
                    }
                    float adv = measureCharAdvance(cp, style);
                    float gTop = 7.0f - def.ascent();
                    float gBottom = gTop + Math.max(1, def.height());
                    minX[0] = Math.min(minX[0], curX[0]);
                    maxX[0] = Math.max(maxX[0], curX[0] + Math.max(1.0f, adv));
                    minY[0] = Math.min(minY[0], gTop);
                    maxY[0] = Math.max(maxY[0], gBottom);
                    curX[0] += adv;
                    curHasContent[0] = true;
                    chunk.appendCodePoint(cp);
                    continue;
                }

                if (!Character.isISOControl(cp)) {
                    float adv = measureCharAdvance(cp, style);
                    if (cp != ' ' && cp != '\t' && cp != '\n') {
                        int effAscent = ttfTable != null ? Math.round(7.0f - ttfTable.ttfShiftY) : 7;
                        int effHeight = ttfTable != null ? Math.max(9, Math.round(ttfTable.ttfSize)) : 9;
                        if (curAscent[0] != Integer.MIN_VALUE && Math.abs(effAscent - curAscent[0]) >= ascentSplitThreshold && curHasContent[0]) {
                            if (!chunk.isEmpty()) {
                                curText[0].append(Text.literal(chunk.toString()).setStyle(style));
                                chunk.setLength(0);
                            }
                            flushPositionedSlice(widgets, curText[0], curAscent[0], curHeight[0], curFont[0], minX[0], maxX[0], minY[0], maxY[0]);
                            curText[0] = Text.empty();
                            curAscent[0] = Integer.MIN_VALUE;
                            curHeight[0] = 0;
                            curFont[0] = DEFAULT_FONT;
                            curHasContent[0] = false;
                            minX[0] = Float.POSITIVE_INFINITY;
                            maxX[0] = Float.NEGATIVE_INFINITY;
                            minY[0] = Float.POSITIVE_INFINITY;
                            maxY[0] = Float.NEGATIVE_INFINITY;
                        }
                        if (curAscent[0] == Integer.MIN_VALUE) {
                            curAscent[0] = effAscent;
                            curHeight[0] = effHeight;
                            curFont[0] = fontId;
                        }
                        curHasContent[0] = true;
                        float sx = ttfTable != null ? ttfTable.ttfShiftX : 0.0f;
                        float sy = ttfTable != null ? ttfTable.ttfShiftY : 0.0f;
                        minX[0] = Math.min(minX[0], curX[0] + sx);
                        maxX[0] = Math.max(maxX[0], curX[0] + sx + Math.max(1.0f, adv));
                        minY[0] = Math.min(minY[0], sy);
                        maxY[0] = Math.max(maxY[0], sy + effHeight);
                    }
                    curX[0] += adv;
                    chunk.appendCodePoint(cp);
                }
            }

            if (!chunk.isEmpty()) {
                curText[0].append(Text.literal(chunk.toString()).setStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);

        if (curHasContent[0]) {
            flushPositionedSlice(widgets, curText[0], curAscent[0], curHeight[0], curFont[0], minX[0], maxX[0], minY[0], maxY[0]);
        }
        return widgets;
    }

    private void flushPositionedSlice(
            List<PositionedWidgetSlice> out,
            Text sliceText,
            int ascent,
            int height,
            Identifier font,
            float minX,
            float maxX,
            float minY,
            float maxY
    ) {
        DecodedHudText decoded = decodeText(sliceText, false);
        if (decoded.decoded().isEmpty()) return;
        float relX = Float.isFinite(minX) ? minX : 0.0f;
        float relY = Float.isFinite(minY) ? minY : 0.0f;
        float relW = (Float.isFinite(minX) && Float.isFinite(maxX) && maxX > minX) ? (maxX - minX) : 0.0f;
        float relH = (Float.isFinite(minY) && Float.isFinite(maxY) && maxY > minY) ? (maxY - minY) : 9.0f;
        out.add(new PositionedWidgetSlice(new WidgetSlice(sliceText, decoded, ascent, height, font), relX, relY, relW, relH));
    }

    private float measureCharAdvance(int codePoint, Style style) {
        if (mc.textRenderer == null) return 6.0f;
        String str = new String(Character.toChars(codePoint));
        return mc.textRenderer.getTextHandler().getWidth(Text.literal(str).setStyle(style));
    }

    public Text stripServerCrosshair(Text text) {
        if (text == null) return null;

        ensureLoaded();

        final boolean[] hasCrosshair = {false};
        text.visit((style, segment) -> {
            if (segment == null || segment.isEmpty()) return Optional.empty();
            Identifier fontId = resolveFontId(style);
            int[] cps = segment.codePoints().toArray();
            for (int cp : cps) {
                GlyphDef def = findGlyph(fontId, cp, 0);
                if (def != null && def.ascent() <= -240000 && def.ascent() >= -249999) {
                    hasCrosshair[0] = true;
                    return Optional.of(Boolean.TRUE);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);

        if (!hasCrosshair[0]) return text;

        MutableText out = Text.empty();
        text.visit((style, segment) -> {
            if (segment == null || segment.isEmpty()) return Optional.empty();
            Identifier fontId = resolveFontId(style);
            int[] cps = segment.codePoints().toArray();
            StringBuilder normalBuf = new StringBuilder();
            StringBuilder crossBuf = new StringBuilder();

            for (int cp : cps) {
                GlyphDef def = findGlyph(fontId, cp, 0);
                boolean isCross = def != null && def.ascent() <= -240000 && def.ascent() >= -249999;
                if (isCross) {
                    if (!normalBuf.isEmpty()) {
                        out.append(Text.literal(normalBuf.toString()).setStyle(style));
                        normalBuf.setLength(0);
                    }
                    crossBuf.appendCodePoint(cp);
                } else {
                    if (!crossBuf.isEmpty()) {
                        out.append(Text.literal(crossBuf.toString()).setStyle(style.withColor(0x000000)));
                        crossBuf.setLength(0);
                    }
                    normalBuf.appendCodePoint(cp);
                }
            }

            if (!normalBuf.isEmpty()) {
                out.append(Text.literal(normalBuf.toString()).setStyle(style));
            }

            if (!crossBuf.isEmpty()) {
                out.append(Text.literal(crossBuf.toString()).setStyle(style.withColor(0x000000)));
            }
            return Optional.empty();
        }, Style.EMPTY);

        return out;
    }

    public static Text orderedTextToText(OrderedText orderedText) {
        if (orderedText == null) return Text.empty();
        MutableText root = Text.empty();
        StringBuilder buf = new StringBuilder();
        Style[] lastStyle = {null};
        orderedText.accept((index, style, codePoint) -> {
            if (lastStyle[0] != null && !Objects.equals(lastStyle[0], style) && !buf.isEmpty()) {
                root.append(Text.literal(buf.toString()).setStyle(lastStyle[0]));
                buf.setLength(0);
            }
            lastStyle[0] = style;
            buf.appendCodePoint(codePoint);
            return true;
        });
        if (!buf.isEmpty() && lastStyle[0] != null) {
            root.append(Text.literal(buf.toString()).setStyle(lastStyle[0]));
        }
        return root;
    }

    private static void flushCollapsedImg(StringBuilder out, String[] lastGroup, int[] lastCount) {
        if (lastGroup[0] == null || lastCount[0] <= 0) return;
        if (lastCount[0] > 1) {
            out.append('[').append(lastGroup[0]).append(" x").append(lastCount[0]).append(']');
        } else if (lastGroup[0].startsWith("bar:")) {
            out.append('[').append(lastGroup[0]).append(']');
        } else {
            out.append("[img:").append(lastGroup[0]).append(']');
        }
        lastGroup[0] = null;
        lastCount[0] = 0;
    }

    public static String buildCacheKey(Text text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        text.visit((style, str) -> {
            TextColor color = style.getColor();
            sb.append(resolveFontId(style))
                    .append(':')
                    .append(color != null ? color.getRgb() : -1)
                    .append(':')
                    .append(str)
                    .append('|');
            return Optional.empty();
        }, Style.EMPTY);
        return sb.toString();
    }

    private static Identifier resolveFontId(Style style) {
        if (style != null && style.getFont() instanceof StyleSpriteSource.Font font) {
            return font.id();
        }
        return DEFAULT_FONT;
    }

    private static void appendSeparator(StringBuilder out, String sep) {
        if (out.isEmpty()) return;
        int len = out.length();
        if (" | ".equals(sep)) {
            if (len >= 3 && out.substring(len - 3).equals(" | ")) return;
            if (out.charAt(len - 1) == ' ') {
                out.setLength(len - 1);
            }
            if (!out.isEmpty()) {
                out.append(" | ");
            }
        } else {
            char last = out.charAt(len - 1);
            if (last != ' ' && last != '|') {
                out.append(' ');
            }
        }
    }

    private static String shortenTextureName(Identifier texId) {
        if (texId == null) return "unknown";
        String path = texId.getPath();
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        if (name.endsWith(".png")) {
            name = name.substring(0, name.length() - 4);
        }
        if (name.length() > 16 && name.matches("[0-9a-f]+")) {
            return name.substring(0, 8);
        }
        return name;
    }

    private String[] getTextureFingerprints(Identifier texId) {
        if (texId == null || mc.getResourceManager() == null) {
            return new String[]{"unknown", "unknown"};
        }
        return fingerprintCache.computeIfAbsent(texId, id -> {
            try {
                var res = mc.getResourceManager().getResource(id);
                if (res.isEmpty()) return new String[]{"missing", "missing"};
                try (InputStream is = res.get().getInputStream();
                     NativeImage img = NativeImage.read(is)) {
                    return new String[]{
                            ImageFingerprint.getFingerprint(img),
                            ImageFingerprint.getShapeFingerprint(img)
                    };
                }
            } catch (Exception e) {
                return new String[]{"error", "error"};
            }
        });
    }
}
