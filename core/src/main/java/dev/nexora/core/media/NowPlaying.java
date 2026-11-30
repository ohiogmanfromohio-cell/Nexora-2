package dev.nexora.core.media;

/** What the music app reported at one moment. */
public final class NowPlaying {
    public enum Status { CONNECTING, PLAYING, PAUSED, NOTHING, UNAVAILABLE }

    public final Status status;
    /** Song and artist; empty unless playing or paused. */
    public final String title, artist;
    /** Seconds. A duration of 0 means the app did not say. */
    public final double position, duration;
    public final long readAt;
    /** The album cover, or null if there is none yet. */
    public final Artwork art;
    /** Where macOS and Linux say the cover can be fetched; empty on Windows. */
    public final String artUrl;

    public NowPlaying(Status status, String title, String artist, double position, double duration, long readAt) {
        this(status, title, artist, position, duration, readAt, null, "");
    }

    private NowPlaying(Status status, String title, String artist, double position, double duration, long readAt,
                       Artwork art, String artUrl) {
        this.art = art;
        this.artUrl = artUrl == null ? "" : artUrl;
        this.status = status;
        this.title = clean(title);
        this.artist = clean(artist);
        this.duration = finite(duration);
        this.position = this.duration > 0 ? Math.min(this.duration, finite(position)) : finite(position);
        this.readAt = readAt;
    }

    public NowPlaying withArt(Artwork cover) {
        return new NowPlaying(status, title, artist, position, duration, readAt, cover, artUrl);
    }

    public NowPlaying withArtUrl(String address) {
        return new NowPlaying(status, title, artist, position, duration, readAt, art, address);
    }

    /** Identifies the song, so a cover is never shown next to a different one. */
    public String trackKey() { return title + '\n' + artist; }

    public static NowPlaying of(Status status) { return new NowPlaying(status, "", "", 0, 0, 0); }

    public boolean hasTrack() { return status == Status.PLAYING || status == Status.PAUSED; }

    /** The position moved forward by the time since it was read, so the bar runs smoothly between reads. */
    public double positionAt(long now) {
        if (status != Status.PLAYING) return position;
        // A reading that stops refreshing is not trusted to keep counting.
        double moved = position + Math.max(0, Math.min(5000, now - readAt)) / 1000.0;
        return duration > 0 ? Math.min(duration, moved) : moved;
    }

    public static String time(double seconds) {
        long s = (long) Math.max(0, seconds);
        String tail = (s % 60 < 10 ? "0" : "") + s % 60;
        if (s < 3600) return s / 60 + ":" + tail;
        return s / 3600 + ":" + (s / 60 % 60 < 10 ? "0" : "") + s / 60 % 60 + ":" + tail;
    }

    private static double finite(double v) { return v > 0 && v < 1e7 ? v : 0; }

    /** Song names come from outside the game: drop control characters and formatting codes, cap the length. */
    private static String clean(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length() && out.length() < 160; i++) {
            char c = s.charAt(i);
            if (c >= ' ' && c != 127 && c != '\u00A7') out.append(c);
        }
        return out.toString().trim();
    }
}
