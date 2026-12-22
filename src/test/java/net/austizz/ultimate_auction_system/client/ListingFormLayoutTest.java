package net.austizz.ultimate_auction_system.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ListingFormLayoutTest {
    @Test
    void fieldsFitAndDoNotOverlapAcrossWidths() {
        for (int w = 304; w <= 492; w++) {
            for (boolean bundle : new boolean[]{true, false}) {
                ListingFormLayout form = ListingFormLayout.fit(13, 7, w, 0, bundle);
                int right = 13 + w - 16;
                assertTrue(form.priceWidth() >= 86);
                assertEquals(form.left(), form.priceX(0));
                for (int i = 1; i < 3; i++) {
                    assertTrue(form.priceX(i - 1) + form.priceWidth() < form.priceX(i));
                }
                assertTrue(form.priceX(2) + form.priceWidth() <= right);
                assertTrue(form.left() + form.half() < form.dateX());
                assertTrue(form.dateX() + form.half() <= right);
                if (bundle) assertTrue(form.titleY() + ListingFormLayout.CONTROL <= form.priceY() - 12);
                assertTrue(form.priceY() + ListingFormLayout.CONTROL <= form.optionsY() - 12);
                assertTrue(form.optionsY() + ListingFormLayout.CONTROL <= form.descriptionY() - 12);
            }
        }
    }

    @Test
    void descriptionScrollsCompletelyClearOfPaymentControls() {
        for (int w : new int[]{304, 379, 380, 492}) {
            for (boolean bundle : new boolean[]{true, false}) {
                ListingFormLayout form = ListingFormLayout.fit(0, 0, w, 0, bundle);
                for (int h = 228; h <= form.height(); h++) {
                    ListingFormLayout last = ListingFormLayout.fit(0, 0, w, form.height() - h, bundle);
                    assertEquals(form.height(), last.height());
                    assertTrue(last.descriptionY() >= ListingFormLayout.HEADER);
                    assertTrue(last.descriptionY() + last.descriptionHeight() <= h - ListingFormLayout.FOOTER);
                }
            }
        }
    }

    @Test
    void compactSingleItemFormShowsDateWithoutScrolling() {
        ListingFormLayout form = ListingFormLayout.fit(0, 0, 304, 0, false);
        assertTrue(form.optionsY() + ListingFormLayout.CONTROL <= 228 - ListingFormLayout.FOOTER);
    }
}
