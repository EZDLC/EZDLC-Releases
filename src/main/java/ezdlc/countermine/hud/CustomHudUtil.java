package ezdlc.countermine.hud;

import ezdlc.IMinecraft;
import ezdlc.countermine.debuggers.HudExtraDebugger;
import ezdlc.mixin.BossBarHudAccessor;
import ezdlc.mixin.InGameHudAccessor;
import ezdlc.mixin.PlayerListHudAccessor;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CustomHudUtil implements IMinecraft {
    private static final Pattern NUMBER_PATTERN = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private CustomHudUtil() {
    }

    private static HudFontDecoder decoder() {
        return HudExtraDebugger.getInstance().getDecoder();
    }

    public static String decode(Text text) {
        return text == null ? "" : decoder().decodeText(text, false).decoded();
    }

    public static HudFontDecoder.DecodedHudText decodeDetailed(Text text) {
        return decoder().decodeText(text, true);
    }

    public static boolean contains(Text text, String needle, boolean ignoreCase) {
        if (text == null || needle == null || needle.isEmpty()) return false;
        String decoded = decode(text);
        if (ignoreCase) {
            return decoded.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
        }
        return decoded.contains(needle);
    }

    public static String extractAfter(Text text, String prefix, boolean ignoreCase) {
        if (text == null || prefix == null || prefix.isEmpty()) return null;
        String decoded = decode(text);
        int idx = ignoreCase
                ? decoded.toLowerCase(Locale.ROOT).indexOf(prefix.toLowerCase(Locale.ROOT))
                : decoded.indexOf(prefix);
        if (idx < 0) return null;
        String rest = decoded.substring(idx + prefix.length()).trim();
        int sep = rest.indexOf('|');
        if (sep >= 0) {
            rest = rest.substring(0, sep).trim();
        }
        return rest;
    }

    public static List<Double> extractNumbers(Text text) {
        if (text == null) return Collections.emptyList();
        String decoded = decode(text);
        Matcher m = NUMBER_PATTERN.matcher(decoded);
        List<Double> result = new ArrayList<>();
        while (m.find()) {
            try {
                result.add(Double.parseDouble(m.group()));
            } catch (NumberFormatException ignored) {
            }
        }
        return result;
    }

    public static boolean hasIcon(Text text, String nameOrFingerprint) {
        if (text == null || nameOrFingerprint == null || nameOrFingerprint.isEmpty()) return false;
        HudFontDecoder.DecodedHudText detailed = decodeDetailed(text);
        String needle = nameOrFingerprint.toLowerCase(Locale.ROOT);
        for (HudFontDecoder.GlyphToken tok : detailed.tokens()) {
            if (!"IMG".equals(tok.kind())) continue;
            if (tok.decoded() != null && tok.decoded().toLowerCase(Locale.ROOT).contains(needle)) return true;
            if (tok.textureId() != null && tok.textureId().toString().toLowerCase(Locale.ROOT).contains(needle)) return true;
            if (tok.fingerprint() != null && tok.fingerprint().equalsIgnoreCase(nameOrFingerprint)) return true;
            if (tok.shapeFingerprint() != null && tok.shapeFingerprint().equalsIgnoreCase(nameOrFingerprint)) return true;
        }
        return false;
    }

    public static Text replace(Text original, String target, String replacement, boolean ignoreCase) {
        if (original == null || target == null || target.isEmpty()) return original;
        return decoder().replaceDecoded(original, Map.of(target, replacement == null ? "" : replacement), ignoreCase);
    }

    public static Text replaceAll(Text original, Map<String, String> replacements, boolean ignoreCase) {
        return decoder().replaceDecoded(original, replacements, ignoreCase);
    }

    public static Text replaceAll(Text original, Map<String, String> replacements, boolean ignoreCase, boolean compensateWidth) {
        return decoder().replaceDecoded(original, replacements, ignoreCase, compensateWidth);
    }

    public static Text replacePattern(Text original, Pattern regex, String replacement) {
        return decoder().replacePattern(original, regex, replacement);
    }

    public static Text hideIfContains(Text original, String needle, boolean ignoreCase) {
        return contains(original, needle, ignoreCase) ? Text.empty() : original;
    }

    public static List<BossBar> getBossBars() {
        if (mc.inGameHud != null && mc.inGameHud.getBossBarHud() instanceof BossBarHudAccessor accessor) {
            List<BossBar> list = new ArrayList<>();
            for (Object obj : accessor.getBossBars().values()) {
                if (obj instanceof BossBar bar) {
                    list.add(bar);
                }
            }
            return list;
        }
        return Collections.emptyList();
    }

    public static Text getActionBar() {
        if (mc.inGameHud instanceof InGameHudAccessor acc && acc.getOverlayRemaining() > 0) {
            return acc.getOverlayMessage();
        }
        return null;
    }

    public static List<Text> getScoreboardLines() {
        if (mc.world == null) return Collections.emptyList();
        Scoreboard sb = mc.world.getScoreboard();
        ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (obj == null) return Collections.emptyList();

        List<ScoreboardEntry> entries = new ArrayList<>(sb.getScoreboardEntries(obj));
        entries.sort(Comparator.comparingInt(ScoreboardEntry::value).reversed());
        List<Text> result = new ArrayList<>();
        result.add(obj.getDisplayName());
        for (ScoreboardEntry sbe : entries) {
            if (sbe.hidden()) continue;
            Team team = sb.getScoreHolderTeam(sbe.owner());
            result.add(sbe.display() != null ? sbe.display() : Team.decorateName(team, Text.literal(sbe.owner())));
        }
        return result;
    }

    public static Text getTabHeader() {
        if (mc.inGameHud != null && mc.inGameHud.getPlayerListHud() instanceof PlayerListHudAccessor acc) {
            return acc.getHeader();
        }
        return null;
    }

    public static Text getTabFooter() {
        if (mc.inGameHud != null && mc.inGameHud.getPlayerListHud() instanceof PlayerListHudAccessor acc) {
            return acc.getFooter();
        }
        return null;
    }

    public static List<Text> getTabEntries() {
        if (mc.inGameHud == null) return Collections.emptyList();
        PlayerListHud tabHud = mc.inGameHud.getPlayerListHud();
        if (tabHud instanceof PlayerListHudAccessor acc) {
            List<PlayerListEntry> list = acc.invokeCollectPlayerEntries();
            if (list == null || list.isEmpty()) return Collections.emptyList();
            List<Text> result = new ArrayList<>(list.size());
            for (PlayerListEntry ple : list) {
                if (ple != null) {
                    result.add(tabHud.getPlayerName(ple));
                }
            }
            return result;
        }
        return Collections.emptyList();
    }
}
