package dev.nexora.core.hud;

import dev.nexora.core.Nexora;
import dev.nexora.core.PlayStats;
import dev.nexora.core.gui.Canvas;
import dev.nexora.core.larp.Larp;
import java.util.List;

/**
 * Bitcoin Larp's HUD widgets. The FAKE and SIM tags are always drawn, even with the background off,
 * so these made-up numbers are not mistaken for real money.
 */
final class LarpWidgets {
    private static final int WHITE = 0xFFF0F2F8, MUTED = 0xFFB4B9CA, UP = 0xFF35D07F, DOWN = 0xFFFF5566;

    private LarpWidgets() { }

    static float width(Canvas c, Nexora nx, HudElement e) {
        if (e.id.equals("hodl_timer")) return 40 + c.textWidth(held(nx), 9);
        if (e.id.equals("larp_wallet"))
            return Math.max(128, 16 + c.textWidth(Larp.coins(nx.larp.balance()) + " BTC", 11));
        return 128;
    }

    static float height(HudElement e) {
        if (e.id.equals("hodl_timer")) return 18;
        if (e.id.equals("larp_wallet")) return 32 + (e.on("value") || e.on("rank") ? 11 : 0);
        if (e.id.equals("larp_ticker")) return e.on("chart") ? 60 : 30;
        return 38;
    }

    private static String held(Nexora nx) { return PlayStats.format(nx.config.stats.sessionSeconds()); }

    private static void header(Canvas c, String title, String tag, float x, float y, float w, float s, float a, int col) {
        c.text(title, x + 7 * s, y + 5 * s, 6.5f * s, Canvas.alpha(col, a));
        float tagW = c.textWidth(tag, 6 * s) + 6 * s;
        c.round(x + w - 6 * s - tagW, y + 3.5f * s, tagW, 9 * s, 2 * s, Canvas.alpha(col, a));
        c.text(tag, x + w - 3 * s - tagW, y + 5 * s, 6 * s, Canvas.alpha(0xFF0D0E11, a));
    }

    /** The panel behind the widget has already been drawn. */
    static void draw(Canvas c, Nexora nx, HudElement e, float x, float y, float w, float h, float s, float a, int col) {
        Larp larp = nx.larp;
        int white = Canvas.alpha(WHITE, a), muted = Canvas.alpha(MUTED, a);
        float left = x + 7 * s, right = x + w - 7 * s;
        switch (e.id) {
            case "hodl_timer": {
                String time = held(nx);
                c.text("HODL", left, y + 5.5f * s, 7.5f * s, Canvas.alpha(col, a));
                c.text(time, right - c.textWidth(time, 9 * s), y + 4.5f * s, 9 * s, white);
                break;
            }
            case "larp_wallet": {
                double balance = larp.balance();
                header(c, "LARP WALLET", "FAKE", x, y, w, s, a, col);
                c.text(Larp.coins(balance) + " BTC", left, y + 16 * s, 11 * s, white);
                float row = y + 31 * s;
                if (e.on("value")) c.text("fake " + Larp.dollars(balance * larp.price()), left, row, 6.5f * s, muted);
                if (e.on("rank")) {
                    String rank = Larp.rank(balance);
                    c.text(rank, right - c.textWidth(rank, 6.5f * s), row, 6.5f * s, Canvas.alpha(col, a));
                }
                break;
            }
            case "larp_ticker": {
                header(c, "LARP / USD", "SIM", x, y, w, s, a, col);
                double change = larp.change();
                String percent = (change >= 0 ? "+" : "") + Math.round(change * 100) / 100.0 + "%";
                c.text(Larp.dollars(larp.price()), left, y + 16 * s, 9 * s, white);
                c.text(percent, right - c.textWidth(percent, 7.5f * s), y + 17 * s, 7.5f * s,
                        Canvas.alpha(change >= 0 ? UP : DOWN, a));
                if (e.on("chart")) chart(c, larp.candles(), left, y + 29 * s, right - left, 26 * s, a);
                break;
            }
            default: {
                header(c, "PRETEND RIG", "SIM", x, y, w, s, a, col);
                c.text(larp.hashrate() + " TH/s", left, y + 16 * s, 9 * s, white);
                String found = larp.blocks() + (larp.blocks() == 1 ? " block" : " blocks");
                c.text(found, right - c.textWidth(found, 7 * s), y + 17.5f * s, 7 * s, muted);
                c.rect(left, y + 30 * s, right - left, 2.5f * s, Canvas.alpha(0x44FFFFFF, a));
                c.rect(left, y + 30 * s, (right - left) * (float) larp.blockProgress(), 2.5f * s, Canvas.alpha(col, a));
            }
        }
    }

    private static void chart(Canvas c, List<Larp.Candle> list, float x, float y, float w, float h, float a) {
        double low = Double.MAX_VALUE, high = 0;
        for (Larp.Candle k : list) { low = Math.min(low, k.low); high = Math.max(high, k.high); }
        double scale = h / Math.max(1, high - low);
        float step = w / Larp.CANDLES;
        for (int i = 0; i < list.size(); i++) {
            Larp.Candle k = list.get(i);
            int color = Canvas.alpha(k.close >= k.open ? UP : DOWN, a);
            float cx = x + (Larp.CANDLES - list.size() + i) * step;
            float top = y + (float) ((high - Math.max(k.open, k.close)) * scale);
            float body = (float) (Math.abs(k.close - k.open) * scale);
            c.rect(cx + step * 0.5f - c.px / 2, y + (float) ((high - k.high) * scale), c.px,
                    (float) ((k.high - k.low) * scale), color);
            c.rect(cx + step * 0.15f, top, step * 0.7f, Math.max(c.px, body), color);
        }
    }
}
