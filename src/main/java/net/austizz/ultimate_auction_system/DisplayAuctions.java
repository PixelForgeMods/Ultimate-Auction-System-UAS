package net.austizz.ultimate_auction_system;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Shared server-side selections. Rebuilt on a mutation or when the first listing expires. */
public record DisplayAuctions(List<AuctionItem> active, AuctionItem highestBid,
                              AuctionItem mostWatched, AuctionItem endingSoon) {
    private static final Comparator<AuctionItem> BY_PRICE = Comparator
            .comparing(DisplayAuctions::publicPrice).reversed().thenComparing(AuctionItem::getDateOfEnd);
    private static final Comparator<AuctionItem> BY_WATCHERS = Comparator
            .comparingInt(AuctionItem::notificationSubscriberCount).reversed().thenComparing(AuctionItem::getDateOfEnd);

    public static BigDecimal publicPrice(AuctionItem item) {
        return item.isSealedBid() ? item.getStartingBidPrice() : item.getHighestBid();
    }

    static DisplayAuctions select(Iterable<AuctionItem> items, LocalDateTime now) {
        List<AuctionItem> active = new ArrayList<>();
        AuctionItem highest = null, watched = null, soon = null;
        for (AuctionItem item : items) {
            if (item.getState() != AuctionState.ACTIVE || now.isAfter(item.getDateOfEnd())
                    || item.getContentStackCount() == 0) continue;
            active.add(item);
            if (highest == null || BY_PRICE.compare(item, highest) < 0) highest = item;
            if (watched == null || BY_WATCHERS.compare(item, watched) < 0) watched = item;
            if (soon == null || item.getDateOfEnd().isBefore(soon.getDateOfEnd())) soon = item;
        }
        return new DisplayAuctions(List.copyOf(active), highest, watched, soon);
    }
}
