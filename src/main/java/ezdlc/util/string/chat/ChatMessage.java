package ezdlc.util.string.chat;

import ezdlc.screens.clickgui.newgui.ThemeManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;

public class ChatMessage {
    public static MutableText brandmessage() {
        return buildThemeGradient("EZDLC");
    }

    public static void brandmessage(String message) {
        if (MinecraftClient.getInstance().player != null) {
            MutableText prefix = buildThemeGradient("EZDLC » ");
            Text formattedMessage = prefix.append(Text.literal(message));
            MinecraftClient.getInstance().player.sendMessage(formattedMessage, false);
        }
    }

    private static MutableText buildThemeGradient(String text) {
        MutableText result = Text.empty();
        int len = Math.max(1, text.length() - 1);
        for (int i = 0; i < text.length(); i++) {
            float ratio = (float) i / len;
            int rgb = ThemeManager.get().accentAt(ratio) & 0xFFFFFF;
            result.append(Text.literal(String.valueOf(text.charAt(i)))
                    .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb)).withBold(true)));
        }
        return result;
    }
}