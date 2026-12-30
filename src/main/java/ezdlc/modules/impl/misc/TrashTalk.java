package ezdlc.modules.impl.misc;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.media.LyricsService;
import ezdlc.util.media.MediaBridge;
import ezdlc.util.media.MediaInfo;
import ezdlc.util.string.PlayerInteractionHelper;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;

import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class TrashTalk extends ModuleStructure {
    private final Random random = ThreadLocalRandom.current();
    private int nextMessage = -1;
    private boolean wait = false;
    private int lastLineIndex = -1;
    private String lastTrackKey = "";

    SelectSetting mode = new SelectSetting("Mode", "Trash talk mode")
            .value("Custom", "Text from music")
            .selected("Custom");

    TextSetting message = new TextSetting("Message", "Message to send")
            .setText("еz_dlс <- the besttt")
            .visible(() -> mode.isSelected("Custom"));

    RangeSetting delayTicks = new RangeSetting("Delay (Ticks)", "20 ticks = 1 second")
            .range(5, 600)
            .rangeValues(90, 100)
            .visible(() -> mode.isSelected("Custom"));

    BooleanSetting antiMute = new BooleanSetting("Anti-Mute", "Bypasses server anti-spam system")
            .setValue(true);

    SelectSetting placeType = new SelectSetting("Placement", "Anti-mute text placement")
            .value("Right", "Left", "Random")
            .selected("Right")
            .visible(antiMute::isValue);

    BooleanSetting globalChat = new BooleanSetting("Global Chat", "Send to global chat")
            .setValue(false);

    SelectSetting messageConverterMode = new SelectSetting("Converter", "Text transformation mode")
            .value("None", "Leet", "Random Case", "Random Space")
            .selected("None");

    public TrashTalk() {
        super("TrashTalk", "Sends automated trash talk messages in chat", ModuleCategory.MISC);
        settings(mode, message, delayTicks, antiMute, placeType, globalChat, messageConverterMode);
    }

    @Override
    public void deactivate() {
        wait = false;
        nextMessage = -1;
        lastLineIndex = -1;
        lastTrackKey = "";
    }

    @EventHandler
    public void on(TickEvent e) {
        if (KillInsults.getInstance().waiting || DeathExcuse.getInstance().waiting) return;
        if (mc.player == null || mc.player.networkHandler == null) return;

        if (mode.isSelected("Custom")) {
            if (!wait || nextMessage == -1) {
                nextMessage = delayTicks.getRandomInt();
                wait = true;
            } else if (--nextMessage <= 0) {
                mc.player.networkHandler.sendChatMessage(formatMessage(message.getText()));
                wait = false;
                nextMessage = -1;
            }
        } else if (mode.isSelected("Text from music")) {
            MediaBridge bridge = MediaBridge.getInstance();
            bridge.start();
            MediaInfo info = bridge.getInfo();
            if (info == null || !info.playing() || !info.hasTrack()) {
                return;
            }

            String currentTrackKey = info.title + "|" + info.artist;
            if (!currentTrackKey.equals(lastTrackKey)) {
                lastTrackKey = currentTrackKey;
                lastLineIndex = -1;
            }

            LyricsService.INSTANCE.request(info.title, info.artist, info.durMs);
            if (!LyricsService.INSTANCE.hasLyrics()) {
                return;
            }

            long posMs = info.livePosMs();
            int curIndex = LyricsService.INSTANCE.indexFor(posMs);
            if (curIndex < 0) {
                lastLineIndex = -1;
                return;
            }

            if (curIndex != lastLineIndex) {
                if (lastLineIndex == -1) {
                    LyricsService.LyricLine line = LyricsService.INSTANCE.lines().get(curIndex);
                    if (Math.abs(posMs - line.startMs) > 2000) {
                        lastLineIndex = curIndex;
                        return;
                    }
                }
                lastLineIndex = curIndex;
                String text = LyricsService.INSTANCE.lineText(curIndex).trim();
                if (!text.isEmpty()) {
                    mc.player.networkHandler.sendChatMessage(formatMessage(text));
                }
            }
        }
    }

    private String formatMessage(String text) {
        if (antiMute.isValue()) {
            String randomString = generateRandomString();
            String randomChar = " " + getRandomChar() + " ";

            switch (placeType.getSelected()) {
                case "Right" -> text = text + randomChar + randomString;
                case "Left" -> text = randomString + randomChar + text;
                case "Random" -> text = random.nextBoolean()
                        ? randomString + randomChar + text
                        : text + randomChar + randomString;
            }
        }

        text = applyConversion(text);

        if (globalChat.isValue()) {
            text = "!" + text;
        }

        return text;
    }

    private String applyConversion(String text) {
        return switch (messageConverterMode.getSelected()) {
            case "Leet" -> convertLeet(text);
            case "Random Case" -> convertRandomCase(text);
            case "Random Space" -> convertRandomSpace(text);
            default -> text;
        };
    }

    private String convertLeet(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            char replacement = switch (c) {
                case 'o' -> '0';
                case 'l' -> '1';
                case 'e' -> '3';
                case 'a' -> '4';
                case 't' -> '7';
                case 's' -> 'Z';
                default -> c;
            };
            if (replacement != c && random.nextFloat() < 0.7f) {
                sb.append(replacement);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private String convertRandomCase(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            sb.append(random.nextBoolean() ? Character.toUpperCase(c) : Character.toLowerCase(c));
        }
        return sb.toString();
    }

    private String convertRandomSpace(String input) {
        StringBuilder sb = new StringBuilder(input.length() * 2);
        for (char c : input.toCharArray()) {
            sb.append(c);
            if (random.nextBoolean()) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private char getRandomChar() {
        return switch (random.nextInt(7)) {
            case 0 -> '/';
            case 1 -> '\\';
            case 2 -> '-';
            case 3 -> ']';
            case 4 -> '[';
            case 5 -> '>';
            case 6 -> ';';
            default -> '|';
        };
    }

    private String generateRandomString() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        int length = 6 + random.nextInt(7);

        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}