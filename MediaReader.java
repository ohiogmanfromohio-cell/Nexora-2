package dev.nexora.core.media;

import java.nio.charset.Charset;
import java.util.Base64;

/** Turns the one-line answers of the system helpers into readings. */
public final class MediaReader {
    private MediaReader() { }

    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** Windows helper: state, position, duration, then title and artist in Base64, separated by tabs. */
    public static NowPlaying windows(String line, long now) {
        if (line == null) return null;
        if (line.equals("none")) return NowPlaying.of(NowPlaying.Status.NOTHING);
        if (line.equals("error")) return NowPlaying.of(NowPlaying.Status.UNAVAILABLE);
        String[] part = line.split("\t", -1);
        if (part.length != 5) return null;
        try {
            return track(part[0], text(part[3]), text(part[4]), number(part[1]), number(part[2]), now);
        } catch (IllegalArgumentException bad) {
            return null;
        }
    }

    /** Windows helper's cover line: "cover", a tab, then the picture file in Base64. Null for other lines. */
    public static byte[] windowsCover(String line) {
        if (line == null || !line.startsWith("cover\t") || line.length() > Artwork.MAX_BYTES * 2) return null;
        try {
            return Base64.getDecoder().decode(line.substring(6));
        } catch (IllegalArgumentException bad) {
            return null;
        }
    }

    /** macOS script: state, position in seconds, duration in milliseconds, title, artist, cover address. */
    public static NowPlaying mac(String line, long now) { return plain(line, 1, 0.001, now); }

    /** playerctl: state, position and duration in microseconds, title, artist, cover address. */
    public static NowPlaying linux(String line, long now) { return plain(line, 0.000001, 0.000001, now); }

    private static NowPlaying plain(String line, double positionUnit, double durationUnit, long now) {
        if (line == null) return null;
        if (line.equals("none")) return NowPlaying.of(NowPlaying.Status.NOTHING);
        String[] part = line.split("\t", 6);
        if (part.length < 5) return null;
        NowPlaying track = track(part[0], part[3], part[4], number(part[1]) * positionUnit, number(part[2]) * durationUnit, now);
        return track != null && track.hasTrack() && part.length == 6 ? track.withArtUrl(part[5].trim()) : track;
    }

    private static NowPlaying track(String state, String title, String artist, double position, double duration, long now) {
        NowPlaying.Status status = state.equalsIgnoreCase("playing") ? NowPlaying.Status.PLAYING
                : state.equalsIgnoreCase("paused") ? NowPlaying.Status.PAUSED : null;
        NowPlaying result = status == null ? null : new NowPlaying(status, title, artist, position, duration, now);
        return result == null || result.title.isEmpty() ? NowPlaying.of(NowPlaying.Status.NOTHING) : result;
    }

    private static String text(String base64) { return new String(Base64.getDecoder().decode(base64), UTF8); }

    /** Some system languages write decimals with a comma. Anything unreadable counts as unknown. */
    private static double number(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException bad) {
            return 0;
        }
    }
}
