package net.austizz.ultimate_auction_system.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisplaySpinMathTest {
    @Test
    void wrapsLargeWorldTimesIntoOneStableRotation() {
        float angle = DisplaySpinMath.degrees(Long.MAX_VALUE - 31L, 0.5F);

        assertTrue(Float.isFinite(angle));
        assertTrue(angle >= 0.0F && angle < 360.0F);
        assertEquals(289.5F, angle, 0.0001F);
    }
}
