package dev.nexora.core.fx;

import java.util.HashMap;
import java.util.Map;

/**
 * An elimination is confirmed when an entity you attacked recently is reported dead by the game.
 * It cannot tell who dealt the final blow. Each target fires at most once.
 */
public final class EliminationTracker {
    public static final long WINDOW_TICKS = 100;
    private final Map<Integer, Long> hits = new HashMap<>();

    public void hit(int entityId, long tick) { hits.put(entityId, tick); }

    public boolean confirm(int entityId, boolean dead, long tick) {
        Long at = hits.get(entityId);
        if (at == null || !dead) return false;
        hits.remove(entityId);
        return tick - at <= WINDOW_TICKS;
    }

    public java.util.Set<Integer> watched(long tick) {
        hits.values().removeIf(at -> tick - at > WINDOW_TICKS);
        return new java.util.HashSet<>(hits.keySet());
    }

    public void clear() { hits.clear(); }
}
