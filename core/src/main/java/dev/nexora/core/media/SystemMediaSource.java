package dev.nexora.core.media;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Asks the operating system what the Spotify app on this computer is playing. It needs no account,
 * password or network connection, and only reads. A helper program runs only while the HUD asks:
 * Windows PowerShell with the system media controls, AppleScript on macOS, playerctl on Linux.
 */
public final class SystemMediaSource implements MediaSource {
    public enum Os { WINDOWS, MAC, LINUX, /** Phone and tablet launchers, which report Linux but have no Spotify desktop app to ask. */ MOBILE }

    private static final long IDLE_MS = 20_000, RETRY_MS = 15_000, POLL_MS = 1000;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final Os system;
    private final List<String> command;
    private final Consumer<String> log;
    /** Fetches a cover from an address that has already been checked. */
    public interface Downloader {
        byte[] get(String address) throws IOException;
    }
    /** Replaced by tests. */
    public Downloader downloader = new Downloader() {
        @Override public byte[] get(String address) throws IOException { return CoverDownload.fetch(address); }
    };
    // Only the worker thread touches these.
    private Artwork cover;
    private String coverOf = "";
    private int coverTries;
    private boolean coverProblemLogged;
    private volatile NowPlaying latest = NowPlaying.of(NowPlaying.Status.CONNECTING);
    private volatile long wantedAt;
    private volatile Process process;
    private Thread worker;
    private long failedAt;
    private boolean hooked;

    public SystemMediaSource(Consumer<String> log) { this(detect(), null, log); }

    /** @param command replaces the helper program, for tests; null uses the real one */
    public SystemMediaSource(Os system, List<String> command, Consumer<String> log) {
        this.system = system;
        this.command = command != null ? command : defaultCommand(system);
        this.log = log;
    }

    private static Os detect() {
        String os = java.lang.System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (isMobile(os)) return Os.MOBILE;
        return os.startsWith("windows") ? Os.WINDOWS : os.startsWith("mac") ? Os.MAC : Os.LINUX;
    }

    /** Android launchers (Pojav, Zalith, FCL and the like) run the game as plain Linux, so look for their marks. */
    static boolean isMobile(String osName) {
        if (osName.contains("android")) return true;
        String vendor = java.lang.System.getProperty("java.vendor", "") + java.lang.System.getProperty("java.vm.vendor", "")
                + java.lang.System.getProperty("java.vm.name", "");
        if (vendor.toLowerCase(Locale.ROOT).contains("android")) return true;
        for (String name : java.lang.System.getenv().keySet()) {
            if (name.startsWith("POJAV") || name.startsWith("FCL_") || name.startsWith("ZALITH") || name.startsWith("ZL_")
                    || name.startsWith("MOBILEGLUES") || name.equals("ANDROID_ROOT") || name.equals("ANDROID_DATA")) return true;
        }
        return false;
    }

    private static List<String> defaultCommand(Os system) {
        if (system == Os.MOBILE) return Arrays.asList("true");
        if (system == Os.WINDOWS) {
            String root = java.lang.System.getenv("SystemRoot");
            File shell = new File(root == null ? "C:\\Windows" : root, "System32\\WindowsPowerShell\\v1.0\\powershell.exe");
            // The script arrives on standard input: nothing is written to disk and no policy is changed.
            return Arrays.asList(shell.getPath(), "-NoLogo", "-NoProfile", "-NonInteractive", "-Command",
                    "& ([ScriptBlock]::Create([Console]::In.ReadToEnd()))");
        }
        if (system == Os.MAC) return Arrays.asList("/usr/bin/osascript", "-");
        return Arrays.asList("playerctl", "--player=spotify", "metadata", "--format",
                "{{status}}\t{{position}}\t{{mpris:length}}\t{{title}}\t{{artist}}\t{{mpris:artUrl}}");
    }

    @Override public String help() {
        if (system == Os.WINDOWS) return "Needs Windows 10 or newer";
        if (system == Os.MAC) return "Allow control of Spotify in macOS";
        if (system == Os.MOBILE) return "Phones cannot share Spotify with the game";
        return "Install playerctl to use this";
    }

    @Override public synchronized NowPlaying current() {
        long now = java.lang.System.currentTimeMillis();
        wantedAt = now;
        // Nothing on a phone can be asked, so say so at once instead of starting a helper that cannot work.
        if (system == Os.MOBILE) return NowPlaying.of(NowPlaying.Status.UNAVAILABLE);
        if (worker == null || !worker.isAlive()) {
            if (failedAt != 0 && now - failedAt < RETRY_MS) return latest;
            latest = NowPlaying.of(NowPlaying.Status.CONNECTING);
            worker = new Thread(new Runnable() {
                @Override public void run() { work(); }
            }, "NEXORA now playing");
            worker.setDaemon(true);
            worker.start();
            hook();
        }
        return latest;
    }

    /** Stops the helper when the game closes. */
    private void hook() {
        if (hooked) return;
        hooked = true;
        Runtime.getRuntime().addShutdownHook(new Thread() {
            @Override public void run() {
                Process running = process;
                if (running != null) running.destroy();
            }
        });
    }

    private boolean wanted() { return java.lang.System.currentTimeMillis() - wantedAt < IDLE_MS; }

    private void work() {
        try {
            if (system == Os.WINDOWS) stream();
            else poll();
        } catch (Exception failure) {
            log.accept("NEXORA could not read Spotify: " + failure);
            fail();
        } finally {
            Process running = process;
            if (running != null) running.destroy();
            process = null;
        }
    }

    private void fail() {
        latest = NowPlaying.of(NowPlaying.Status.UNAVAILABLE);
        synchronized (this) { failedAt = java.lang.System.currentTimeMillis(); }
    }

    /** One long-running helper that prints a line every second, since PowerShell is slow to start. */
    private void stream() throws IOException {
        Process running = new ProcessBuilder(command).redirectErrorStream(true).start();
        process = running;
        OutputStream input = running.getOutputStream();
        try {
            input.write(MediaScripts.WINDOWS.getBytes(UTF8));
        } finally {
            input.close();
        }
        BufferedReader lines = new BufferedReader(new InputStreamReader(running.getInputStream(), UTF8));
        String line;
        boolean answered = false;
        while ((line = lines.readLine()) != null) {
            if (!wanted()) return;
            byte[] picture = MediaReader.windowsCover(line);
            if (picture != null) {
                // Sent right after the song it belongs to.
                cover = Artwork.decode(picture);
                coverOf = latest.trackKey();
                latest = latest.withArt(cover);
                continue;
            }
            if (line.startsWith("coverproblem\t")) {
                logCover(line.substring(13));
                continue;
            }
            NowPlaying reading = MediaReader.windows(line, java.lang.System.currentTimeMillis());
            if (reading == null) continue;
            if (reading.status == NowPlaying.Status.UNAVAILABLE) break;
            answered = true;
            if (!reading.trackKey().equals(coverOf)) {
                cover = null;
                coverOf = "";
            }
            latest = reading.withArt(cover);
        }
        if (wanted()) {
            log.accept("NEXORA's Spotify helper stopped" + (answered ? "" : " before its first answer"));
            fail();
        }
    }

    /** One short helper per reading. */
    private void poll() throws IOException, InterruptedException {
        byte[] input = system == Os.MAC ? MediaScripts.MAC.getBytes(UTF8) : new byte[0];
        while (wanted()) {
            // Output goes to a file, so a slow or chatty helper can never stall on a full pipe.
            File out = File.createTempFile("nexora-now-playing", ".txt");
            try {
                Process running = new ProcessBuilder(command).redirectOutput(out).redirectError(nowhere()).start();
                process = running;
                OutputStream stdin = running.getOutputStream();
                stdin.write(input);
                stdin.close();
                // Long enough for someone to answer the macOS permission question.
                if (!running.waitFor(60, TimeUnit.SECONDS)) throw new IOException("the helper did not answer");
                String line = firstLine(out);
                long now = java.lang.System.currentTimeMillis();
                if (running.exitValue() != 0) {
                    // playerctl exits with an error when Spotify is closed; on macOS an error means no access.
                    if (system == Os.MAC) throw new IOException("AppleScript failed");
                    latest = NowPlaying.of(NowPlaying.Status.NOTHING);
                } else {
                    NowPlaying reading = system == Os.MAC ? MediaReader.mac(line, now) : MediaReader.linux(line, now);
                    publish(reading != null ? reading : NowPlaying.of(NowPlaying.Status.NOTHING));
                }
            } finally {
                if (!out.delete()) out.deleteOnExit();
            }
            Thread.sleep(POLL_MS);
        }
    }

    /** Shows the song at once, then fetches its cover if the address is new. */
    private void publish(NowPlaying reading) {
        String address = CoverDownload.allowed(reading.artUrl);
        if (address == null) {
            latest = reading;
            return;
        }
        if (!address.equals(coverOf)) {
            coverOf = address;
            cover = null;
            coverTries = 0;
        }
        latest = reading.withArt(cover);
        // A few attempts per cover, so being offline does not mean endless requests.
        if (cover == null && coverTries < 3) {
            coverTries++;
            try {
                cover = Artwork.decode(downloader.get(address));
                latest = reading.withArt(cover);
            } catch (IOException e) {
                logCover(e.toString());
            }
        }
    }

    private void logCover(String problem) {
        if (coverProblemLogged) return;
        coverProblemLogged = true;
        log.accept("NEXORA could not load an album cover: " + problem);
    }

    private static File nowhere() {
        return new File(java.lang.System.getProperty("os.name", "").startsWith("Windows") ? "NUL" : "/dev/null");
    }

    private static String firstLine(File file) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(file), UTF8));
        try {
            return reader.readLine();
        } finally {
            reader.close();
        }
    }
}
