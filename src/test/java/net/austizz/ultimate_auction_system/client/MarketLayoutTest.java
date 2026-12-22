package net.austizz.ultimate_auction_system.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarketLayoutTest {
    @Test
    void wholeCardsAndControlsFitAtEveryBreakpoint() {
        for (boolean list : new boolean[]{true, false}) {
            for (int w : new int[]{320, 379, 420, 449, 450, 480, 550, 640, 800, 960, 1920}) {
                for (int h = 240; h <= 650; h++) {
                    MarketLayout layout = MarketLayout.fit(w, h, list);
                    assertTrue(layout.left() >= 0 && layout.top() >= 0);
                    assertTrue(layout.navY() + 21 <= layout.toolsY());
                    assertTrue(layout.toolsY() + 20 <= layout.cardsY());
                    assertTrue(layout.footerY() + 18 <= h);
                    for (int i = 0; i < layout.capacity(); i++) {
                        MarketLayout.Cell cell = layout.cell(i);
                        assertTrue(cell.x() >= layout.x() && cell.right() <= layout.right());
                        assertTrue(cell.y() >= layout.cardsY() && cell.bottom() < layout.footerY());
                        assertTrue(cell.actionX() >= cell.x() && cell.actionX() + cell.actionW() <= cell.right());
                        assertTrue(cell.actionY() >= cell.y() && cell.actionY() + 20 <= cell.bottom());
                        assertTrue(cell.watchX() >= cell.x() && cell.watchX() + 18 <= cell.right());
                        assertTrue(cell.watchY() >= cell.y() && cell.watchY() + 18 <= cell.bottom());
                        assertTrue(cell.watchX() + 18 <= cell.actionX() || cell.watchY() + 18 <= cell.actionY());
                        if (i % layout.columns() != 0) assertTrue(layout.cell(i - 1).right() < cell.x());
                        if (i >= layout.columns()) assertTrue(layout.cell(i - layout.columns()).bottom() < cell.y());
                    }
                }
            }
        }
    }

    @Test
    void handlesEmptyAndPartialPages() {
        MarketLayout layout = MarketLayout.fit(550, 350, false);
        assertEquals(6, layout.capacity());
        assertEquals(1, layout.pages(0));
        assertEquals(1, layout.pages(6));
        assertEquals(2, layout.pages(7));
        assertEquals(20, layout.pages(120));
    }
}
