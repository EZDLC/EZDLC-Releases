package ezdlc.util.config.impl.auth;

import ezdlc.util.config.impl.ConfigPath;
import ezdlc.util.config.impl.consolelogger.Logger;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class AutoAuthStorage {
    private static final String FILE_NAME = "auth.dat";
    private static final String HEADER = "EZAA2:";
    private static final String PAYLOAD_MAGIC = "AUTH_OK\n";
    private static final long KEY_SEED = 0x5A3C9E71D2B48F03L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final byte[] HWID_KEY = deriveHwidKey();
    private static AutoAuthStorage instance;

    private final Map<String, String> credentials = new LinkedHashMap<>();

    private AutoAuthStorage() {
        load();
    }

    public static synchronized AutoAuthStorage getInstance() {
        if (instance == null) {
            instance = new AutoAuthStorage();
        }
        return instance;
    }

    private String findKey(String nick) {
        if (nick == null || nick.isEmpty()) return null;
        for (String key : credentials.keySet()) {
            if (key.equalsIgnoreCase(nick)) {
                return key;
            }
        }
        return null;
    }

    public synchronized String getPassword(String nick) {
        String key = findKey(nick);
        return key != null ? credentials.get(key) : null;
    }

    public synchronized boolean hasNick(String nick) {
        return findKey(nick) != null;
    }

    public synchronized void setPassword(String nick, String password) {
        if (nick == null || nick.isEmpty() || password == null || password.isEmpty()) return;
        String existingKey = findKey(nick);
        if (existingKey != null && !existingKey.equals(nick)) {
            credentials.remove(existingKey);
        }
        credentials.put(nick, password);
        save();
    }

    public synchronized boolean removePassword(String nick) {
        String key = findKey(nick);
        if (key != null && credentials.remove(key) != null) {
            save();
            return true;
        }
        return false;
    }

    public synchronized boolean edit(String oldNick, String newNick, String newPassword) {
        if (oldNick == null || oldNick.isEmpty() || newNick == null || newNick.isEmpty()
                || newPassword == null || newPassword.isEmpty()) {
            return false;
        }
        String oldKey = findKey(oldNick);
        if (oldKey == null) {
            return false;
        }
        if (!oldKey.equals(newNick)) {
            credentials.remove(oldKey);
        }
        credentials.put(newNick, newPassword);
        save();
        return true;
    }

    public synchronized int clear() {
        int count = credentials.size();
        if (count > 0) {
            credentials.clear();
            save();
        }
        return count;
    }

    public synchronized Map<String, String> getCredentials() {
        return new LinkedHashMap<>(credentials);
    }

    public synchronized void load() {
        credentials.clear();
        Path file = getFile();
        if (!Files.exists(file)) return;

        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8).trim();
            if (!raw.startsWith(HEADER)) return;

            String body = raw.substring(HEADER.length());
            if (body.length() < 16 || (body.length() & 1) != 0) return;

            byte[] saltBytes = fromHex(body.substring(0, 16));
            byte[] cipherBytes = fromHex(body.substring(16));
            byte[] plainBytes = transform(cipherBytes, bytesToLong(saltBytes), false);
            String plainText = new String(plainBytes, StandardCharsets.UTF_8);
            if (!plainText.startsWith(PAYLOAD_MAGIC)) return;

            for (String line : plainText.substring(PAYLOAD_MAGIC.length()).split("\n")) {
                if (line.isEmpty()) continue;
                int sep = line.indexOf(':');
                if (sep <= 0 || sep >= line.length() - 1) continue;
                String nick = line.substring(0, sep).trim();
                String pass = line.substring(sep + 1);
                if (!nick.isEmpty() && !pass.isEmpty()) {
                    credentials.put(nick, pass);
                }
            }
        } catch (Exception e) {
            Logger.error("AutoAuthStorage: Load failed! " + e.getMessage());
        }
    }

    public synchronized void save() {
        Path file = getFile();
        try {
            Files.createDirectories(file.getParent());
            StringBuilder sb = new StringBuilder(PAYLOAD_MAGIC);
            for (Map.Entry<String, String> entry : credentials.entrySet()) {
                sb.append(entry.getKey()).append(':').append(entry.getValue()).append('\n');
            }

            byte[] saltBytes = new byte[8];
            RANDOM.nextBytes(saltBytes);
            byte[] plainBytes = sb.toString().getBytes(StandardCharsets.UTF_8);
            byte[] cipherBytes = transform(plainBytes, bytesToLong(saltBytes), true);

            String output = HEADER + toHex(saltBytes) + toHex(cipherBytes);
            Files.writeString(file, output, StandardCharsets.UTF_8);
        } catch (Exception e) {
            Logger.error("AutoAuthStorage: Save failed! " + e.getMessage());
        }
    }

    private static Path getFile() {
        return ConfigPath.getMiscDirectory().resolve(FILE_NAME);
    }

    private static byte[] transform(byte[] input, long salt, boolean encrypt) {
        byte[] out = new byte[input.length];
        long state = KEY_SEED ^ salt ^ bytesToLong(HWID_KEY, 0) ^ bytesToLong(HWID_KEY, 16);
        for (int i = 0; i < input.length; i++) {
            state ^= (state << 13);
            state ^= (state >>> 7);
            state ^= (state << 17);
            int hwidByte = HWID_KEY[i & 31] & 0xFF;
            int keyByte = ((int) ((state >>> ((i & 7) * 8)) & 0xFFL)) ^ hwidByte;
            int posMix = (i * 37 + 19) & 0xFF;
            int rot = (keyByte ^ posMix) & 7;

            int v = input[i] & 0xFF;
            if (encrypt) {
                v = ((v << rot) | (v >>> (8 - rot))) & 0xFF;
                v = (v ^ keyByte ^ posMix) & 0xFF;
            } else {
                v = (v ^ keyByte ^ posMix) & 0xFF;
                v = ((v >>> rot) | (v << (8 - rot))) & 0xFF;
            }
            out[i] = (byte) v;
        }
        return out;
    }

    private static byte[] deriveHwidKey() {
        String raw = String.join("|",
                safeProp("os.arch"),
                safeEnv("PROCESSOR_IDENTIFIER"),
                safeEnv("PROCESSOR_ARCHITECTURE"),
                safeEnv("PROCESSOR_LEVEL"),
                safeEnv("PROCESSOR_REVISION"),
                safeEnv("NUMBER_OF_PROCESSORS"),
                String.valueOf(Runtime.getRuntime().availableProcessors()),
                readMachineGuid()
        );
        try {
            return MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            byte[] fallback = new byte[32];
            long h = 0xCBF29CE484222325L;
            for (int i = 0; i < raw.length(); i++) {
                h ^= raw.charAt(i);
                h *= 0x100000001B3L;
                fallback[i & 31] ^= (byte) (h >>> ((i & 7) * 8));
            }
            return fallback;
        }
    }

    private static String readMachineGuid() {
        try {
            String os = safeProp("os.name").toLowerCase();
            if (os.contains("win")) {
                Process process = new ProcessBuilder(
                        "reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid"
                ).redirectErrorStream(true).start();
                if (process.waitFor(1000, TimeUnit.MILLISECONDS)) {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (line.contains("MachineGuid")) {
                                String[] parts = line.trim().split("\\s+");
                                if (parts.length > 0) {
                                    return parts[parts.length - 1].trim();
                                }
                            }
                        }
                    }
                } else {
                    process.destroyForcibly();
                }
            } else {
                Path machineId = Path.of("/etc/machine-id");
                if (Files.exists(machineId)) {
                    return Files.readString(machineId, StandardCharsets.UTF_8).trim();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String safeProp(String key) {
        String val = System.getProperty(key);
        return val != null ? val : "";
    }

    private static String safeEnv(String key) {
        String val = System.getenv(key);
        return val != null ? val : "";
    }

    private static long bytesToLong(byte[] bytes) {
        return bytesToLong(bytes, 0);
    }

    private static long bytesToLong(byte[] bytes, int offset) {
        long value = 0L;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (bytes[offset + i] & 0xFFL);
        }
        return value;
    }

    private static String toHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        final char[] digits = "0123456789abcdef".toCharArray();
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = digits[v >>> 4];
            hexChars[i * 2 + 1] = digits[v & 0x0F];
        }
        return new String(hexChars);
    }

    private static byte[] fromHex(String hex) {
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            out[i / 2] = (byte) ((hi << 4) + lo);
        }
        return out;
    }
}
