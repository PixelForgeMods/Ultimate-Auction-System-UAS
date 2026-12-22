package net.austizz.ultimate_auction_system.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PriceChartTest {
    @Test void suggestedPricesUseTheMedianWithoutReorderingSales() {
        long[] observations = {300, 100, 10000, 200};
        var chart = PriceChart.of(observations);
        assertEquals(2650, chart.average());
        assertEquals(250, chart.median());
        assertEquals(200, chart.opening());
        assertEquals(275, chart.buyout());
        assertArrayEquals(new long[]{300, 100, 10000, 200}, observations);
        assertEquals(0, PriceChart.of(new long[0]).median());
    }
}
