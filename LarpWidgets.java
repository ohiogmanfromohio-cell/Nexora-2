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
    private static final int MUTED = 0xFFB4B9CA, UP = 0xFF35D07F, DOWN = 0xFFFF5566;

    private LarpWidgets() { }

    static float width(Canvas c, Nexora nx, HudElement e) {
        if (e.id.equals("hodl_timer")) return 40 + c.textWidth(held(nx), 9);
        if (e.id.equals("larp_wallet"))
            return Math.max(128, 16 + c.textWidth(Larp.coins(nx.larp.balance()) + " BTC", 11));
        if (e.id.equals("larp_news")) return 170;
        return 128;
    }

    static float height(HudElement e) {
        if (e.id.equals("hodl_timer")) return 18;
        if (e.id.equals("larp_wallet")) return 32 + (e.on("value") || e.on("rank") ? 11 : 0);
        if (e.id.equals("larp_ticker")) return e.on("chart") ? 60 : 30;
        if (e.id.equals("larp_news")) return 30;
        if (e.id.equals("pizza_index")) return 41;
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
    static void draw(Canvas c, Nexora nx, HudElement e, float x, float y, float w, float h, float s, float a, int col,
                     long now) {
        Larp larp = nx.larp;
        int white = Canvas.alpha(e.text.resolve(nx.prefs.accentColor()), a), muted = Canvas.alpha(MUTED, a);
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
            case "fear_greed": {
                int mood = larp.mood();
                header(c, "FEAR & GREED", "SIM", x, y, w, s, a, col);
                c.text(Larp.moodName(mood), left, y + 16 * s, 8 * s, white);
                String number = Integer.toString(mood);
                c.text(number, right - c.textWidth(number, 9 * s), y + 15.5f * s, 9 * s, white);
                float bar = right - left;
                for (int i = 0; i < 24; i++) {
                    float t = (i + 0.5f) / 24;
                    int tone = t < 0.5f ? Canvas.mix(DOWN, 0xFFF2C94C, t * 2) : Canvas.mix(0xFFF2C94C, UP, t * 2 - 1);
                    c.rect(left + bar * i / 24, y + 29 * s, bar / 24, 3 * s, Canvas.alpha(tone, a));
                }
                c.rect(left + (bar - 2 * s) * mood / 100f, y + 27 * s, 2 * s, 7 * s, white);
                break;
            }
            case "halving": {
                int blocks = larp.blocksToHalving();
                header(c, "NEXT HALVING", "SIM", x, y, w, s, a, col);
                c.text(blocks + " blocks", left, y + 16 * s, 9 * s, white);
                String reward = "3.125 > 1.5625";
                c.text(reward, right - c.textWidth(reward, 6 * s), y + 18 * s, 6 * s, muted);
                c.rect(left, y + 30 * s, right - left, 2.5f * s, Canvas.alpha(0x44FFFFFF, a));
                c.rect(left, y + 30 * s, (right - left) * (1 - blocks / (float) Larp.HALVING_CYCLE), 2.5f * s, Canvas.alpha(col, a));
                break;
            }
            case "larp_news": {
                header(c, "LARP NEWS", "SIM", x, y, w, s, a, col);
                String news = Larp.headline(now);
                float room = right - left, long_ = c.textWidth(news, 7.5f * s);
                // Long headlines slide across once while they are up, pausing at each end.
                float slide = long_ <= room ? 0
                        : (long_ - room) * Math.max(0, Math.min(1, (Math.abs(now % 8_000) - 1_500) / 5_000f));
                c.pushClip(left, y + 15 * s, room, 12 * s);
                c.text(news, left - slide, y + 17 * s, 7.5f * s, white);
                c.popClip();
                break;
            }
            case "pizza_index": {
                header(c, "PIZZA INDEX", "FAKE", x, y, w, s, a, col);
                c.text(Larp.coins(Larp.pizzas(larp.balance())) + " pizzas", left, y + 16 * s, 9 * s, white);
                c.text("at 10,000 BTC for 2 (2010)", left, y + 30 * s, 6 * s, muted);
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
