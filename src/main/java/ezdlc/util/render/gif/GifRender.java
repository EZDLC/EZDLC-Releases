package ezdlc.util.render.gif;

import net.minecraft.util.Identifier;
import ezdlc.util.render.Render2D;

import java.util.ArrayList;
import java.util.List;

public class GifRender {

    private static final List<Identifier> avatarFrames = new ArrayList<>();
    private static final List<Identifier> backgroundFrames = new ArrayList<>();

    private static long lastAvatarTime = 0;
    private static long lastBackgroundTime = 0;

    private static int avatarFrameIndex = 0;
    private static int backgroundFrameIndex = 0;

    private static final long AVATAR_DELAY = 33;
    private static final long BACKGROUND_DELAY = 50;

    private static boolean initialized = false;

    private static Identifier discordAvatarOverride = null;

    public static void init() {
        if (initialized) return;

        avatarFrames.clear();
        backgroundFrames.clear();

        for (int i = 1; i <= 100; i++) {
            String frameName = String.format("image%03d", i);
            Identifier id = Identifier.of("ezdlc", "images/gifs/avatar/" + frameName + ".png");
            avatarFrames.add(id);
        }

        for (int i = 0; i <= 16; i++) {
            String frameName = String.format("frame_%02d_delay-0.05s", i);
            Identifier id = Identifier.of("ezdlc", "images/gifs/back/" + frameName + ".png");
            backgroundFrames.add(id);
        }

        lastAvatarTime = System.currentTimeMillis();
        lastBackgroundTime = System.currentTimeMillis();

        initialized = true;
    }

    public static void tick() {
        if (!initialized) return;

        long currentTime = System.currentTimeMillis();

        if (!avatarFrames.isEmpty() && currentTime - lastAvatarTime >= AVATAR_DELAY) {
            avatarFrameIndex = (avatarFrameIndex + 1) % avatarFrames.size();
            lastAvatarTime = currentTime;
        }

        if (!backgroundFrames.isEmpty() && currentTime - lastBackgroundTime >= BACKGROUND_DELAY) {
            backgroundFrameIndex = (backgroundFrameIndex + 1) % backgroundFrames.size();
            lastBackgroundTime = currentTime;
        }
    }

    public static void setDiscordAvatar(Identifier id) {
        discordAvatarOverride = id;
    }

    public static void clearDiscordAvatar() {
        discordAvatarOverride = null;
    }

    public static void drawAvatar(float x, float y, float width, float height, int color) {
        if (!initialized) init();
        if (discordAvatarOverride != null) {
            Render2D.texture(discordAvatarOverride, x, y, width, height, 1, 15, color);
            return;
        }
        if (avatarFrames.isEmpty()) return;

        Identifier frame = avatarFrames.get(avatarFrameIndex);
        Render2D.texture(frame, x, y, width, height, 1, 15, color);
    }

    public static void drawAvatar(float x, float y, float width, float height, float radius, int color) {
        if (!initialized) init();
        if (discordAvatarOverride != null) {
            Render2D.texture(discordAvatarOverride, x, y, width, height, 1f, radius, color);
            return;
        }
        if (avatarFrames.isEmpty()) return;

        Identifier frame = avatarFrames.get(avatarFrameIndex);
        Render2D.texture(frame, x, y, width, height, 1f, radius, color);
    }

    public static void drawBackground(float x, float y, float width, float height, int color) {
        if (!initialized) init();
        if (backgroundFrames.isEmpty()) return;

        Identifier frame = backgroundFrames.get(backgroundFrameIndex);
        Render2D.texture(frame, x, y, width, height, color);
    }

    public static void drawBackground(float x, float y, float width, float height, float radius, int color) {
        if (!initialized) init();
        if (backgroundFrames.isEmpty()) return;

        Identifier frame = backgroundFrames.get(backgroundFrameIndex);
        Render2D.texture(frame, x, y, width, height, 1f, radius, color);
    }

    public static void resetAvatar() {
        avatarFrameIndex = 0;
        lastAvatarTime = System.currentTimeMillis();
    }

    public static void resetBackground() {
        backgroundFrameIndex = 0;
        lastBackgroundTime = System.currentTimeMillis();
    }

    public static void reset() {
        resetAvatar();
        resetBackground();
    }

    private static int preloadedAvatarIndex = 0;

    public static void preload() {
        init();
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;
        if (!avatarFrames.isEmpty()) {
            try {
                mc.getTextureManager().getTexture(avatarFrames.get(0));
            } catch (Exception ignored) {
            }
        }
        if (!backgroundFrames.isEmpty()) {
            try {
                mc.getTextureManager().getTexture(backgroundFrames.get(0));
            } catch (Exception ignored) {
            }
        }
    }

    public static void preloadTick() {
        if (!initialized) init();
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;
        int count = 0;
        while (preloadedAvatarIndex < avatarFrames.size() && count < 5) {
            try {
                mc.getTextureManager().getTexture(avatarFrames.get(preloadedAvatarIndex));
            } catch (Exception ignored) {
            }
            preloadedAvatarIndex++;
            count++;
        }
    }
}