package ezdlc.util.string.chat;

import ezdlc.util.repository.toxic.ToxicUtils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ToxicChatParser {
    private static final Pattern COLOR_PATTERN = Pattern.compile("(?i)§[0-9a-fk-or]");
    private static final Pattern ANGLE_PATTERN = Pattern.compile("<([a-zA-Z0-9_]{3,16})>\\s*(.+)$");

    public record MessageInfo(String sender, String text) {}

    public static MessageInfo parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String cleaned = COLOR_PATTERN.matcher(raw).replaceAll("").trim();
        if (cleaned.startsWith("EZDLC")) {
            return null;
        }

        Matcher angleMatcher = ANGLE_PATTERN.matcher(cleaned);
        if (angleMatcher.find()) {
            return new MessageInfo(angleMatcher.group(1), angleMatcher.group(2).trim());
        }

        String[] separators = { ": ", " » ", " > ", " ➥ ", " -> ", ":", "»", ">" };
        for (String sep : separators) {
            int idx = cleaned.indexOf(sep);
            if (idx > 0) {
                String prefix = cleaned.substring(0, idx).trim();
                String message = cleaned.substring(idx + sep.length()).trim();
                if (message.isEmpty()) continue;

                for (String target : ToxicUtils.getTargetNames()) {
                    if (isTargetInPrefix(prefix, target)) {
                        return new MessageInfo(target, message);
                    }
                }

                String[] tokens = prefix.split("\\s+");
                if (tokens.length > 0) {
                    for (int i = tokens.length - 1; i >= 0; i--) {
                        String candidate = tokens[i].replaceAll("[^a-zA-Z0-9_]", "");
                        if (candidate.length() >= 3 && candidate.length() <= 16) {
                            return new MessageInfo(candidate, message);
                        }
                    }
                }
            }
        }

        return null;
    }

    private static boolean isTargetInPrefix(String prefix, String target) {
        String lowerPrefix = prefix.toLowerCase();
        String lowerTarget = target.toLowerCase();
        int idx = lowerPrefix.indexOf(lowerTarget);
        if (idx < 0) return false;

        int end = idx + lowerTarget.length();
        boolean startOk = (idx == 0) || (!Character.isLetterOrDigit(lowerPrefix.charAt(idx - 1)) && lowerPrefix.charAt(idx - 1) != '_');
        boolean endOk = (end == lowerPrefix.length()) || (!Character.isLetterOrDigit(lowerPrefix.charAt(end)) && lowerPrefix.charAt(end) != '_');
        return startOk && endOk;
    }
}
