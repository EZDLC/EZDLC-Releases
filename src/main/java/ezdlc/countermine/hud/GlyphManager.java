package ezdlc.countermine.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.IMinecraft;
import ezdlc.countermine.server.ServerManager;
import ezdlc.countermine.server.impl.CherryPizzaServer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

public class GlyphManager implements IMinecraft {
    private final ServerManager serverManager;
    private final Map<String, String> fingerprintCache = new ConcurrentHashMap<>();
    private final Map<String, String> shapeFingerprintCache = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<String>> loadingFutures = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GlyphLoader");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean fontLoaded = false;
    private volatile Map<String, Identifier> pathCache = null;
    private volatile boolean fontLoading = false;

    public GlyphManager(ServerManager serverManager) {
        this.serverManager = serverManager;
    }

    public void preload() {
        if (fontLoaded || fontLoading) return;
        fontLoading = true;
        executor.submit(this::loadFont);
    }

    private void loadFont() {
        try {
            Identifier fontId = serverManager.getActiveServer().getFontIdentifier();
            if (fontId == null) {
                fontLoading = false;
                return;
            }

            var resource = mc.getResourceManager().getResource(fontId);
            if (resource.isEmpty()) {
                fontLoading = false;
                return;
            }

            String json;
            try (var reader = resource.get().getReader()) {
                json = reader.lines().collect(Collectors.joining());
            }

            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray providers = root.getAsJsonArray("providers");

            Map<String, Identifier> paths = new HashMap<>();
            for (JsonElement prov : providers) {
                JsonObject provider = prov.getAsJsonObject();
                if (!"bitmap".equals(provider.get("type").getAsString())) continue;

                String character = provider.getAsJsonArray("chars").get(0).getAsString();
                String file = provider.get("file").getAsString();
                paths.put(character, parseBitmapPath(file));
            }

            pathCache = paths;
            fontLoaded = true;
            fontLoading = false;

        } catch (Exception e) {
            e.printStackTrace();
            fontLoading = false;
        }
    }

    public String getFingerprint(String character) {
        String cached = fingerprintCache.get(character);
        if (cached != null) return cached;

        if (!fontLoaded) {
            if (!fontLoading) preload();
            return loadSync(character, false);
        }

        CompletableFuture<String> future = loadingFutures.get(character);
        if (future != null) {
            if (future.isDone()) {
                try {
                    String fp = future.get();
                    fingerprintCache.put(character, fp);
                    loadingFutures.remove(character);
                    return fp;
                } catch (Exception ignored) {}
            }
            return null;
        }

        Identifier pngId = pathCache != null ? pathCache.get(character) : null;
        if (pngId != null) {
            CompletableFuture<String> newFuture = CompletableFuture.supplyAsync(() -> loadFingerprint(pngId), executor);
            loadingFutures.put(character, newFuture);
        } else {
            fingerprintCache.put(character, "unknown");
        }

        return null;
    }

    public String getShapeFingerprint(String character) {
        String cached = shapeFingerprintCache.get(character);
        if (cached != null) return cached;

        if (!fontLoaded) {
            if (!fontLoading) preload();
            return loadSync(character, true);
        }

        Identifier pngId = pathCache != null ? pathCache.get(character) : null;
        if (pngId == null) {
            shapeFingerprintCache.put(character, "unknown");
            return "unknown";
        }

        String fp = loadShapeFingerprint(pngId);
        shapeFingerprintCache.put(character, fp);
        return fp;
    }

    private String loadSync(String character, boolean shape) {
        if (pathCache == null) return null;

        Identifier pngId = pathCache.get(character);
        if (pngId == null) {
            fingerprintCache.put(character, "unknown");
            shapeFingerprintCache.put(character, "unknown");
            return "unknown";
        }

        String fp = shape ? loadShapeFingerprint(pngId) : loadFingerprint(pngId);
        (shape ? shapeFingerprintCache : fingerprintCache).put(character, fp);
        return fp;
    }

    private String loadFingerprint(Identifier pngId) {
        try {
            var resource = mc.getResourceManager().getResource(pngId);
            if (resource.isEmpty()) return "unknown";

            try (InputStream stream = resource.get().getInputStream();
                 NativeImage image = NativeImage.read(stream)) {

                String fp = ezdlc.util.image.ImageFingerprint.getFingerprint(image);
                return "null".equals(fp) ? "unknown" : fp;
            }
        } catch (Exception e) {
            return "unknown";
        }
    }

    private String loadShapeFingerprint(Identifier pngId) {
        try {
            var resource = mc.getResourceManager().getResource(pngId);
            if (resource.isEmpty()) return "unknown";

            try (InputStream stream = resource.get().getInputStream();
                 NativeImage image = NativeImage.read(stream)) {

                String fp = ezdlc.util.image.ImageFingerprint.getShapeFingerprint(image);
                return "null".equals(fp) ? "unknown" : fp;
            }
        } catch (Exception e) {
            return "unknown";
        }
    }

    public void clear() {
        fingerprintCache.clear();
        shapeFingerprintCache.clear();
        loadingFutures.clear();
        fontLoaded = false;
        fontLoading = false;
        pathCache = null;
    }

    private Identifier parseBitmapPath(String file) {
        return serverManager.getActiveServer().parseBitmapPath(file);
    }
}