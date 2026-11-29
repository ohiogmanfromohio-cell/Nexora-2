package dev.nexora.core.media;

/** Where the Spotify HUD gets its information. */
public interface MediaSource {
    /** The latest reading. Never blocks; asking is what keeps the source running. */
    NowPlaying current();

    /** A short tip for when nothing can be read. */
    String help();
}
