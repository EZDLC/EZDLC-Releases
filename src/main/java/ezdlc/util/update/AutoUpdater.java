package ezdlc.util.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.UserProfile;
import ezdlc.modules.impl.misc.DiscordRPC;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AutoUpdater {

    public enum Status {
        IDLE,
        CHECKING,
        UP_TO_DATE,
        DOWNLOADING,
        UPDATE_READY
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(AutoUpdater.class);
    private static final String RELEASE_API_URL = "https://api.github.com/repos/EZDLC/EZDLC-Releases/releases/latest";
    private static final String EXPANDED_ASSETS_URL = "https://github.com/EZDLC/EZDLC-Releases/releases/expanded_assets/latest";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration API_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(5);
    private static final Pattern EXPANDED_JAR_PATTERN = Pattern.compile(
            "href=\"(/EZDLC/EZDLC-Releases/releases/download/[^\"]+\\.jar)\""
    );
    private static final Pattern SHA256_PATTERN = Pattern.compile("sha256:([0-9a-fA-F]{64})");

    private static volatile Status status = Status.IDLE;
    private static volatile String changelog = "";
    private static volatile String releaseTag = "";
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);
    private static final AtomicBoolean FALLBACK_DONE = new AtomicBoolean(false);
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final AtomicBoolean HOOK_REGISTERED = new AtomicBoolean(false);

    public static Status getStatus() {
        return status;
    }

    public static String getChangelog() {
        return changelog;
    }

    public static String getReleaseTag() {
        return releaseTag;
    }

    public static boolean isDevRole() {
        return ("Dev".equals(DiscordRPC.resolveRole()))
                || ("Tester".equals(DiscordRPC.resolveRole()));
    }

    private static boolean updateStatus(Status next) {
        if (isDevRole()) {
            status = Status.IDLE;
            return false;
        }
        status = next;
        return true;
    }

    public static void onDiscordReady() {
        FALLBACK_DONE.set(true);
        if (isDevRole()) {
            status = Status.IDLE;
            return;
        }
        if (status == Status.IDLE) {
            checkNow();
        }
    }

    public static void checkNow() {
        if (isDevRole()) {
            status = Status.IDLE;
            return;
        }
        if (status == Status.UPDATE_READY || status == Status.DOWNLOADING) {
            return;
        }
        if (!RUNNING.compareAndSet(false, true)) {
            return;
        }
        Thread worker = new Thread(AutoUpdater::runCheck, "EZDLC-AutoUpdater");
        worker.setDaemon(true);
        worker.start();
    }

    public static void scheduleFallback() {
        if (!STARTED.compareAndSet(false, true)) {
            return;
        }
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "EZDLC-AutoUpdater-Wait");
            t.setDaemon(true);
            return t;
        });
        scheduler.schedule(() -> {
            try {
                if (FALLBACK_DONE.compareAndSet(false, true)) {
                    checkNow();
                }
            } finally {
                scheduler.shutdown();
            }
        }, 4, TimeUnit.SECONDS);
    }

    private static void runCheck() {
        try {
            checkAndDownload();
        } finally {
            RUNNING.set(false);
        }
    }

    private static void checkAndDownload() {
        if (!updateStatus(Status.CHECKING)) {
            return;
        }

        Path modJar = resolveModJar();
        Path tempFile = modJar != null ? modJar.resolveSibling(modJar.getFileName().toString() + ".tmp") : null;

        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {
            ReleaseAsset asset = fetchLatestAsset(client);
            if (asset == null || asset.sha256() == null || asset.downloadUrl() == null) {
                status = Status.IDLE;
                return;
            }

            if (modJar == null) {
                updateStatus(Status.UP_TO_DATE);
                return;
            }

            Path updateFile = modJar.resolveSibling(modJar.getFileName().toString() + ".update");
            String localHash = sha256Hex(modJar);
            if (localHash == null) {
                status = Status.IDLE;
                return;
            }

            if (asset.sha256().equalsIgnoreCase(localHash)) {
                Files.deleteIfExists(updateFile);
                Files.deleteIfExists(tempFile);
                updateStatus(Status.UP_TO_DATE);
                return;
            }

            if (isDevRole()) {
                status = Status.IDLE;
                return;
            }

            if (Files.isRegularFile(updateFile)) {
                String existingUpdateHash = sha256Hex(updateFile);
                if (asset.sha256().equalsIgnoreCase(existingUpdateHash)) {
                    Files.deleteIfExists(tempFile);
                    registerReplaceHook(modJar, updateFile);
                    updateStatus(Status.UPDATE_READY);
                    return;
                }
            }

            if (!updateStatus(Status.DOWNLOADING)) {
                return;
            }

            if (!downloadWithRetry(client, asset, tempFile)) {
                status = Status.IDLE;
                return;
            }

            if (isDevRole()) {
                status = Status.IDLE;
                return;
            }

            Files.move(tempFile, updateFile, StandardCopyOption.REPLACE_EXISTING);
            registerReplaceHook(modJar, updateFile);
            if (!updateStatus(Status.UPDATE_READY)) {
                Files.deleteIfExists(updateFile);
            }
        } catch (Exception e) {
            LOGGER.warn("Auto-update check failed", e);
            status = Status.IDLE;
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static ReleaseAsset fetchLatestAsset(HttpClient client) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                HttpRequest apiRequest = HttpRequest.newBuilder()
                        .uri(URI.create(RELEASE_API_URL))
                        .timeout(API_TIMEOUT)
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "EZDLC-Updater")
                        .GET()
                        .build();

                HttpResponse<String> apiResponse = client.send(apiRequest, HttpResponse.BodyHandlers.ofString());
                if (apiResponse.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(apiResponse.body()).getAsJsonObject();
                    if (root.has("tag_name") && !root.get("tag_name").isJsonNull()) {
                        releaseTag = root.get("tag_name").getAsString().trim();
                    }
                    if (root.has("body") && !root.get("body").isJsonNull()) {
                        changelog = root.get("body").getAsString().replace("\r\n", "\n").trim();
                    }
                    ReleaseAsset asset = parseLatestJarAsset(root);
                    if (asset != null && asset.sha256() != null && asset.downloadUrl() != null) {
                        return asset;
                    }
                } else {
                    LOGGER.warn("GitHub API returned status {}", apiResponse.statusCode());
                    if (apiResponse.statusCode() == 403 || apiResponse.statusCode() == 429) {
                        break;
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("GitHub API request attempt {} failed: {}", attempt, e.toString());
            }

            if (attempt < 2) {
                sleepQuietly(1500L);
            }
        }

        return fetchFromExpandedAssets(client);
    }

    private static ReleaseAsset fetchFromExpandedAssets(HttpClient client) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(EXPANDED_ASSETS_URL))
                    .timeout(API_TIMEOUT)
                    .header("User-Agent", "EZDLC-Updater")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOGGER.warn("Fallback release check returned status {}", response.statusCode());
                return null;
            }
            return parseExpandedAssetsHtml(response.body());
        } catch (Exception e) {
            LOGGER.warn("Fallback release check failed: {}", e.toString());
            return null;
        }
    }

    private static ReleaseAsset parseExpandedAssetsHtml(String html) {
        Matcher hrefMatcher = EXPANDED_JAR_PATTERN.matcher(html);
        ReleaseAsset fallback = null;
        while (hrefMatcher.find()) {
            String href = hrefMatcher.group(1);
            int searchEnd = Math.min(html.length(), hrefMatcher.end() + 2500);
            int liEnd = html.indexOf("</li>", hrefMatcher.end());
            if (liEnd > hrefMatcher.end() && liEnd < searchEnd) {
                searchEnd = liEnd;
            }
            Matcher shaMatcher = SHA256_PATTERN.matcher(html.substring(hrefMatcher.end(), searchEnd));
            String sha256 = shaMatcher.find() ? shaMatcher.group(1).toLowerCase(Locale.ROOT) : null;
            if (sha256 == null) {
                continue;
            }
            ReleaseAsset candidate = new ReleaseAsset("https://github.com" + href, sha256);
            if (href.toLowerCase(Locale.ROOT).endsWith("/ezdlc.jar")) {
                return candidate;
            }
            if (fallback == null) {
                fallback = candidate;
            }
        }
        return fallback;
    }

    private static boolean downloadWithRetry(HttpClient client, ReleaseAsset asset, Path tempFile) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                if (isDevRole()) {
                    return false;
                }
                Files.deleteIfExists(tempFile);
                HttpRequest downloadRequest = HttpRequest.newBuilder()
                        .uri(URI.create(asset.downloadUrl()))
                        .timeout(DOWNLOAD_TIMEOUT)
                        .header("User-Agent", "EZDLC-Updater")
                        .GET()
                        .build();

                HttpResponse<Path> downloadResponse = client.send(downloadRequest, HttpResponse.BodyHandlers.ofFile(tempFile));
                if (downloadResponse.statusCode() != 200) {
                    LOGGER.warn("Update download attempt {} returned status {}", attempt, downloadResponse.statusCode());
                } else {
                    String downloadedHash = sha256Hex(tempFile);
                    if (asset.sha256().equalsIgnoreCase(downloadedHash)) {
                        return true;
                    }
                    LOGGER.warn("Downloaded update SHA-256 mismatch on attempt {}", attempt);
                }
            } catch (Exception e) {
                LOGGER.warn("Update download attempt {} failed: {}", attempt, e.toString());
            }

            if (attempt < 2) {
                sleepQuietly(1500L);
            }
        }
        return false;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Path resolveModJar() {
        Optional<ModContainer> containerOpt = FabricLoader.getInstance().getModContainer("ezdlc");
        if (containerOpt.isEmpty()) {
            return null;
        }
        for (Path path : containerOpt.get().getOrigin().getPaths()) {
            if (Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                return path;
            }
        }
        return null;
    }

    private static ReleaseAsset parseLatestJarAsset(JsonObject root) {
        if (!root.has("assets") || !root.get("assets").isJsonArray()) {
            return null;
        }

        JsonArray assets = root.getAsJsonArray("assets");
        ReleaseAsset fallback = null;

        for (JsonElement element : assets) {
            if (!element.isJsonObject()) continue;
            JsonObject obj = element.getAsJsonObject();

            String name = obj.has("name") && !obj.get("name").isJsonNull() ? obj.get("name").getAsString() : "";
            if (!name.toLowerCase(Locale.ROOT).endsWith(".jar")) continue;

            String url = obj.has("browser_download_url") && !obj.get("browser_download_url").isJsonNull()
                    ? obj.get("browser_download_url").getAsString()
                    : null;
            String digest = obj.has("digest") && !obj.get("digest").isJsonNull()
                    ? obj.get("digest").getAsString()
                    : null;

            String sha256 = null;
            if (digest != null && digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
                sha256 = digest.substring("sha256:".length()).trim();
            }

            ReleaseAsset candidate = new ReleaseAsset(url, sha256);
            if ("EZDLC.jar".equalsIgnoreCase(name)) {
                return candidate;
            }
            if (fallback == null) {
                fallback = candidate;
            }
        }

        return fallback;
    }

    private static String sha256Hex(Path file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            try (InputStream in = Files.newInputStream(file)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            byte[] hash = digest.digest();
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (IOException | NoSuchAlgorithmException e) {
            return null;
        }
    }

    private static void registerReplaceHook(Path targetJar, Path updateFile) {
        if (!HOOK_REGISTERED.compareAndSet(false, true)) {
            return;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (isDevRole()) {
                return;
            }
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                launchWindowsReplacer(targetJar, updateFile);
            } else {
                try {
                    Files.move(updateFile, targetJar, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    LOGGER.warn("Failed to apply update on exit", e);
                }
            }
        }, "EZDLC-Update-Applier"));
    }

    private static void launchWindowsReplacer(Path targetJar, Path updateFile) {
        long pid = ProcessHandle.current().pid();
        String src = updateFile.toAbsolutePath().normalize().toString().replace("'", "''");
        String dst = targetJar.toAbsolutePath().normalize().toString().replace("'", "''");

        String ps = "try { Wait-Process -Id " + pid + " -Timeout 60 -ErrorAction SilentlyContinue } catch {}; "
                + "for ($i = 0; $i -lt 160; $i++) { "
                + "if ($i -gt 0) { Start-Sleep -Milliseconds 250 }; "
                + "if (-not (Test-Path -LiteralPath '" + src + "')) { break }; "
                + "try { "
                + "if (Test-Path -LiteralPath '" + dst + "') { "
                + "$item = Get-Item -LiteralPath '" + dst + "' -Force -ErrorAction SilentlyContinue; "
                + "if ($item -and ($item.Attributes -band [IO.FileAttributes]::ReadOnly)) { "
                + "$item.Attributes = $item.Attributes -bxor [IO.FileAttributes]::ReadOnly "
                + "} "
                + "}; "
                + "Move-Item -LiteralPath '" + src + "' -Destination '" + dst + "' -Force -ErrorAction Stop; "
                + "break "
                + "} catch {} "
                + "}";

        String encoded = Base64.getEncoder().encodeToString(ps.getBytes(StandardCharsets.UTF_16LE));

        String powershell = "powershell.exe";
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null && !systemRoot.isEmpty()) {
            Path candidate = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            if (Files.isRegularFile(candidate)) {
                powershell = candidate.toString();
            }
        }

        ProcessBuilder pb = new ProcessBuilder(powershell, "-NoProfile", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
                .redirectInput(ProcessBuilder.Redirect.from(new File("NUL")))
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        String tmpDir = System.getProperty("java.io.tmpdir");
        if (tmpDir != null && !tmpDir.isEmpty()) {
            File dir = new File(tmpDir);
            if (dir.isDirectory()) {
                pb.directory(dir);
            }
        }

        try {
            pb.start();
        } catch (IOException e) {
            LOGGER.warn("Failed to launch Windows update replacer", e);
        }
    }

    private record ReleaseAsset(String downloadUrl, String sha256) {
    }
}
