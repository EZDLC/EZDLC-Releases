package ezdlc.modules.impl.misc;

import ezdlc.countermine.hud.CustomHudUtil;
import ezdlc.countermine.debuggers.HudExtraDebugger;
import ezdlc.countermine.hud.HudFontDecoder;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.BossBarEvent;
import ezdlc.events.impl.DrawEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.modules.module.setting.implement.TextSetting;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.render.Render2D;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.MutableText;
import net.minecraft.text.PlainTextContent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NameProtect extends ModuleStructure {
    public static NameProtect getInstance() {
        return Instance.get(NameProtect.class);
    }

    TextSetting protectNickname = new TextSetting("Your Server Nickname", "Your real username on the server")
            .setText("")
            .spoiler(true);

    TextSetting replaceNickname = new TextSetting("Replacement Nickname", "Name to replace your nickname with")
            .max(32)
            .setText("EZDLC");

    BooleanSetting protectOthers = new BooleanSetting("Protect Other Players", "Replace usernames of other players on the server")
            .setValue(false);

    TextSetting replaceOthersNickname = new TextSetting("Other Players Name", "Name to replace other players with")
            .max(32)
            .setText("EZDLCBOOST")
            .visible(() -> protectOthers.isValue());

    BooleanSetting spoofTelemetry = new BooleanSetting("Blur Server Telemetry", "Blur server telemetry area in top right corner")
            .setValue(false);

    SliderSettings telemetryWidth = new SliderSettings("Blur Width", "Width of the telemetry blur area")
            .setValue(60.0F).range(20.0F, 150.0F)
            .visible(() -> spoofTelemetry.isValue());

    SliderSettings telemetryHeight = new SliderSettings("Blur Height", "Height of the telemetry blur area")
            .setValue(14.0F).range(6.0F, 30.0F)
            .visible(() -> spoofTelemetry.isValue());

    SliderSettings telemetryOffsetX = new SliderSettings("Blur Offset X", "Horizontal offset from right edge")
            .setValue(1.0F).range(0.0F, 50.0F)
            .visible(() -> spoofTelemetry.isValue());

    SliderSettings telemetryOffsetY = new SliderSettings("Blur Offset Y", "Vertical offset from top edge")
            .setValue(1.0F).range(0.0F, 50.0F)
            .visible(() -> spoofTelemetry.isValue());

    @Getter
    @Setter
    private static boolean filteringPaused = false;

    private static final Map<String, Text> CUSTOM_TEXT_CACHE = new ConcurrentHashMap<>();
    private static volatile String lastCacheSignature = "";
    private static volatile long lastOthersScanMs = 0L;
    private static volatile List<String> cachedOtherNames = Collections.emptyList();

    public NameProtect() {
        super("NameProtect", "Protects your identity by spoofing names and telemetry", ModuleCategory.MISC);
        settings(protectNickname, replaceNickname, protectOthers, replaceOthersNickname, spoofTelemetry,
                telemetryWidth, telemetryHeight, telemetryOffsetX, telemetryOffsetY);
    }

    @EventHandler(value = Priority.HIGHEST)
    public void on(BossBarEvent e) {
        if (!isState()) return;

        for (BossBar bossBar : e.getBossBars()) {
            Text name = bossBar.getName();
            if (name != null) {
                bossBar.setName(filterText(name));
            }
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!isState() || !spoofTelemetry.isValue()) return;

        float screenW = Render2D.getFixedScaledWidth();
        float w = telemetryWidth.getValue();
        float h = telemetryHeight.getValue();
        float offX = telemetryOffsetX.getValue();
        float offY = telemetryOffsetY.getValue();

        float x = screenW - w - offX;
        float y = offY;

        Render2D.blur(x, y, w, h, 14f, 4f, ColorUtil.rgba(12, 12, 16, 150));
        Render2D.rect(x, y, w, h, ColorUtil.rgba(15, 15, 20, 180), 4f);
    }

    public static boolean isEnabled() {
        NameProtect np = getInstance();
        return np != null && np.isState();
    }

    public static void clearCustomCache() {
        CUSTOM_TEXT_CACHE.clear();
    }

    public static Text filterText(Text text) {
        return filterText(text, true);
    }

    public static Text filterText(Text text, boolean compensateWidth) {
        if (text == null) return null;
        if (filteringPaused || !isEnabled()) return text;

        NameProtect np = getInstance();
        if (np != null && HudExtraDebugger.getInstance().getDecoder().hasCustomFontOrGlyphs(text)) {
            Map<String, String> replacements = np.buildReplacementMap();
            if (!replacements.isEmpty()) {
                String sig = buildMapSignature(replacements);
                if (!sig.equals(lastCacheSignature)) {
                    CUSTOM_TEXT_CACHE.clear();
                    lastCacheSignature = sig;
                }
                String cacheKey = (compensateWidth ? "P|" : "N|") + HudFontDecoder.buildCacheKey(text);
                Text cached = CUSTOM_TEXT_CACHE.get(cacheKey);
                if (cached != null) {
                    return cached;
                }
                Text replaced = CustomHudUtil.replaceAll(text, replacements, true, compensateWidth);
                if (CUSTOM_TEXT_CACHE.size() >= 256) {
                    CUSTOM_TEXT_CACHE.clear();
                }
                CUSTOM_TEXT_CACHE.put(cacheKey, replaced);
                return replaced;
            }
        }

        return filterPlainText(text);
    }

    private static Text filterPlainText(Text text) {
        if (text == null) return null;

        boolean hasSiblings = !text.getSiblings().isEmpty();
        String original = null;
        String filtered = null;

        if (text.getContent() instanceof PlainTextContent plainText) {
            original = plainText.string();
            filtered = filter(original);
        }

        if (!hasSiblings && original != null && original.equals(filtered)) {
            return text;
        }

        MutableText result;
        if (original != null) {
            result = Text.literal(filtered);
        } else {
            result = MutableText.of(text.getContent());
        }

        result.setStyle(text.getStyle());

        for (Text sibling : text.getSiblings()) {
            result.append(filterPlainText(sibling));
        }

        return result;
    }

    private static String buildMapSignature(Map<String, String> map) {
        StringBuilder sb = new StringBuilder();
        for (var e : map.entrySet()) {
            sb.append(e.getKey()).append('=').append(e.getValue()).append(';');
        }
        return sb.toString();
    }

    private static String replaceIgnoreCase(String source, String target, String replacement) {
        if (source == null || source.isEmpty() || target == null || target.isEmpty()) {
            return source;
        }
        return Pattern.compile(Pattern.quote(target), Pattern.CASE_INSENSITIVE).matcher(source).replaceAll(Matcher.quoteReplacement(replacement));
    }

    private Map<String, String> buildReplacementMap() {
        Map<String, String> map = new LinkedHashMap<>();
        String replace = getReplaceName();

        MinecraftClient client = MinecraftClient.getInstance();
        String sessionName = (client != null && client.getSession() != null) ? client.getSession().getUsername() : null;
        if (sessionName != null && !sessionName.isEmpty()) {
            map.put(sessionName, replace);
        }

        if (client != null && client.player != null && client.player.getGameProfile() != null) {
            String profileName = client.player.getGameProfile().name();
            if (profileName != null && !profileName.isEmpty()) {
                map.put(profileName, replace);
            }
        }

        String customProtect = protectNickname.getText().trim();
        if (!customProtect.isEmpty() && !customProtect.equalsIgnoreCase("ник") && !customProtect.equalsIgnoreCase("nick")) {
            map.put(customProtect, replace);
        }

        if (protectOthers.isValue() && client != null && client.world != null) {
            String otherReplace = replaceOthersNickname.getText().trim();
            if (otherReplace.isEmpty() || otherReplace.equalsIgnoreCase("ник") || otherReplace.equalsIgnoreCase("nick")) {
                otherReplace = "Player";
            }
            for (String other : getOtherPlayerNames(client, sessionName, customProtect)) {
                map.putIfAbsent(other, otherReplace);
            }
        }

        return map;
    }

    private static List<String> getOtherPlayerNames(MinecraftClient client, String sessionName, String customProtect) {
        long now = System.currentTimeMillis();
        if (now - lastOthersScanMs < 250L) {
            return cachedOtherNames;
        }
        lastOthersScanMs = now;

        Set<String> namesToReplace = new HashSet<>();
        if (client.getNetworkHandler() != null) {
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                if (entry != null && entry.getProfile() != null) {
                    String name = entry.getProfile().name();
                    if (name != null && !name.isEmpty()
                            && !name.equalsIgnoreCase(sessionName)
                            && !name.equalsIgnoreCase(customProtect)) {
                        namesToReplace.add(name);
                    }
                }
            }
        }

        Scoreboard scoreboard = client.world.getScoreboard();
        if (scoreboard != null) {
            for (Team team : scoreboard.getTeams()) {
                for (String member : team.getPlayerList()) {
                    if (member != null && !member.isEmpty()
                            && !member.equalsIgnoreCase(sessionName)
                            && !member.equalsIgnoreCase(customProtect)) {
                        namesToReplace.add(member);
                    }
                }
            }
        }

        for (net.minecraft.entity.Entity entity : client.world.getEntities()) {
            if (entity instanceof DisplayEntity.TextDisplayEntity textDisplay) {
                var data = textDisplay.getData();
                if (data != null && data.text() != null) {
                    String raw = data.text().getString();
                    if (raw != null) {
                        String clean = Formatting.strip(raw).trim();
                        if (!clean.isEmpty() && clean.length() >= 3 && clean.length() <= 20
                                && !clean.equalsIgnoreCase(sessionName)
                                && !clean.equalsIgnoreCase(customProtect)) {
                            namesToReplace.add(clean);
                        }
                    }
                }
            }
        }

        List<String> sortedNames = new ArrayList<>(namesToReplace);
        sortedNames.sort((a, b) -> Integer.compare(b.length(), a.length()));
        cachedOtherNames = sortedNames;
        return sortedNames;
    }

    public static String filter(String text) {
        if (text == null || text.isEmpty()) return text;
        if (filteringPaused) return text;
        NameProtect np = getInstance();
        if (np == null || !np.isState()) return text;

        String replace = getReplaceName();

        MinecraftClient client = MinecraftClient.getInstance();
        String sessionName = (client != null && client.getSession() != null) ? client.getSession().getUsername() : null;
        if (sessionName != null && !sessionName.isEmpty()) {
            text = replaceIgnoreCase(text, sessionName, replace);
        }

        if (client != null && client.player != null && client.player.getGameProfile() != null) {
            String profileName = client.player.getGameProfile().name();
            if (profileName != null && !profileName.isEmpty()) {
                text = replaceIgnoreCase(text, profileName, replace);
            }
        }

        String customProtect = np.protectNickname.getText().trim();
        if (!customProtect.isEmpty() && !customProtect.equalsIgnoreCase("ник") && !customProtect.equalsIgnoreCase("nick")) {
            text = replaceIgnoreCase(text, customProtect, replace);
        }

        if (np.protectOthers.isValue() && client != null && client.world != null) {
            String otherReplace = np.replaceOthersNickname.getText().trim();
            if (otherReplace.isEmpty() || otherReplace.equalsIgnoreCase("ник") || otherReplace.equalsIgnoreCase("nick")) {
                otherReplace = "Player";
            }

            List<String> sortedNames = getOtherPlayerNames(client, sessionName, customProtect);
            for (String name : sortedNames) {
                text = replaceIgnoreCase(text, name, otherReplace);
            }
        }

        return text;
    }

    public static String getProtectName() {
        NameProtect np = getInstance();
        if (np == null) return "";
        String custom = np.protectNickname.getText().trim();
        if (!custom.isEmpty() && !custom.equalsIgnoreCase("ник") && !custom.equalsIgnoreCase("nick")) {
            return custom;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        return (client != null && client.getSession() != null) ? client.getSession().getUsername() : "";
    }

    public static String getReplaceName() {
        NameProtect np = getInstance();
        if (np == null) return "Protected";
        String rep = np.replaceNickname.getText().trim();
        return (rep.isEmpty() || rep.equalsIgnoreCase("ник") || rep.equalsIgnoreCase("nick")) ? "Protected" : rep;
    }
}
