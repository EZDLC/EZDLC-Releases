package ezdlc.util.render.font;

import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class FontRenderer {

    private static final Logger LOGGER = LoggerFactory.getLogger("ezdlc/FontRenderer");

    private final FontPipeline pipeline;
    private final Map<String, FontAtlas> fonts;
    private final AtomicBoolean initialized = new AtomicBoolean(false);

    public FontRenderer() {
        this.pipeline = new FontPipeline();
        this.fonts = new HashMap<>();
    }

    public void loadFont(String name, String path) {
        Identifier jsonId = Identifier.of("ezdlc", "fonts/" + path + ".json");
        Identifier textureId = Identifier.of("ezdlc", "fonts/" + path + ".png");
        Identifier ttfId = switch (name) {
            case "inter_regular", "regularnew" -> Identifier.of("ezdlc", "fonts/ttf/inter_regular.ttf");
            case "inter", "inter_medium" -> Identifier.of("ezdlc", "fonts/ttf/inter_medium.ttf");
            case "inter_semibold" -> Identifier.of("ezdlc", "fonts/ttf/inter_semibold.ttf");
            case "inter_bold", "bold" -> Identifier.of("ezdlc", "fonts/ttf/inter_bold.ttf");
            default -> null;
        };
        FontAtlas atlas = new FontAtlas(jsonId, textureId, ttfId);
        fonts.put(name, atlas);
        LOGGER.info("Registered font: {} -> {}", name, path);
    }

    public void loadAllFonts(Map<String, String> registry) {
        for (Map.Entry<String, String> entry : registry.entrySet()) {
            loadFont(entry.getKey(), entry.getValue());
        }
    }

    public void initialize() {
        if (!initialized.compareAndSet(false, true)) return;
        LOGGER.info("Initializing {} fonts asynchronously...", fonts.size());
        long startTime = System.currentTimeMillis();
        int threads = Math.min(4, Math.max(2, Runtime.getRuntime().availableProcessors() / 2));
        AtomicInteger threadIndex = new AtomicInteger(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "ezdlc-font-loader-" + threadIndex.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
        List<CompletableFuture<Void>> tasks = new ArrayList<>(fonts.size());
        for (FontAtlas atlas : fonts.values()) {
            tasks.add(CompletableFuture.runAsync(atlas::forceLoad, executor));
        }
        CompletableFuture.allOf(tasks.toArray(new CompletableFuture[0])).whenComplete((v, err) -> {
            FontAtlas.clearTtfCache();
            executor.shutdown();
            LOGGER.info("All fonts initialized asynchronously in {}ms", System.currentTimeMillis() - startTime);
        });
    }

    public boolean isInitialized() {
        return initialized.get();
    }

    public FontAtlas getFont(String name) {
        return fonts.get(name);
    }

    public void drawText(String fontName, String text, float x, float y, float size, int color) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, 0, 0, 0);
    }

    public void drawTextUnsnapped(String fontName, String text, float x, float y, float size, int color) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawTextUnsnapped(atlas, text, x, y, size, color);
    }

    public float snapCoord(String fontName, float coord, float size) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return coord;
        return pipeline.snapCoord(atlas, coord, size);
    }

    public void drawText(String fontName, String text, float x, float y, float size, int color, float rotation) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, 0, 0, rotation);
    }

    public void drawTextWithOutline(String fontName, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, outlineWidth, outlineColor, 0);
    }

    public void drawTextWithOutline(String fontName, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor, float rotation) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, outlineWidth, outlineColor, rotation);
    }

    public void drawCenteredText(String fontName, String text, float x, float y, float size, int color) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        float width = pipeline.getTextWidth(atlas, text, size);
        pipeline.drawText(atlas, text, x - width / 2, y, size, color, 0, 0, 0);
    }

    public void drawCenteredText(String fontName, String text, float x, float y, float size, int color, float rotation) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        float width = pipeline.getTextWidth(atlas, text, size);
        float height = pipeline.getTextHeight(atlas, text, size);
        float centerX = x;
        float centerY = y + height / 2;
        pipeline.drawTextRotatedAroundPoint(atlas, text, x - width / 2, y, size, color, 0, 0, rotation, centerX, centerY);
    }

    public float getTextWidth(String fontName, String text, float size) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return 0;
        return pipeline.getTextWidth(atlas, text, size);
    }

    public void drawTextRaw(String fontName, String text, float x, float y, float size, int color) {
        drawText(fontName, text, x, y, size, color);
    }

    public void drawTextRaw(String fontName, String text, float x, float y, float size, int color, float rotation) {
        drawText(fontName, text, x, y, size, color, rotation);
    }

    public void drawCenteredTextRaw(String fontName, String text, float x, float y, float size, int color) {
        drawCenteredText(fontName, text, x, y, size, color);
    }

    public float getTextWidthRaw(String fontName, String text, float size) {
        return getTextWidth(fontName, text, size);
    }

    public float getLineHeight(String fontName, float size) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return size;
        return pipeline.getLineHeight(atlas, size);
    }

    public void close() {
        pipeline.close();
        for (FontAtlas atlas : fonts.values()) {
            atlas.close();
        }
        fonts.clear();
        FontAtlas.clearTtfCache();
        initialized.set(false);
    }
}