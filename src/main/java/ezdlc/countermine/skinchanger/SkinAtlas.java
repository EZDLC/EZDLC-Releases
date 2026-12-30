package ezdlc.countermine.skinchanger;

import com.mojang.blaze3d.textures.GpuTexture;
import ezdlc.mixin.AbstractTextureAccessor;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.texture.SpriteLoader;
import net.minecraft.util.Identifier;

import java.util.concurrent.CompletableFuture;

public final class SkinAtlas {
    public static final Identifier ATLAS_ID = Identifier.of("ezdlc", "skins");
    public static final Identifier ATLAS_TEXTURE = Identifier.of("ezdlc", "textures/atlas/skins.png-atlas");

    private static volatile CompletableFuture<SpriteLoader.StitchResult> stitchFuture;
    private static volatile SpriteLoader.StitchResult cachedStitchResult;
    private static volatile RenderLayer renderLayer;

    private SkinAtlas() {
    }

    public static boolean isSkinTexture(Identifier id) {
        return id != null && "ezdlc".equals(id.getNamespace()) && id.getPath().startsWith("skins/");
    }

    public static void setStitchFuture(CompletableFuture<SpriteLoader.StitchResult> future) {
        stitchFuture = future;
    }

    public static SpriteLoader.StitchResult getStitchResult() {
        CompletableFuture<SpriteLoader.StitchResult> future = stitchFuture;
        return future != null ? future.join() : cachedStitchResult;
    }

    public static SpriteLoader.StitchResult getCachedStitchResult() {
        return cachedStitchResult;
    }

    public static boolean hasCachedResult() {
        SpriteLoader.StitchResult cached = cachedStitchResult;
        return cached != null && !cached.sprites().isEmpty();
    }

    public static void cacheStitchResult(SpriteLoader.StitchResult result) {
        if (result != null && !result.sprites().isEmpty()) {
            cachedStitchResult = result;
        }
    }

    public static boolean isAtlasAlive(SpriteAtlasTexture atlas) {
        if (atlas == null || !hasCachedResult()) {
            return false;
        }
        GpuTexture texture = ((AbstractTextureAccessor) atlas).getRawGlTexture();
        return texture != null && !texture.isClosed();
    }

    public static boolean canReuseCached(SpriteAtlasTexture atlas) {
        return isAtlasAlive(atlas);
    }

    public static RenderLayer getRenderLayer() {
        RenderLayer layer = renderLayer;
        if (layer == null) {
            layer = RenderLayers.itemEntityTranslucentCull(ATLAS_TEXTURE);
            renderLayer = layer;
        }
        return layer;
    }
}
