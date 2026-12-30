package ezdlc.discord;

import com.ferra13671.discordipc.DiscordIPC;
import com.ferra13671.discordipc.IPCUser;
import com.ferra13671.discordipc.UserAvatar;
import ezdlc.UserProfile;
import ezdlc.util.render.gif.GifRender;
import ezdlc.util.update.AutoUpdater;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

public class DiscordProfileSync {

    private static final long APP_ID = 1494060804100849825L;
    private static final Identifier DISCORD_AVATAR_ID = Identifier.of("ezdlc", "discord_avatar_dynamic");

    private static DiscordIPC ipc = null;
    private static boolean initialized = false;

    public static void init() {
        if (initialized) return;
        initialized = true;

        ipc = new DiscordIPC();
        ipc.setOnReady(DiscordProfileSync::syncProfile);
        if (ipc.start(APP_ID)) {
            AutoUpdater.scheduleFallback();
        } else {
            AutoUpdater.onDiscordReady();
        }
    }

    private static void syncProfile() {
        IPCUser user = ipc.getUser();
        if (user == null) {
            ipc.stop();
            return;
        }

        UserProfile.getInstance().set("username", user.username());
        UserProfile.getInstance().set("id", user.id());
        AutoUpdater.onDiscordReady();

        new Thread(() -> {
            try {
                UserAvatar avatar = user.getAvatarImage();
                if (avatar == null) {
                    ipc.stop();
                    return;
                }
                NativeImage image = NativeImage.read(avatar.inputStream());
                MinecraftClient.getInstance().execute(() -> {
                    NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "discord_avatar", image);
                    MinecraftClient.getInstance().getTextureManager()
                            .registerTexture(DISCORD_AVATAR_ID, texture);
                    GifRender.setDiscordAvatar(DISCORD_AVATAR_ID);
                    ipc.stop();
                });
            } catch (Exception e) {
                e.printStackTrace();
                ipc.stop();
            }
        }, "discord-avatar-loader").start();
    }
}
