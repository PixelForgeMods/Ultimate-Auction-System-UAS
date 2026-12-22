package net.austizz.ultimate_auction_system.client;

/** Stable, bounded animation math for auction-display item models. */
final class DisplaySpinMath {
    private static final long TICKS_PER_REVOLUTION = 120L;
    private static final float DEGREES_PER_TICK = 3.0F;

    private DisplaySpinMath() {
    }

    static float degrees(long gameTime, float partialTick) {
        long tickInRevolution = Math.floorMod(gameTime, TICKS_PER_REVOLUTION);
        float partial = Float.isFinite(partialTick) ? Math.max(0.0F, Math.min(1.0F, partialTick)) : 0.0F;
        return tickInRevolution * DEGREES_PER_TICK + partial * DEGREES_PER_TICK;
    }
}
