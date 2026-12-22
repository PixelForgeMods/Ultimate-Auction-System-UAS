package net.austizz.ultimate_auction_system.banking;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UasMoneyFormatterTest {
    @Test
    void snapshotLabelsDoNotRoundMinimumBidsOrFees() {
        assertEquals("$2,451", UasMoneyFormatter.exact(new BigDecimal("2451.00")));
        assertEquals("$98,765,432.01", UasMoneyFormatter.exact(new BigDecimal("98765432.01")));
        assertEquals("$1,000,000", UasMoneyFormatter.exact(new BigDecimal("1E+6")));
        assertEquals("-$19.25", UasMoneyFormatter.exact(new BigDecimal("-19.25")));
        assertEquals("$0", UasMoneyFormatter.exact(null));
    }
}
