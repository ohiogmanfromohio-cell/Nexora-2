package dev.nexora.core;

import com.google.gson.JsonObject;
import java.time.LocalDate;

/** Session time, today's playtime and consecutive-day login streak. Local only. */
public final class PlayStats {
    private long sessionMs, todayMs, lastTick = -1;
    private LocalDate day;
    private int streak;

    public void tick(long monotonicMs, LocalDate today) {
        if (!today.equals(day)) {
            streak = day != null && day.plusDays(1).equals(today) ? streak + 1
                    : day != null && today.isBefore(day) ? Math.max(1, streak) : 1;
            day = today;
            todayMs = 0;
        }
        if (lastTick >= 0) {
            // Cap the step so a suspended computer is not counted as play.
            long step = Math.max(0, Math.min(5000, monotonicMs - lastTick));
            sessionMs += step;
            todayMs += step;
        }
        lastTick = monotonicMs;
    }

    public long sessionSeconds() { return sessionMs / 1000; }
    public long todaySeconds() { return todayMs / 1000; }
    public int streak() { return streak; }

    public static String format(long s) {
        return s >= 3600 ? (s / 3600) + "h " + (s % 3600) / 60 + "m" : (s / 60) + "m " + s % 60 + "s";
    }

    public JsonObject save() {
        JsonObject o = new JsonObject();
        if (day != null) o.addProperty("day", day.toString());
        o.addProperty("todayMs", todayMs);
        o.addProperty("streak", streak);
        return o;
    }

    public void load(JsonObject o) {
        try {
            if (o.has("day")) day = LocalDate.parse(o.get("day").getAsString());
            if (o.has("todayMs")) todayMs = Math.max(0, o.get("todayMs").getAsLong());
            if (o.has("streak")) streak = Math.max(0, o.get("streak").getAsInt());
        } catch (RuntimeException ignored) {
            day = null; todayMs = 0; streak = 0;
        }
    }
}
