package dev.nexora.core.fx;

import dev.nexora.core.Nexora;
import dev.nexora.core.gui.Canvas;
import dev.nexora.core.larp.Larp;
import java.util.List;

/** Pay Day pop-ups for pretend earnings. "FAKE" is part of every one. */
final class PayDayArt {
    private PayDayArt() { }

    static void draw(Canvas c, Nexora nx, float sw, float sh, long now) {
        List<Larp.Popup> popups = nx.larp.popups();
        for (int i = 0; i < popups.size(); i++) {
            Larp.Popup p = popups.get(popups.size() - 1 - i);
            float age = now - p.at;
            float in = Math.min(1, age / 180f), out = Math.min(1, (Larp.POPUP_MS - age) / 350f);
            float a = Math.max(0, Math.min(in, out));
            String amount = "+" + Larp.coins(p.amount) + " BTC";
            String reason = nx.lang.t(p.reason);
            float w = Math.max(118, 24 + Math.max(c.textWidth(amount, 10) + c.textWidth("FAKE", 6) + 10,
                    c.textWidth(reason, 7)));
            float x = (sw - w) / 2, y = sh * 0.17f + i * 31 - (1 - in) * 8;
            c.round(x, y, w, 27, 2, Canvas.alpha(0xE6121316, a));
            c.rect(x, y, 2, 27, Canvas.alpha(0xFFF7931A, a));
            c.text(amount, x + 10, y + 4.5f, 10, Canvas.alpha(0xFFFFC266, a));
            float tx = x + 14 + c.textWidth(amount, 10), tw = c.textWidth("FAKE", 6) + 6;
            c.round(tx, y + 5, tw, 9, 2, Canvas.alpha(0xFFF7931A, a));
            c.text("FAKE", tx + 3, y + 6.5f, 6, Canvas.alpha(0xFF0D0E11, a));
            c.text(reason, x + 10, y + 17, 7, Canvas.alpha(0xFFB4B9CA, a));
        }
    }
}
