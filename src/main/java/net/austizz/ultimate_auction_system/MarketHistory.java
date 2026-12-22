package net.austizz.ultimate_auction_system;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.math.BigDecimal;
import java.util.*;

/** One observation per settled auction. Never compare a bundle, damaged tool, or enchantment
 * against an unrelated stack. Sale time is the bank event, not the scheduled closing time. */
final class MarketHistory {
    private MarketHistory() {}

    static void describe(Collection<AuctionItem> listings, ItemStack sample, AuctionItem selected,
                         UUID viewer, CompoundTag out) {
        int active = 0, sales = 0;
        BigDecimal volume = BigDecimal.ZERO;
        var recent = new PriorityQueue<Sale>(Comparator.comparing(Sale::time));
        for (var item : listings) {
            boolean seller = selected != null && item.getPlayerId().equals(selected.getPlayerId());
            if (item.getState() == AuctionState.ACTIVE) {
                if (seller && !item.isExpired()) active++;
                continue;
            }
            if (item.getState() != AuctionState.CLAIMED && item.getState() != AuctionState.ENDED) continue;
            boolean compare = Config.priceHistory && item.matchesLot(sample);
            if ((!seller && !compare) || item.getHighestBidderId() == null || !item.isReserveMet()
                    || item.getPlayerId().equals(item.getHighestBidderId())) continue;
            var payment = item.getFinancialEvents().stream()
                    .filter(e -> e.success() && AuctionHouse.EVENT_AUCTION_PAYOUT.equals(e.type())).findFirst().orElse(null);
            if (payment == null) continue;
            if (seller) {
                sales++;
                volume = volume.add(item.getHighestBid());
            }
            if (compare) {
                recent.add(new Sale(payment.createdAt(), item.getHighestBid().longValue()));
                if (recent.size() > 30) recent.remove();
            }
        }
        long[] prices = new long[recent.size()];
        for (int i = 0; i < prices.length; i++) prices[i] = recent.remove().gross();
        out.putLongArray("sales", prices);
        out.putInt("active", active);
        out.putInt("sold", sales);
        out.putString("volume", volume.toPlainString());
        if (selected == null || !(viewer.equals(selected.getPlayerId()) || viewer.equals(selected.getHighestBidderId()))) return;
        var receipt = new CompoundTag();
        for (var event : selected.getFinancialEvents()) {
            if (!event.success()) continue;
            switch (event.type()) {
                case AuctionHouse.EVENT_LISTING_FEE, AuctionHouse.EVENT_CANCELLATION_FEE,
                     AuctionHouse.EVENT_SALES_TAX, AuctionHouse.EVENT_AUCTION_PAYOUT ->
                        receipt.putString(event.type(), event.amount().toPlainString());
            }
        }
        if (receipt.contains(AuctionHouse.EVENT_AUCTION_PAYOUT)) receipt.putString("gross", selected.getHighestBid().toPlainString());
        out.put("receipt", receipt);
    }

    private record Sale(java.time.LocalDateTime time, long gross) {}
}
