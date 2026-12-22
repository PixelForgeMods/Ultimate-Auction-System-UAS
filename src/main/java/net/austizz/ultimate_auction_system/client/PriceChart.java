package net.austizz.ultimate_auction_system.client;

import net.minecraft.client.gui.GuiGraphics;
import java.util.Arrays;
import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;

record PriceChart(long[] prices, long average, long median, long high, long low) {
    static PriceChart of(long[] prices) {
        if (prices.length == 0) return new PriceChart(prices, 0, 0, 0, 0);
        long[] sorted = prices.clone();
        Arrays.sort(sorted);
        int n = prices.length;
        long middle = Math.round(sorted[(n - 1) / 2] / 2d + sorted[n / 2] / 2d);
        return new PriceChart(prices, Math.round(Arrays.stream(prices).average().orElse(0)), middle,
                sorted[n - 1], sorted[0]);
    }

    long opening() { return Math.max(1, Math.round(median * .8)); }
    long buyout() { return Math.max(opening(), Math.round(median * 1.1)); }

    /** Oldest on the left. Return the sale under the pointer. */
    int draw(GuiGraphics g, int x, int y, int width, int height, int mx, int my) {
        inset(g, x, y, width, height);
        int span = width - 12, baseline = y + height - 5, hover = -1;
        for (int i = 1; i <= 3; i++) {
            int line = y + i * height / 4;
            g.fill(x + 4, line, x + width - 4, line + 1, PANEL);
        }
        for (int i = 0; i < prices.length; i++) {
            int l = x + 6 + span * i / prices.length, r = x + 6 + span * (i + 1) / prices.length;
            int center = (l + r) / 2, bar = Math.max(1, Math.min(9, (r - l - 2) / 2));
            int top = baseline - Math.max(2, (int) Math.round((height - 11d) * prices[i] / Math.max(1, high)));
            if (mx >= l && mx < r && my >= y && my < y + height) hover = i;
            int color = i == hover ? TEXT : i == prices.length - 1 ? GREEN : GOLD;
            g.fill(center - bar, top, center + bar, baseline, color);
            g.fill(center - bar, top, center + bar, top + 1, TEXT);
        }
        return hover;
    }
}
