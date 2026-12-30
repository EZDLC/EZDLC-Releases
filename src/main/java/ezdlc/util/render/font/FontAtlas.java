package ezdlc.util.render.font;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class FontAtlas {

    private static final Logger LOGGER = LoggerFactory.getLogger("ezdlc/Font");
    private static final float MAX_BITMAP_LOGICAL_SIZE = 32.0f;
    private static final int MAX_BITMAP_VARIANTS = 48;
    private static final int GLYPH_LOAD_FLAGS = FreeType.FT_LOAD_RENDER | FreeType.FT_LOAD_NO_BITMAP | FreeType.FT_FT_LOAD_TARGET_LIGHT;
    private static final long FT_FACE_FLAG_KERNING = 0x40L;
    private static final int[] PREBAKE_EXTRA_CHARS = {
            '•', '—', '–', '…', '×', '✓', '▲', '▼', '◀', '▶',
            '₽', '°', '€', '→', '←', '↑', '↓', '★', '№', '©', '™'
    };

    private static final Object FT_LOCK = new Object();
    private static final Map<Identifier, byte[]> TTF_BYTES_CACHE = new ConcurrentHashMap<>();
    private static long ftLibrary = 0L;
    private static boolean ftInitFailed = false;
    private static int bitmapCounter = 0;

    private final Identifier jsonId;
    private final Identifier textureId;
    private final Identifier ttfId;
    private final Map<Integer, Glyph> glyphs;
    private final Set<Integer> missingGlyphs;
    private final Map<Integer, FontAtlas> bitmapVariants;

    private ByteBuffer ttfBuffer;
    private FT_Face ftFace;
    private boolean hasKerning = false;

    private boolean bitmapMode = false;
    private int bitmapPixelSize = 0;
    private float bitmapAscenderPx = 0.0f;
    private int texSize = 512;
    private int packX = 1;
    private int packY = 1;
    private int rowHeight = 0;
    private NativeImage dynamicImage;
    private NativeImageBackedTexture dynamicTexture;
    private boolean textureRegistered = false;
    private boolean textureDirty = false;
    private FontAtlas parentTtfAtlas;

    private float atlasWidth = 512;
    private float atlasHeight = 512;
    private float fontSize = 32;
    private float lineHeight = 40;
    private float distanceRange = 4;
    private float ascender = 0.95f;
    private boolean yOriginBottom = false;
    private final AtomicBoolean loaded = new AtomicBoolean(false);

    public FontAtlas(Identifier jsonId, Identifier textureId) {
        this(jsonId, textureId, null);
    }

    public FontAtlas(Identifier jsonId, Identifier textureId, Identifier ttfId) {
        this.jsonId = jsonId;
        this.textureId = textureId;
        this.ttfId = ttfId;
        this.glyphs = new HashMap<>();
        this.missingGlyphs = new HashSet<>();
        this.bitmapVariants = new LinkedHashMap<>(16, 0.75f, true);
    }

    private FontAtlas(Identifier dynamicTexId, int pixelSize, FontAtlas parent) {
        this.jsonId = dynamicTexId;
        this.textureId = dynamicTexId;
        this.ttfId = null;
        this.parentTtfAtlas = parent;
        this.glyphs = new HashMap<>();
        this.missingGlyphs = new HashSet<>();
        this.bitmapVariants = null;
        this.bitmapMode = true;
        this.bitmapPixelSize = pixelSize;
        this.distanceRange = 0.0f;
        this.fontSize = (float) pixelSize;
        initFreeTypeBitmapAtlas(pixelSize);
        this.loaded.set(true);
    }

    private static long getFreeTypeLibrary() {
        synchronized (FT_LOCK) {
            if (ftLibrary != 0L || ftInitFailed) {
                return ftLibrary;
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer pLib = stack.mallocPointer(1);
                int err = FreeType.FT_Init_FreeType(pLib);
                if (err == 0) {
                    ftLibrary = pLib.get(0);
                } else {
                    ftInitFailed = true;
                    LOGGER.error("Failed to initialize FreeType library: {}", err);
                }
            } catch (Throwable t) {
                ftInitFailed = true;
                LOGGER.error("FreeType initialization failed", t);
            }
            return ftLibrary;
        }
    }

    public void forceLoad() {
        if (loaded.get()) return;
        synchronized (this) {
            if (loaded.get()) return;
            doLoad();
        }
    }

    public void ensureLoaded() {
        if (loaded.get()) return;
        synchronized (this) {
            if (loaded.get()) return;
            doLoad();
        }
    }

    private void doLoad() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            Optional<Resource> resourceOpt = mc.getResourceManager().getResource(jsonId);

            if (resourceOpt.isPresent()) {
                try (InputStream is = resourceOpt.get().getInputStream();
                     InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    parseJson(root);
                }
            } else {
                LOGGER.warn("Font JSON not found: {}", jsonId);
            }

            if (ttfId != null) {
                loadTtfFace(mc);
            }

            loaded.set(true);
        } catch (Exception e) {
            LOGGER.error("Failed to load font: {}", jsonId, e);
            loaded.set(true);
        }
    }

    public static void clearTtfCache() {
        TTF_BYTES_CACHE.clear();
    }

    private byte[] getOrReadTtfBytes(MinecraftClient mc) throws Exception {
        byte[] cached = TTF_BYTES_CACHE.get(ttfId);
        if (cached != null) {
            return cached;
        }
        Optional<Resource> ttfOpt = mc.getResourceManager().getResource(ttfId);
        if (ttfOpt.isEmpty()) {
            return null;
        }
        try (InputStream ttfStream = ttfOpt.get().getInputStream()) {
            byte[] bytes = ttfStream.readAllBytes();
            TTF_BYTES_CACHE.putIfAbsent(ttfId, bytes);
            return bytes;
        }
    }

    private void loadTtfFace(MinecraftClient mc) {
        long lib = getFreeTypeLibrary();
        if (lib == 0L) return;

        try {
            byte[] bytes = getOrReadTtfBytes(mc);
            if (bytes == null) return;
            ByteBuffer direct = MemoryUtil.memAlloc(bytes.length);
            direct.put(bytes);
            direct.flip();

            synchronized (FT_LOCK) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer pFace = stack.mallocPointer(1);
                    int err = FreeType.FT_New_Memory_Face(lib, direct, 0L, pFace);
                    if (err == 0) {
                        this.ttfBuffer = direct;
                        this.ftFace = FT_Face.create(pFace.get(0));
                        this.hasKerning = (this.ftFace.face_flags() & FT_FACE_FLAG_KERNING) != 0L;
                    } else {
                        MemoryUtil.memFree(direct);
                        LOGGER.error("FT_New_Memory_Face failed for {}: {}", ttfId, err);
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to read TTF resource: {}", ttfId, e);
        }
    }

    public boolean isBitmap() {
        return bitmapMode;
    }

    public FontAtlas getBitmapVariant(float size, float guiScale) {
        ensureLoaded();
        if (bitmapMode || ftFace == null || size <= 0.0f || size > MAX_BITMAP_LOGICAL_SIZE) {
            return this;
        }
        int pixelSize = Math.max(4, Math.round(size * guiScale));
        FontAtlas evicted = null;
        FontAtlas result;

        synchronized (bitmapVariants) {
            FontAtlas existing = bitmapVariants.get(pixelSize);
            if (existing != null) {
                return existing;
            }
            try {
                Identifier texId = Identifier.of("ezdlc", "bitmap_font/" + (++bitmapCounter) + "_" + pixelSize);
                FontAtlas variant = new FontAtlas(texId, pixelSize, this);
                bitmapVariants.put(pixelSize, variant);

                if (bitmapVariants.size() > MAX_BITMAP_VARIANTS) {
                    var it = bitmapVariants.entrySet().iterator();
                    if (it.hasNext()) {
                        evicted = it.next().getValue();
                        it.remove();
                    }
                }
                result = variant;
            } catch (Exception e) {
                LOGGER.error("Failed to create FreeType bitmap font variant {}px", pixelSize, e);
                return this;
            }
        }

        if (evicted != null) {
            evicted.close();
        }
        return result;
    }

    private void initFreeTypeBitmapAtlas(int pixelSize) {
        this.texSize = pixelSize >= 24 ? 1024 : 512;
        this.atlasWidth = texSize;
        this.atlasHeight = texSize;
        this.dynamicImage = new NativeImage(texSize, texSize, false);

        synchronized (FT_LOCK) {
            FT_Face face = parentTtfAtlas.ftFace;
            if (face == null) return;

            FreeType.FT_Set_Pixel_Sizes(face, 0, pixelSize);
            this.bitmapAscenderPx = Math.round(face.size().metrics().ascender() / 64.0f);
            float ftLineHeight = Math.round(face.size().metrics().height() / 64.0f);
            this.lineHeight = ftLineHeight > 0.0f ? ftLineHeight : Math.round(1.21f * pixelSize);

            for (int cp = 32; cp <= 126; cp++) {
                bakeGlyphLocked(face, cp);
            }
            for (int cp = 0x0400; cp <= 0x04FF; cp++) {
                bakeGlyphLocked(face, cp);
            }
            for (int cp : PREBAKE_EXTRA_CHARS) {
                bakeGlyphLocked(face, cp);
            }
        }

        this.textureDirty = true;
        if (RenderSystem.isOnRenderThread()) {
            ensureUploaded(MinecraftClient.getInstance());
        }
    }

    private Glyph bakeGlyphLocked(FT_Face face, int codePoint) {
        if (dynamicImage == null || face == null) return null;

        int glyphIndex = FreeType.FT_Get_Char_Index(face, codePoint);
        if (glyphIndex == 0) {
            missingGlyphs.add(codePoint);
            return null;
        }

        if (FreeType.FT_Load_Glyph(face, glyphIndex, GLYPH_LOAD_FLAGS) != 0) {
            missingGlyphs.add(codePoint);
            return null;
        }

        FT_GlyphSlot slot = face.glyph();
        float advance = slot.advance().x() / 64.0f;
        FT_Bitmap bmp = slot.bitmap();
        int gw = bmp.width();
        int gh = bmp.rows();
        int pitch = bmp.pitch();

        if (gw <= 0 || gh <= 0) {
            Glyph empty = new Glyph(codePoint, 0, 0, 0, 0, 0, 0, advance, texSize, texSize);
            glyphs.put(codePoint, empty);
            return empty;
        }

        if (packX + gw + 1 >= texSize) {
            packX = 1;
            packY += rowHeight + 1;
            rowHeight = 0;
        }
        if (packY + gh + 1 >= texSize) {
            if (!growAtlasLocked()) {
                missingGlyphs.add(codePoint);
                return null;
            }
        }

        int absPitch = Math.abs(pitch);
        ByteBuffer buffer = bmp.buffer(absPitch * gh);
        if (buffer == null) {
            missingGlyphs.add(codePoint);
            return null;
        }

        byte pixelMode = bmp.pixel_mode();
        for (int py = 0; py < gh; py++) {
            int srcRow = pitch >= 0 ? py : (gh - 1 - py);
            int rowOffset = srcRow * absPitch;
            for (int px = 0; px < gw; px++) {
                int alpha;
                if (pixelMode == 1) {
                    int b = buffer.get(rowOffset + (px >> 3)) & 0xFF;
                    alpha = ((b >> (7 - (px & 7))) & 1) != 0 ? 255 : 0;
                } else {
                    alpha = buffer.get(rowOffset + px) & 0xFF;
                }
                int argb = alpha > 0 ? ((alpha << 24) | 0x00FFFFFF) : 0;
                dynamicImage.setColorArgb(packX + px, packY + py, argb);
            }
        }

        float xOffset = slot.bitmap_left();
        float yOffset = bitmapAscenderPx - slot.bitmap_top();
        Glyph glyph = new Glyph(codePoint, packX, packY, gw, gh, xOffset, yOffset, advance, texSize, texSize);
        glyphs.put(codePoint, glyph);

        packX += gw + 1;
        if (gh > rowHeight) {
            rowHeight = gh;
        }
        textureDirty = true;
        return glyph;
    }

    private boolean growAtlasLocked() {
        if (texSize >= 2048 || dynamicImage == null) {
            return false;
        }
        int newSize = texSize * 2;
        NativeImage grown = new NativeImage(newSize, newSize, false);
        for (int py = 0; py < texSize; py++) {
            for (int px = 0; px < texSize; px++) {
                grown.setColorArgb(px, py, dynamicImage.getColorArgb(px, py));
            }
        }
        dynamicImage.close();
        dynamicImage = grown;
        texSize = newSize;
        atlasWidth = newSize;
        atlasHeight = newSize;

        Map<Integer, Glyph> rescaled = new HashMap<>(glyphs.size());
        for (Map.Entry<Integer, Glyph> entry : glyphs.entrySet()) {
            Glyph old = entry.getValue();
            rescaled.put(entry.getKey(), new Glyph(
                    old.id, old.x, old.y, old.width, old.height,
                    old.xOffset, old.yOffset, old.xAdvance, newSize, newSize));
        }
        glyphs.clear();
        glyphs.putAll(rescaled);
        textureDirty = true;
        return true;
    }

    public void ensureUploaded(MinecraftClient client) {
        if (!bitmapMode || dynamicImage == null || client == null || client.getTextureManager() == null) {
            return;
        }
        if (!textureDirty && textureRegistered && dynamicTexture != null && dynamicTexture.getImage() == dynamicImage) {
            return;
        }
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        if (!textureRegistered || dynamicTexture == null) {
            dynamicTexture = new NativeImageBackedTexture(() -> textureId.toString(), dynamicImage);
            client.getTextureManager().registerTexture(textureId, dynamicTexture);
            textureRegistered = true;
            textureDirty = false;
        } else if (dynamicTexture.getImage() != dynamicImage) {
            dynamicTexture.setImage(dynamicImage);
            dynamicTexture.upload();
            textureDirty = false;
        } else {
            dynamicTexture.upload();
            textureDirty = false;
        }
    }

    public Glyph getGlyph(int codePoint) {
        Glyph existing = glyphs.get(codePoint);
        if (existing != null) {
            return existing;
        }
        if (!bitmapMode || parentTtfAtlas == null || missingGlyphs.contains(codePoint)) {
            return null;
        }
        synchronized (FT_LOCK) {
            existing = glyphs.get(codePoint);
            if (existing != null) {
                return existing;
            }
            if (missingGlyphs.contains(codePoint) || parentTtfAtlas.ftFace == null) {
                return null;
            }
            FreeType.FT_Set_Pixel_Sizes(parentTtfAtlas.ftFace, 0, bitmapPixelSize);
            return bakeGlyphLocked(parentTtfAtlas.ftFace, codePoint);
        }
    }

    public float getKerning(int prevCodePoint, int codePoint) {
        if (!bitmapMode || parentTtfAtlas == null || !parentTtfAtlas.hasKerning) {
            return 0.0f;
        }
        synchronized (FT_LOCK) {
            FT_Face face = parentTtfAtlas.ftFace;
            if (face == null) return 0.0f;
            int prevIdx = FreeType.FT_Get_Char_Index(face, prevCodePoint);
            int currIdx = FreeType.FT_Get_Char_Index(face, codePoint);
            if (prevIdx == 0 || currIdx == 0) return 0.0f;
            FreeType.FT_Set_Pixel_Sizes(face, 0, bitmapPixelSize);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                FT_Vector kern = FT_Vector.malloc(stack);
                if (FreeType.FT_Get_Kerning(face, prevIdx, currIdx, FreeType.FT_KERNING_DEFAULT, kern) == 0) {
                    return Math.round(kern.x() / 64.0f);
                }
            }
            return 0.0f;
        }
    }

    private void parseJson(JsonObject root) {
        float emSize = 1.0f;

        if (root.has("atlas")) {
            JsonObject atlas = root.getAsJsonObject("atlas");
            atlasWidth = getFloat(atlas, "width", 512);
            atlasHeight = getFloat(atlas, "height", 512);
            fontSize = getFloat(atlas, "size", 32);
            distanceRange = getFloat(atlas, "distanceRange", 4);

            if (atlas.has("yOrigin")) {
                String origin = atlas.get("yOrigin").getAsString();
                yOriginBottom = origin.equalsIgnoreCase("bottom");
            }
        }

        if (root.has("metrics")) {
            JsonObject metrics = root.getAsJsonObject("metrics");
            emSize = getFloat(metrics, "emSize", 1.0f);
            if (emSize <= 0.0f) emSize = 1.0f;
            ascender = getFloat(metrics, "ascender", 0.95f) / emSize;
            float normalizedLineHeight = getFloat(metrics, "lineHeight", 1.2f) / emSize;
            lineHeight = normalizedLineHeight * fontSize;
        }

        if (root.has("glyphs")) {
            JsonArray glyphsArray = root.getAsJsonArray("glyphs");
            for (JsonElement elem : glyphsArray) {
                JsonObject g = elem.getAsJsonObject();
                parseMsdfGlyph(g, emSize);
            }
        }
    }

    private void parseMsdfGlyph(JsonObject g, float emSize) {
        int unicode = -1;

        if (g.has("unicode")) {
            unicode = g.get("unicode").getAsInt();
        } else if (g.has("char")) {
            String charStr = g.get("char").getAsString();
            if (!charStr.isEmpty()) {
                unicode = charStr.codePointAt(0);
            }
        } else if (g.has("id")) {
            unicode = g.get("id").getAsInt();
        }

        if (unicode < 0) return;

        float emScale = fontSize / emSize;
        float advance = getFloat(g, "advance", 0) * emScale;
        if (advance == 0) {
            advance = getFloat(g, "xadvance", 0);
        }

        float x = 0, y = 0, w = 0, h = 0;
        float xOffset = 0, yOffset = 0;

        if (g.has("atlasBounds")) {
            JsonObject bounds = g.getAsJsonObject("atlasBounds");
            float left = getFloat(bounds, "left", 0);
            float bottom = getFloat(bounds, "bottom", 0);
            float right = getFloat(bounds, "right", 0);
            float top = getFloat(bounds, "top", 0);

            x = left;
            w = right - left;
            h = top - bottom;

            if (yOriginBottom) {
                y = atlasHeight - top;
            } else {
                y = bottom;
            }
        } else if (g.has("x") && g.has("y") && g.has("width") && g.has("height")) {
            x = getFloat(g, "x", 0);
            y = getFloat(g, "y", 0);
            w = getFloat(g, "width", 0);
            h = getFloat(g, "height", 0);
        }

        if (g.has("planeBounds")) {
            JsonObject plane = g.getAsJsonObject("planeBounds");
            float pLeft = getFloat(plane, "left", 0) / emSize;
            float pTop = getFloat(plane, "top", 0) / emSize;

            xOffset = pLeft * fontSize;
            yOffset = (ascender - pTop) * fontSize;
        } else if (g.has("xoffset") && g.has("yoffset")) {
            xOffset = getFloat(g, "xoffset", 0);
            yOffset = getFloat(g, "yoffset", 0);
        }

        glyphs.put(unicode, new Glyph(unicode, x, y, w, h, xOffset, yOffset, advance, atlasWidth, atlasHeight));
    }

    private float getFloat(JsonObject obj, String key, float def) {
        return obj.has(key) ? obj.get(key).getAsFloat() : def;
    }

    public boolean hasGlyph(int codePoint) {
        return getGlyph(codePoint) != null;
    }

    public Identifier getTextureId() {
        return textureId;
    }

    public float getFontSize() {
        return fontSize;
    }

    public float getLineHeight() {
        return lineHeight;
    }

    public float getAtlasWidth() {
        return atlasWidth;
    }

    public float getAtlasHeight() {
        return atlasHeight;
    }

    public float getDistanceRange() {
        return distanceRange;
    }

    public boolean isLoaded() {
        return loaded.get();
    }

    public int getGlyphCount() {
        return glyphs.size();
    }

    public void close() {
        if (bitmapVariants != null) {
            synchronized (bitmapVariants) {
                for (FontAtlas variant : bitmapVariants.values()) {
                    variant.close();
                }
                bitmapVariants.clear();
            }
        }

        if (bitmapMode) {
            Runnable cleanupTex = () -> {
                if (textureRegistered) {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc != null && mc.getTextureManager() != null) {
                        mc.getTextureManager().destroyTexture(textureId);
                    }
                    textureRegistered = false;
                }
                if (dynamicTexture != null) {
                    dynamicTexture.close();
                    dynamicTexture = null;
                } else if (dynamicImage != null) {
                    dynamicImage.close();
                }
                dynamicImage = null;
            };
            if (RenderSystem.isOnRenderThread()) {
                cleanupTex.run();
            } else {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null) {
                    mc.execute(cleanupTex);
                }
            }
        }

        synchronized (FT_LOCK) {
            if (ftFace != null) {
                FreeType.FT_Done_Face(ftFace);
                ftFace = null;
            }
            if (ttfBuffer != null) {
                MemoryUtil.memFree(ttfBuffer);
                ttfBuffer = null;
            }
        }
    }
}
