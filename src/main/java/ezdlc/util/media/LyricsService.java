package ezdlc.util.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LyricsService {

    public static final LyricsService INSTANCE = new LyricsService();

    public enum Status {
        IDLE,
        LOADING,
        FOUND,
        NOT_FOUND,
        ERROR
    }

    public static final class LyricLine {
        public final long startMs;
        public final String text;

        public LyricLine(long startMs, String text) {
            this.startMs = startMs;
            this.text = text;
        }
    }

    private static final class FetchResult {
        final String lrc;
        final boolean hadNetworkError;

        FetchResult(String lrc, boolean hadNetworkError) {
            this.lrc = lrc;
            this.hadNetworkError = hadNetworkError;
        }
    }

    private static final String USER_AGENT = "ezdlc-music/1.0 (https://github.com/ezdlc)";
    private static final String NETEASE_COOKIE = "os=pc; NMTID=00OAVK3xqDG726ITU6jopU6jF2yMk0AAAGCO8l1BA";
    private static final long LEAD_TIME_MS = 200L;

    private static final Pattern TIME_TAG = Pattern.compile("\\[(\\d{1,2}):(\\d{1,2}(?:[.:]\\d{1,3})?)]");
    private static final Pattern INLINE_TIME_TAG = Pattern.compile("<\\d{1,2}:\\d{1,2}(?:[.:]\\d{1,3})?>");
    private static final Pattern OFFSET_TAG = Pattern.compile("(?i)^\\[offset:\\s*([+-]?\\d+)\\]");
    private static final Pattern SUFFIX_BRACKETS = Pattern.compile("(?i)\\s*[\\[(][^\\])]*[\\])]\\s*$");
    private static final Pattern SUFFIX_TOPIC = Pattern.compile("(?i)\\s*-\\s*(topic|vevo|audio|video|lyrics|official)\\s*$");
    private static final Pattern SUFFIX_VIDEO = Pattern.compile("(?i)\\s*[-|/]\\s*(?:official\\s+)?(?:music\\s+)?(?:video|audio|visualizer|lyric\\s+video|lyrics|hd|4k)\\s*$");
    private static final Pattern FEAT_PART = Pattern.compile("(?i)\\s*(?:\\(feat\\.?[^)]*\\)|\\(ft\\.?[^)]*\\)|\\bfeat\\.?\\s+[^\\(\\[-]+|\\bft\\.?\\s+[^\\(\\[-]+)\\s*");
    private static final Pattern EXTRA_SPACE = Pattern.compile("\\s{2,}");

    private static final Pattern[] CREDIT_PATTERNS = new Pattern[] {
            Pattern.compile("(?i)^(written|produced|composed|lyrics|music|arranged|mixed|mastered|recorded|vocals|acoustic|electric|guitar|bass|drums|piano|keys|strings)\\s*by\\b"),
            Pattern.compile("(?i)^(composer|lyricist|producer|arranger|mixing|mastering|recording|author|artist|vocals?)\\s*[:：]"),
            Pattern.compile("(?i)^(автор слов|автор музыки|автор|слова|текст песни|текст|музыка|бит|сведение|мастеринг|запись|продакшн|вокал)\\s*[:：]"),
            Pattern.compile("(?i)^.*(作词|作曲|编曲|制作|录音|混音|吉他|贝斯|鼓|弦乐|合唱|母带|监制|企划|统筹|出品|发行|纯音乐|请欣赏|著作权|qq音乐|网易云|kugou).*$")
    };

    private final Map<String, List<LyricLine>> cache = Collections.synchronizedMap(
            new LinkedHashMap<String, List<LyricLine>>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<LyricLine>> eldest) {
                    return size() > 50;
                }
            }
    );

    private final ExecutorService fetchPool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ezdlc-lyrics-fetch");
        t.setDaemon(true);
        return t;
    });

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .executor(fetchPool)
            .build();

    private final AtomicLong fetchSeq = new AtomicLong(0L);
    private volatile List<LyricLine> lines = Collections.emptyList();
    private volatile String currentKey = "";
    private volatile long currentDurMs = 0L;
    private volatile Status currentStatus = Status.IDLE;

    private LyricsService() {
    }

    public void request(String track, String artist, long durationMs) {
        String rawTrack = track == null ? "" : track.trim();
        String rawArtist = artist == null ? "" : artist.trim();
        if (rawTrack.isEmpty() && rawArtist.isEmpty()) {
            return;
        }

        if ((rawArtist.isEmpty() || isBrowserNoise(rawArtist)) && (rawTrack.contains(" - ") || rawTrack.contains(" — "))) {
            String[] parts = rawTrack.split("\\s+[-—]\\s+", 2);
            rawArtist = parts[0];
            rawTrack = parts[1];
        } else if (isBrowserNoise(rawArtist)) {
            rawArtist = "";
        }

        String reqArtist = cleanArtist(rawArtist);
        String reqTrack = cleanTitle(rawTrack);

        if (!reqArtist.isEmpty()) {
            String lowerArtist = reqArtist.toLowerCase();
            String lowerTrack = reqTrack.toLowerCase();
            if (lowerTrack.startsWith(lowerArtist + " - ")) {
                reqTrack = reqTrack.substring(lowerArtist.length() + 3).trim();
            } else if (lowerTrack.startsWith(lowerArtist + " — ")) {
                reqTrack = reqTrack.substring(lowerArtist.length() + 3).trim();
            }
        }

        if (reqTrack.isEmpty() && reqArtist.isEmpty()) {
            return;
        }

        String key = (reqTrack + "|" + reqArtist).toLowerCase();
        boolean durRefined = key.equals(this.currentKey)
                && this.currentDurMs <= 0L
                && durationMs > 0L
                && this.currentStatus != Status.FOUND;

        if (key.equals(this.currentKey) && !durRefined) {
            return;
        }

        this.currentKey = key;
        this.currentDurMs = durationMs;

        List<LyricLine> cached = this.cache.get(key);
        if (cached != null && !durRefined) {
            this.lines = cached;
            this.currentStatus = cached.isEmpty() ? Status.NOT_FOUND : Status.FOUND;
            return;
        }

        this.lines = Collections.emptyList();
        this.currentStatus = Status.LOADING;

        long seq = this.fetchSeq.incrementAndGet();
        String fetchTrack = reqTrack;
        String fetchArtist = reqArtist;

        this.fetchPool.submit(() -> {
            if (seq != this.fetchSeq.get()) {
                return;
            }
            try {
                FetchResult result = fetchSyncedLrc(fetchTrack, fetchArtist, durationMs, this.fetchPool, this.httpClient);
                if (seq != this.fetchSeq.get()) {
                    return;
                }
                List<LyricLine> parsed = Collections.emptyList();
                if (result.lrc != null && !result.lrc.isBlank()) {
                    parsed = parseLrc(result.lrc, fetchTrack, fetchArtist);
                }
                if (seq == this.fetchSeq.get()) {
                    this.lines = parsed;
                    if (!parsed.isEmpty()) {
                        this.currentStatus = Status.FOUND;
                        this.cache.put(key, parsed);
                    } else if (result.hadNetworkError) {
                        this.currentStatus = Status.ERROR;
                    } else {
                        this.currentStatus = Status.NOT_FOUND;
                        this.cache.put(key, parsed);
                    }
                }
            } catch (Throwable ignored) {
                if (seq == this.fetchSeq.get()) {
                    this.currentStatus = Status.ERROR;
                }
            }
        });
    }

    public int indexFor(long posMs) {
        return indexFor(posMs, LEAD_TIME_MS);
    }

    public int indexFor(long posMs, long leadMs) {
        List<LyricLine> currentLines = this.lines;
        int size = currentLines.size();
        if (size == 0) {
            return -1;
        }
        long effectivePos = posMs + leadMs;
        if (effectivePos < currentLines.get(0).startMs) {
            return -1;
        }
        int lo = 0;
        int hi = size - 1;
        int idx = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (currentLines.get(mid).startMs <= effectivePos) {
                idx = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return idx;
    }

    public List<LyricLine> lines() {
        return this.lines;
    }

    public Status status() {
        return this.currentStatus;
    }

    public boolean hasLyrics() {
        return !this.lines.isEmpty();
    }

    public String lineText(int index) {
        List<LyricLine> currentLines = this.lines;
        if (index < 0 || index >= currentLines.size()) {
            return "";
        }
        return currentLines.get(index).text;
    }

    private static FetchResult fetchSyncedLrc(String track, String artist, long durationMs,
                                              ExecutorService pool, HttpClient client) {
        CompletableFuture<FetchResult> lrclib = CompletableFuture.supplyAsync(
                () -> fetchFromLrclib(track, artist, durationMs, client),
                pool
        );
        CompletableFuture<FetchResult> kugou = CompletableFuture.supplyAsync(
                () -> fetchFromKugou(track, artist, durationMs, client),
                pool
        );

        boolean hadError = false;
        String lrc = null;

        try {
            FetchResult r = lrclib.get(2200, TimeUnit.MILLISECONDS);
            if (r != null) {
                lrc = r.lrc;
                hadError |= r.hadNetworkError;
            }
        } catch (Throwable ignored) {
            hadError = true;
        }

        if (lrc == null || lrc.isBlank()) {
            try {
                FetchResult r = kugou.get(1800, TimeUnit.MILLISECONDS);
                if (r != null) {
                    lrc = r.lrc;
                    hadError |= r.hadNetworkError;
                }
            } catch (Throwable ignored) {
                hadError = true;
            }
        }

        if (lrc == null || lrc.isBlank()) {
            FetchResult r = fetchFromNetEase(track, artist, durationMs, client);
            if (r != null) {
                lrc = r.lrc;
                hadError |= r.hadNetworkError;
            }
        }

        return new FetchResult(lrc, hadError);
    }

    private static int scoreCandidate(String wantTrack, String wantArtist, long wantDurMs,
                                      String gotTrack, String gotArtist, long gotDurMs,
                                      boolean hasSynced) {
        int score = 0;
        if (!hasSynced) {
            score += 60_000;
        }

        if (wantDurMs > 0L && gotDurMs > 0L) {
            long diff = Math.abs(gotDurMs - wantDurMs);
            if (diff <= 3_500L) {
                score += 0;
            } else if (diff <= 7_000L) {
                score += 20_000;
            } else if (diff <= 15_000L) {
                score += 60_000;
            } else {
                score += 150_000;
            }
        }

        String normGotTrack = normalize(gotTrack);
        String normWantTrack = normalize(wantTrack);
        String normGotArtist = normalize(gotArtist);
        String normWantArtist = normalize(wantArtist);

        String[] noiseTags = {
                "remix", "cover", "acappella", "instrumental", "karaoke", "dj",
                "sped up", "slowed", "reverb", "nightcore", "live", "acoustic", "8d", "mashup"
        };
        for (String noise : noiseTags) {
            if (normGotTrack.contains(noise) && !normWantTrack.contains(noise)) {
                score += 60_000;
            }
        }

        if (!normWantTrack.isEmpty()) {
            if (normGotTrack.equals(normWantTrack)) {
                score += 0;
            } else if (normGotTrack.contains(normWantTrack) || normWantTrack.contains(normGotTrack)) {
                score += 5_000;
            } else {
                score += 50_000;
            }
        }

        if (!normWantArtist.isEmpty()) {
            if (normGotArtist.equals(normWantArtist)) {
                score += 0;
            } else if (normGotArtist.contains(normWantArtist) || normWantArtist.contains(normGotArtist)) {
                score += 5_000;
            } else {
                score += wantDurMs > 0L ? 50_000 : 80_000;
            }
        }

        return score;
    }

    private static boolean hasSyncedTimestamps(String lrc) {
        return lrc != null && !lrc.isBlank() && TIME_TAG.matcher(lrc).find();
    }

    private static FetchResult fetchFromLrclib(String track, String artist, long durationMs, HttpClient client) {
        boolean hadError = false;
        try {
            if (!artist.isEmpty() && !track.isEmpty()) {
                StringBuilder getUrl = new StringBuilder("https://lrclib.net/api/get?track_name=")
                        .append(URLEncoder.encode(track, StandardCharsets.UTF_8))
                        .append("&artist_name=")
                        .append(URLEncoder.encode(artist, StandardCharsets.UTF_8));
                if (durationMs > 0L) {
                    getUrl.append("&duration=").append(Math.round(durationMs / 1000.0d));
                }
                HttpOutcome getOutcome = httpGet(client, getUrl.toString(), USER_AGENT, null, null);
                hadError |= getOutcome.networkError;
                if (getOutcome.body != null) {
                    JsonElement root = JsonParser.parseString(getOutcome.body);
                    if (root.isJsonObject()) {
                        JsonObject o = root.getAsJsonObject();
                        boolean instrumental = o.has("instrumental") && !o.get("instrumental").isJsonNull()
                                && o.get("instrumental").getAsBoolean();
                        String synced = str(o, "syncedLyrics");
                        if (!instrumental && hasSyncedTimestamps(synced)) {
                            return new FetchResult(synced, false);
                        }
                    }
                }
            }

            String url;
            if (!artist.isEmpty()) {
                url = "https://lrclib.net/api/search?track_name="
                        + URLEncoder.encode(track, StandardCharsets.UTF_8)
                        + "&artist_name=" + URLEncoder.encode(artist, StandardCharsets.UTF_8);
            } else {
                url = "https://lrclib.net/api/search?q="
                        + URLEncoder.encode(track, StandardCharsets.UTF_8);
            }
            HttpOutcome outcome = httpGet(client, url, USER_AGENT, null, null);
            hadError |= outcome.networkError;
            String body = outcome.body;
            if ((body == null || body.equals("[]")) && !artist.isEmpty()) {
                String fallbackUrl = "https://lrclib.net/api/search?q="
                        + URLEncoder.encode(track + " " + artist, StandardCharsets.UTF_8);
                HttpOutcome fbOutcome = httpGet(client, fallbackUrl, USER_AGENT, null, null);
                hadError |= fbOutcome.networkError;
                body = fbOutcome.body;
            }
            if (body == null || body.isBlank()) {
                return new FetchResult(null, hadError);
            }
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonArray()) {
                return new FetchResult(null, hadError);
            }
            JsonArray arr = root.getAsJsonArray();
            String bestSynced = null;
            int bestScore = Integer.MAX_VALUE;
            for (JsonElement e : arr) {
                if (e == null || !e.isJsonObject()) {
                    continue;
                }
                JsonObject o = e.getAsJsonObject();
                if (o.has("instrumental") && !o.get("instrumental").isJsonNull()
                        && o.get("instrumental").getAsBoolean()) {
                    continue;
                }
                String synced = str(o, "syncedLyrics");
                if (!hasSyncedTimestamps(synced)) {
                    continue;
                }
                String candTrack = str(o, "trackName");
                String candArtist = str(o, "artistName");
                long candDur = 0L;
                if (o.has("duration") && !o.get("duration").isJsonNull()) {
                    candDur = Math.round(o.get("duration").getAsDouble() * 1000.0d);
                }
                int score = scoreCandidate(track, artist, durationMs, candTrack, candArtist, candDur, true);
                if (score < bestScore) {
                    bestScore = score;
                    bestSynced = synced;
                }
            }
            if (bestScore <= 55_000) {
                return new FetchResult(bestSynced, false);
            }
        } catch (Throwable ignored) {
            hadError = true;
        }
        return new FetchResult(null, hadError);
    }

    private static FetchResult fetchFromKugou(String track, String artist, long durationMs, HttpClient client) {
        boolean hadError = false;
        try {
            String query = (track + " " + artist).trim();
            if (query.isEmpty()) {
                return new FetchResult(null, false);
            }
            String searchUrl = "http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword="
                    + URLEncoder.encode(query, StandardCharsets.UTF_8)
                    + "&page=1&pagesize=10";
            HttpOutcome searchOutcome = httpGet(client, searchUrl, USER_AGENT, null, null);
            hadError |= searchOutcome.networkError;
            String searchBody = searchOutcome.body;
            if (searchBody == null) {
                return new FetchResult(null, hadError);
            }

            JsonObject searchJson = JsonParser.parseString(searchBody).getAsJsonObject();
            JsonObject dataObj = searchJson.getAsJsonObject("data");
            if (dataObj == null || !dataObj.has("info")) {
                return new FetchResult(null, hadError);
            }
            JsonArray infoArr = dataObj.getAsJsonArray("info");
            if (infoArr == null || infoArr.isEmpty()) {
                return new FetchResult(null, hadError);
            }

            List<Map.Entry<Integer, JsonObject>> ranked = new ArrayList<>();
            for (int i = 0; i < infoArr.size(); i++) {
                JsonObject song = infoArr.get(i).getAsJsonObject();
                String hash = str(song, "hash");
                if (hash.isEmpty()) {
                    continue;
                }
                String candTrack = str(song, "songname");
                String candArtist = str(song, "singername");
                long candDur = 0L;
                if (song.has("duration") && !song.get("duration").isJsonNull()) {
                    candDur = song.get("duration").getAsLong() * 1000L;
                }
                int score = scoreCandidate(track, artist, durationMs, candTrack, candArtist, candDur, true);
                if (score <= 55_000) {
                    ranked.add(Map.entry(score, song));
                }
            }
            ranked.sort(Comparator.comparingInt(Map.Entry::getKey));

            int tried = 0;
            for (Map.Entry<Integer, JsonObject> entry : ranked) {
                if (tried >= 2) {
                    break;
                }
                tried++;
                JsonObject song = entry.getValue();
                String hash = str(song, "hash");
                long candDur = song.has("duration") && !song.get("duration").isJsonNull()
                        ? song.get("duration").getAsLong() * 1000L
                        : 0L;
                String candUrl = "http://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword="
                        + URLEncoder.encode(query, StandardCharsets.UTF_8)
                        + "&duration=" + candDur + "&hash=" + hash;
                HttpOutcome candOutcome = httpGet(client, candUrl, USER_AGENT, null, null);
                hadError |= candOutcome.networkError;
                if (candOutcome.body == null) {
                    continue;
                }

                JsonObject candJson = JsonParser.parseString(candOutcome.body).getAsJsonObject();
                if (!candJson.has("candidates")) {
                    continue;
                }
                JsonArray cands = candJson.getAsJsonArray("candidates");
                if (cands.isEmpty()) {
                    continue;
                }

                JsonObject firstCand = cands.get(0).getAsJsonObject();
                String id = str(firstCand, "id");
                String accesskey = str(firstCand, "accesskey");
                if (id.isEmpty() || accesskey.isEmpty()) {
                    continue;
                }

                String dlUrl = "http://lyrics.kugou.com/download?ver=1&client=pc&id=" + id
                        + "&accesskey=" + accesskey + "&fmt=lrc&charset=utf8";
                HttpOutcome dlOutcome = httpGet(client, dlUrl, USER_AGENT, null, null);
                hadError |= dlOutcome.networkError;
                if (dlOutcome.body == null) {
                    continue;
                }

                JsonObject dlJson = JsonParser.parseString(dlOutcome.body).getAsJsonObject();
                String base64Content = str(dlJson, "content");
                if (!base64Content.isEmpty()) {
                    byte[] decoded = Base64.getDecoder().decode(base64Content);
                    String lrc = new String(decoded, StandardCharsets.UTF_8);
                    if (hasSyncedTimestamps(lrc)) {
                        return new FetchResult(lrc, false);
                    }
                }
            }
        } catch (Throwable ignored) {
            hadError = true;
        }
        return new FetchResult(null, hadError);
    }

    private static FetchResult fetchFromNetEase(String track, String artist, long durationMs, HttpClient client) {
        boolean hadError = false;
        try {
            String query = (track + " " + artist).trim();
            if (query.isEmpty()) {
                return new FetchResult(null, false);
            }
            String searchUrl = "https://music.163.com/api/search/pc?limit=10&type=1&offset=0&s="
                    + URLEncoder.encode(query, StandardCharsets.UTF_8);
            HttpOutcome searchOutcome = httpGet(client, searchUrl, USER_AGENT, "https://music.163.com", NETEASE_COOKIE);
            hadError |= searchOutcome.networkError;
            String searchBody = searchOutcome.body;
            if (searchBody == null) {
                return new FetchResult(null, hadError);
            }

            JsonObject searchJson = JsonParser.parseString(searchBody).getAsJsonObject();
            if (!searchJson.has("result") || searchJson.get("result").isJsonNull()) {
                return new FetchResult(null, hadError);
            }
            JsonObject result = searchJson.getAsJsonObject("result");
            if (!result.has("songs") || !result.get("songs").isJsonArray()) {
                return new FetchResult(null, hadError);
            }
            JsonArray songs = result.getAsJsonArray("songs");
            if (songs.isEmpty()) {
                return new FetchResult(null, hadError);
            }

            List<Map.Entry<Integer, JsonObject>> ranked = new ArrayList<>();
            for (int i = 0; i < songs.size(); i++) {
                JsonObject song = songs.get(i).getAsJsonObject();
                String candTrack = str(song, "name");
                StringBuilder artSb = new StringBuilder();
                if (song.has("artists") && song.get("artists").isJsonArray()) {
                    JsonArray arts = song.getAsJsonArray("artists");
                    for (int j = 0; j < arts.size(); j++) {
                        if (j > 0) artSb.append(" ");
                        artSb.append(str(arts.get(j).getAsJsonObject(), "name"));
                    }
                }
                String candArtist = artSb.toString();
                long candDur = 0L;
                if (song.has("duration") && !song.get("duration").isJsonNull()) {
                    candDur = song.get("duration").getAsLong();
                }
                int score = scoreCandidate(track, artist, durationMs, candTrack, candArtist, candDur, true);
                if (score <= 55_000) {
                    ranked.add(Map.entry(score, song));
                }
            }
            ranked.sort(Comparator.comparingInt(Map.Entry::getKey));

            int tried = 0;
            for (Map.Entry<Integer, JsonObject> entry : ranked) {
                if (tried >= 3) {
                    break;
                }
                tried++;
                JsonObject song = entry.getValue();
                long songId = song.get("id").getAsLong();
                String lyricUrl = "https://music.163.com/api/song/lyric?id=" + songId + "&lv=1&kv=1&tv=-1";
                HttpOutcome lyricOutcome = httpGet(client, lyricUrl, USER_AGENT, "https://music.163.com", NETEASE_COOKIE);
                hadError |= lyricOutcome.networkError;
                if (lyricOutcome.body == null) {
                    continue;
                }

                JsonObject lyricJson = JsonParser.parseString(lyricOutcome.body).getAsJsonObject();
                if (lyricJson.has("lrc") && lyricJson.get("lrc").isJsonObject()) {
                    JsonObject lrcObj = lyricJson.getAsJsonObject("lrc");
                    String lrc = str(lrcObj, "lyric");
                    if (hasSyncedTimestamps(lrc)) {
                        return new FetchResult(lrc, false);
                    }
                }
            }
        } catch (Throwable ignored) {
            hadError = true;
        }
        return new FetchResult(null, hadError);
    }

    private static boolean isBrowserNoise(String artist) {
        if (artist == null) {
            return true;
        }
        String a = artist.toLowerCase();
        return a.contains("chrome") || a.contains("edge") || a.contains("opera")
                || a.contains("firefox") || a.contains("brave") || a.contains("yandex")
                || a.contains("browser") || a.contains("youtube")
                || a.contains("soundcloud") || a.contains("spotify") || a.equals("vk");
    }

    private static String cleanTitle(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        s = FEAT_PART.matcher(s).replaceAll(" ");
        String prev;
        do {
            prev = s;
            s = SUFFIX_BRACKETS.matcher(s).replaceAll(" ");
            s = SUFFIX_TOPIC.matcher(s).replaceAll(" ");
            s = SUFFIX_VIDEO.matcher(s).replaceAll(" ");
        } while (!s.equals(prev));
        s = EXTRA_SPACE.matcher(s).replaceAll(" ");
        return s.trim();
    }

    private static String cleanArtist(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        s = SUFFIX_TOPIC.matcher(s).replaceAll(" ");
        s = SUFFIX_BRACKETS.matcher(s).replaceAll(" ");
        s = EXTRA_SPACE.matcher(s).replaceAll(" ");
        return s.trim();
    }

    private static final class HttpOutcome {
        final String body;
        final boolean networkError;

        HttpOutcome(String body, boolean networkError) {
            this.body = body;
            this.networkError = networkError;
        }
    }

    private static HttpOutcome httpGet(HttpClient client, String url, String userAgent, String referer, String cookie) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(3))
                    .GET();
            if (userAgent != null) {
                builder.header("User-Agent", userAgent);
            }
            if (referer != null) {
                builder.header("Referer", referer);
            }
            if (cookie != null) {
                builder.header("Cookie", cookie);
            }
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int code = response.statusCode();
            if (code == 404) {
                return new HttpOutcome(null, false);
            }
            if (code != 200) {
                return new HttpOutcome(null, code >= 500 || code == 429);
            }
            String body = response.body();
            return new HttpOutcome(body == null || body.isBlank() ? null : body, false);
        } catch (Throwable ignored) {
            return new HttpOutcome(null, true);
        }
    }

    private static boolean isCreditLine(String text, long startMs, String track, String artist) {
        if (text == null || text.isBlank()) {
            return true;
        }
        String trimmed = text.trim();
        for (Pattern p : CREDIT_PATTERNS) {
            if (p.matcher(trimmed).find()) {
                return true;
            }
        }
        if (startMs <= 3000) {
            String lower = trimmed.toLowerCase();
            if (lower.equals(track.toLowerCase()) || lower.equals(artist.toLowerCase())) {
                return true;
            }
            if (lower.contains(" - ") || lower.contains(" — ")) {
                String normTrack = normalize(track);
                String normText = normalize(trimmed);
                if (!normTrack.isEmpty() && normText.contains(normTrack)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.toLowerCase()
                .replaceAll("[^a-zа-яё0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static List<LyricLine> parseLrc(String lrc, String track, String artist) {
        List<LyricLine> out = new ArrayList<>();
        long offsetMs = 0L;
        String[] rawLines = lrc.split("\\r?\\n|\\r");
        for (String rawLine : rawLines) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            Matcher om = OFFSET_TAG.matcher(line);
            if (om.find()) {
                try {
                    offsetMs = Long.parseLong(om.group(1));
                } catch (Throwable ignored) {
                }
                continue;
            }
            Matcher m = TIME_TAG.matcher(line);
            List<Long> times = new ArrayList<>(2);
            int lastEnd = 0;
            while (m.find()) {
                long ms = parseTime(m.group(1), m.group(2));
                times.add(ms);
                lastEnd = m.end();
            }
            if (times.isEmpty()) {
                continue;
            }
            String text = INLINE_TIME_TAG.matcher(line.substring(lastEnd)).replaceAll("").trim();
            if (text.isEmpty() || isCreditLine(text, times.get(0), track, artist)) {
                continue;
            }
            for (long t : times) {
                long adjusted = Math.max(0L, t - offsetMs);
                out.add(new LyricLine(adjusted, text));
            }
        }
        out.sort(Comparator.comparingLong(l -> l.startMs));
        return out;
    }

    private static long parseTime(String minPart, String secPart) {
        long minutes = Long.parseLong(minPart);
        String s = secPart.replace('.', ':');
        String[] parts = s.split(":");
        long seconds = Long.parseLong(parts[0]);
        long millis = 0L;
        if (parts.length > 1 && !parts[1].isEmpty()) {
            String d = parts[1];
            millis = Long.parseLong(d);
            if (d.length() == 1) {
                millis *= 100L;
            } else if (d.length() == 2) {
                millis *= 10L;
            }
        }
        return (minutes * 60L + seconds) * 1000L + millis;
    }

    private static String str(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) {
            return "";
        }
        try {
            return o.get(key).getAsString();
        } catch (Throwable t) {
            return "";
        }
    }
}
