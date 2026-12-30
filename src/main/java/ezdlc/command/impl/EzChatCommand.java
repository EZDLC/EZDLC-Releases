package ezdlc.command.impl;

import ezdlc.IMinecraft;
import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.ChatEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.PlainTextContent;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Formatting;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class EzChatCommand extends Command implements IMinecraft {

    private static final String BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final BigInteger SIXTY_TWO = BigInteger.valueOf(62);
    private static final byte[] SECRET = "EZDLC_CHAT_V1_KEY".getBytes(StandardCharsets.UTF_8);
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[0-9A-Za-z]{7,}");

    private static volatile boolean enabled = false;
    private static volatile boolean sendingEncrypted = false;

    public EzChatCommand() {
        super("ezchat", "Encrypted chat between EZDLC users", "ec", "ezc");
        EventManager.register(this);
    }

    @Override
    public void execute(String label, String[] args) {
        if (args.length == 0) {
            enabled = !enabled;
            logStatus();
            return;
        }

        if (args.length == 1) {
            String arg = args[0].toLowerCase(Locale.ROOT);
            switch (arg) {
                case "on", "true", "enable", "1" -> {
                    enabled = true;
                    logStatus();
                    return;
                }
                case "off", "false", "disable", "0" -> {
                    enabled = false;
                    logStatus();
                    return;
                }
                case "toggle" -> {
                    enabled = !enabled;
                    logStatus();
                    return;
                }
            }
        }

        String text = String.join(" ", args);
        String encrypted = encryptMessage(text);
        if (encrypted == null) {
            logDirect("Failed to encrypt message.", Formatting.RED);
            return;
        }
        if (encrypted.length() > 256) {
            logDirect("Message too long after encryption (" + encrypted.length() + "/256).", Formatting.RED);
            return;
        }
        if (mc.getNetworkHandler() != null) {
            sendingEncrypted = true;
            try {
                mc.getNetworkHandler().sendChatMessage(encrypted);
            } finally {
                sendingEncrypted = false;
            }
        }
    }

    private void logStatus() {
        logDirect("EzChat: " + (enabled ? "§aON" : "§cOFF"), enabled ? Formatting.GREEN : Formatting.RED);
    }

    @EventHandler(Priority.LOW)
    public void onChat(ChatEvent event) {
        if (event.isCancelled() || sendingEncrypted || !enabled) {
            return;
        }
        String msg = event.getMessage();
        if (msg == null || msg.isEmpty()) {
            return;
        }
        String prefix = CommandManager.getInstance().getPrefix();
        if (prefix != null && !prefix.isEmpty() && msg.startsWith(prefix)) {
            return;
        }
        String encrypted = encryptMessage(msg);
        if (encrypted == null) {
            return;
        }
        if (encrypted.length() > 256) {
            event.cancel();
            logDirect("Message too long after encryption (" + encrypted.length() + "/256).", Formatting.RED);
            return;
        }
        event.setMessage(encrypted);
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("on", "off", "toggle")
                    .filterPrefix(args[0])
                    .stream();
        }
        return Stream.empty();
    }

    @Override
    public List<String> getLongDesc() {
        String p = CommandManager.getInstance().getPrefix();
        return Arrays.asList(
                "Encrypted chat between EZDLC users",
                "Usage:",
                "> " + p + "ec [on/off/toggle] - Toggle auto-encryption",
                "> " + p + "ec <text> - Send a single encrypted message"
        );
    }

    public static Text filterText(Text message) {
        if (message == null) {
            return null;
        }
        String full = message.getString();
        if (!hasCandidate(full)) {
            return message;
        }
        boolean[] decrypted = new boolean[]{false};
        Text transformed = transformText(message, decrypted);
        if (!decrypted[0]) {
            return message;
        }
        MutableText result = transformed.copy();
        result.append(Text.literal(" ").append(Text.literal("[D]").formatted(Formatting.DARK_GRAY)));
        return result;
    }

    private static boolean hasCandidate(String text) {
        if (text == null || text.length() < 7) {
            return false;
        }
        Matcher m = TOKEN_PATTERN.matcher(text);
        while (m.find()) {
            if (decrypt(m.group()) != null) {
                return true;
            }
        }
        return false;
    }

    private static Text transformText(Text text, boolean[] decrypted) {
        MutableText result;
        if (text.getContent() instanceof PlainTextContent plain) {
            String replaced = replaceTokens(plain.string(), decrypted);
            result = Text.literal(replaced);
        } else if (text.getContent() instanceof TranslatableTextContent tr) {
            Object[] origArgs = tr.getArgs();
            Object[] newArgs = new Object[origArgs.length];
            for (int i = 0; i < origArgs.length; i++) {
                if (origArgs[i] instanceof Text argText) {
                    newArgs[i] = transformText(argText, decrypted);
                } else if (origArgs[i] instanceof String argStr) {
                    newArgs[i] = replaceTokens(argStr, decrypted);
                } else {
                    newArgs[i] = origArgs[i];
                }
            }
            result = MutableText.of(new TranslatableTextContent(tr.getKey(), tr.getFallback(), newArgs));
        } else {
            result = MutableText.of(text.getContent());
        }

        result.setStyle(text.getStyle());
        for (Text sibling : text.getSiblings()) {
            result.append(transformText(sibling, decrypted));
        }
        return result;
    }

    private static String replaceTokens(String input, boolean[] decrypted) {
        if (input == null || input.length() < 7) {
            return input;
        }
        Matcher m = TOKEN_PATTERN.matcher(input);
        StringBuilder sb = null;
        while (m.find()) {
            String plain = decrypt(m.group());
            if (plain != null) {
                if (sb == null) {
                    sb = new StringBuilder(input.length());
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(plain));
                decrypted[0] = true;
            }
        }
        if (sb == null) {
            return input;
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String encryptMessage(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        if (text.startsWith("!") && text.length() > 1) {
            String body = encrypt(text.substring(1));
            return body == null ? null : "!" + body;
        }
        return encrypt(text);
    }

    public static String encrypt(String plain) {
        if (plain == null || plain.isEmpty()) {
            return null;
        }
        try {
            byte[] raw = encodeCompact(plain);
            int salt = 1 + ThreadLocalRandom.current().nextInt(255);
            byte[] tag = computeTag(salt, raw);
            byte[] payload = new byte[3 + raw.length];
            System.arraycopy(tag, 0, payload, 0, 3);
            System.arraycopy(raw, 0, payload, 3, raw.length);

            byte[] keystream = expandKeystream(salt, payload.length);
            byte[] out = new byte[1 + payload.length];
            out[0] = (byte) salt;
            for (int i = 0; i < payload.length; i++) {
                out[1 + i] = (byte) (payload[i] ^ keystream[i]);
            }
            return encodeBase62(out);
        } catch (Exception e) {
            return null;
        }
    }

    public static String decrypt(String token) {
        if (token == null || token.length() < 7) {
            return null;
        }
        try {
            byte[] out = decodeBase62(token);
            if (out == null || out.length < 5) {
                return null;
            }
            int salt = out[0] & 0xFF;
            if (salt == 0) {
                return null;
            }
            int payloadLen = out.length - 1;
            byte[] keystream = expandKeystream(salt, payloadLen);
            byte[] payload = new byte[payloadLen];
            for (int i = 0; i < payloadLen; i++) {
                payload[i] = (byte) (out[1 + i] ^ keystream[i]);
            }
            byte[] raw = Arrays.copyOfRange(payload, 3, payloadLen);
            byte[] expectedTag = computeTag(salt, raw);
            if (payload[0] != expectedTag[0] || payload[1] != expectedTag[1] || payload[2] != expectedTag[2]) {
                return null;
            }
            String decoded = decodeCompact(raw);
            return decoded == null || decoded.isEmpty() ? null : decoded;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] encodeCompact(String text) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x80) {
                baos.write(c);
            } else if (c >= 'А' && c <= 'я') {
                baos.write(0x80 + (c - 'А'));
            } else if (c == 'Ё') {
                baos.write(0xC0);
            } else if (c == 'ё') {
                baos.write(0xC1);
            } else {
                baos.write(0xFF);
                baos.write((c >> 8) & 0xFF);
                baos.write(c & 0xFF);
            }
        }
        return baos.toByteArray();
    }

    private static String decodeCompact(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length);
        for (int i = 0; i < data.length; i++) {
            int v = data[i] & 0xFF;
            if (v < 0x80) {
                sb.append((char) v);
            } else if (v <= 0xBF) {
                sb.append((char) ('А' + (v - 0x80)));
            } else if (v == 0xC0) {
                sb.append('Ё');
            } else if (v == 0xC1) {
                sb.append('ё');
            } else if (v == 0xFF) {
                if (i + 2 >= data.length) {
                    return null;
                }
                char c = (char) (((data[i + 1] & 0xFF) << 8) | (data[i + 2] & 0xFF));
                sb.append(c);
                i += 2;
            } else {
                return null;
            }
        }
        return sb.toString();
    }

    private static byte[] computeTag(int salt, byte[] raw) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(SECRET);
        md.update((byte) salt);
        md.update(raw);
        byte[] digest = md.digest();
        return new byte[]{digest[0], digest[1], digest[2]};
    }

    private static byte[] expandKeystream(int salt, int length) throws Exception {
        byte[] stream = new byte[length];
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        int offset = 0;
        int counter = 0;
        while (offset < length) {
            md.reset();
            md.update(SECRET);
            md.update((byte) salt);
            md.update((byte) counter++);
            byte[] block = md.digest();
            int copy = Math.min(block.length, length - offset);
            System.arraycopy(block, 0, stream, offset, copy);
            offset += copy;
        }
        return stream;
    }

    private static String encodeBase62(byte[] data) {
        BigInteger num = new BigInteger(1, data);
        StringBuilder sb = new StringBuilder();
        while (num.signum() > 0) {
            BigInteger[] divRem = num.divideAndRemainder(SIXTY_TWO);
            sb.append(BASE62.charAt(divRem[1].intValue()));
            num = divRem[0];
        }
        return sb.reverse().toString();
    }

    private static byte[] decodeBase62(String token) {
        BigInteger num = BigInteger.ZERO;
        for (int i = 0; i < token.length(); i++) {
            int idx = BASE62.indexOf(token.charAt(i));
            if (idx < 0) {
                return null;
            }
            num = num.multiply(SIXTY_TWO).add(BigInteger.valueOf(idx));
        }
        byte[] bytes = num.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            return Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return bytes;
    }
}
