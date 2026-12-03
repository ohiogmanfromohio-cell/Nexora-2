package dev.nexora.core.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.Locale;

/**
 * macOS and Linux report a cover as a web address. This is the only thing NEXORA downloads for the
 * Spotify HUD, and only from Spotify's own image servers.
 */
public final class CoverDownload {
    private CoverDownload() { }

    /** The address to fetch, or null if it is not an https address on a Spotify image server. */
    public static String allowed(String address) {
        if (address == null || address.length() > 500) return null;
        try {
            URI uri = new URI(address.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null || uri.getPort() != -1) return null;
            // Some Linux builds of Spotify report an older address for the same picture.
            if (host.equals("open.spotify.com") && path.startsWith("/image/")) return "https://i.scdn.co" + path;
            return host.endsWith(".scdn.co") || host.endsWith(".spotifycdn.com") ? uri.toASCIIString() : null;
        } catch (java.net.URISyntaxException bad) {
            return null;
        }
    }

    static byte[] fetch(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        // A redirect could lead to another server, so none are followed.
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(4000);
        try {
            if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode());
            InputStream in = connection.getInputStream();
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                    out.write(buffer, 0, n);
                    if (out.size() > Artwork.MAX_BYTES) throw new IOException("cover too large");
                }
                return out.toByteArray();
            } finally {
                in.close();
            }
        } finally {
            connection.disconnect();
        }
    }
}
