package net.austizz.ultimate_auction_system.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AuctionControlsTest {
    @Test
    void allNineAdminSectionsFitAboveOrBesideContent() {
        for (int w : new int[]{312, 400, 479, 480, 550, 719, 720, 880, 1000}) {
            for (int h = 232; h <= 700; h++) {
                AdminLayout layout = new AdminLayout(w, h, 9);
                for (int i = 0; i < 9; i++) {
                    var cell = layout.nav(i);
                    assertTrue(cell.x() >= 0 && cell.x() + cell.width() <= w);
                    assertTrue(cell.y() >= 38 && cell.y() + cell.height() < h);
                    assertTrue(cell.y() + cell.height() <= layout.contentTop()
                            || cell.x() + cell.width() < w - layout.contentWidth() - 14);
                    if (i > 0) {
                        var prev = layout.nav(i - 1);
                        assertTrue(prev.y() + prev.height() <= cell.y() || prev.x() + prev.width() <= cell.x());
                    }
                }
            }
        }
    }

    @Test
    void thumbGrabAndTrackClickRespectBothEnds() {
        assertNull(AuctionScrollBar.of(8, 10, 110, 0, 100, 100));
        var bar = AuctionScrollBar.of(8, 10, 110, 150, 400, 100);
        assertEquals(25, bar.thumbHeight());
        assertTrue(bar.contains(9, 45));
        assertFalse(bar.contains(9, 110));
        assertEquals(0, bar.value(-200, 1));
        assertEquals(300, bar.value(300, 1));
        assertEquals(150, bar.value(60, bar.grab(60)), 2);
        assertEquals(0, bar.value(10, bar.grab(10)));
        assertEquals(300, bar.value(109, bar.grab(109)));
    }

    @Test
    void movementFollowsProjectedAxesAsCameraOrbits() {
        EditorAxes axes = new EditorAxes();
        axes.project(158, 21, 64);
        for (int i = 0; i < 3; i++) {
            assertEquals(i, axes.pick(axes.x(i), axes.y(i)));
            assertTrue(axes.drag(i, axes.x(i), axes.y(i)) > 0);
        }
        assertEquals(-1, axes.pick(0, 0));
        assertTrue(axes.drag(0, 10, 0) < 0);
        axes.project(0, 0, 64);
        assertTrue(axes.drag(0, 10, 0) > 0);
        assertTrue(axes.drag(1, 0, -10) > 0);
        assertTrue(Double.isFinite(axes.drag(2, 1, 1)));
    }
}
