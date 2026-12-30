package ezdlc.util.media;

public final class MediaInfo {

    public static final MediaInfo EMPTY =
            new MediaInfo(false, "", "", "", "STOPPED", 0L, 0L, "", 0);

    public final boolean ok;
    public final String title;
    public final String artist;
    public final String album;
    public final String status;
    public final long posMs;
    public final long durMs;
    public final String app;
    public final int artSeq;
    public final long sampleNano;

    public MediaInfo(boolean ok, String title, String artist, String album,
                     String status, long posMs, long durMs, String app, int artSeq) {
        this(ok, title, artist, album, status, posMs, durMs, app, artSeq, System.nanoTime());
    }

    public MediaInfo(boolean ok, String title, String artist, String album,
                     String status, long posMs, long durMs, String app, int artSeq, long sampleNano) {
        this.ok = ok;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        this.album = album == null ? "" : album;
        this.status = status == null ? "STOPPED" : status;
        this.posMs = posMs;
        this.durMs = durMs;
        this.app = app == null ? "" : app;
        this.artSeq = artSeq;
        this.sampleNano = sampleNano;
    }

    public boolean playing() {
        return ok && status != null && status.trim().equalsIgnoreCase("playing");
    }

    public boolean hasTrack() {
        return ok && (!title.isEmpty() || !artist.isEmpty());
    }

    public long livePosMs() {
        if (!ok) return 0L;
        long p = posMs;
        if (playing()) {
            p += (System.nanoTime() - sampleNano) / 1_000_000L;
        }
        if (durMs > 0L) {
            p = Math.max(0L, Math.min(p, durMs));
        }
        return p;
    }

    public float progress() {
        if (durMs <= 0L) return 0f;
        return Math.max(0f, Math.min(1f, livePosMs() / (float) durMs));
    }

    public String sourceName() {
        if (app == null || app.isEmpty()) return "";
        String s = app;
        int slash = Math.max(s.lastIndexOf('\\'), s.lastIndexOf('/'));
        if (slash >= 0 && slash < s.length() - 1) s = s.substring(slash + 1);
        int bang = s.indexOf('!');
        if (bang > 0) s = s.substring(0, bang);
        if (s.toLowerCase().endsWith(".exe")) s = s.substring(0, s.length() - 4);
        if (s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static String formatTime(long ms) {
        if (ms < 0L) ms = 0L;
        long totalSec = ms / 1000L;
        long m = totalSec / 60L;
        long s = totalSec % 60L;
        return m + ":" + (s < 10 ? "0" + s : String.valueOf(s));
    }
}
