package net.austizz.ultimate_auction_system.network;

import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Tab indices refer to the preceding snapshot on this player's ordered Minecraft connection.
 * A negative index addresses a replacement row. No shared or cross-viewer data. */
public record AuctionDelta(boolean live, AuctionSnapshotPayload changes, List<Integer> positions) implements CustomPacketPayload {
    public static final Type<AuctionDelta> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(UltimateAuctionSystem.MODID, "auction_delta"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionDelta> CODEC = StreamCodec.of(
            (buf, delta) -> {
                buf.writeBoolean(delta.live);
                AuctionSnapshotPayload.STREAM_CODEC.encode(buf, delta.changes);
                buf.writeVarInt(delta.positions.size());
                for (int index : delta.positions) buf.writeVarInt(index >= 0 ? 2 * index : -2 * index - 1);
            }, buf -> {
                boolean live = buf.readBoolean();
                var changes = AuctionSnapshotPayload.STREAM_CODEC.decode(buf);
                int count = buf.readVarInt();
                if (count < 4 || count > 1028) throw new IllegalArgumentException();
                var positions = new ArrayList<Integer>(count);
                for (int i = 0; i < count; i++) {
                    int n = buf.readVarInt();
                    positions.add((n >>> 1) ^ -(n & 1));
                }
                return new AuctionDelta(live, changes, positions);
            });

    @Override public Type<AuctionDelta> type() { return TYPE; }

    private static List<List<AuctionEntrySummary>> tabs(AuctionSnapshotPayload snapshot) {
        return List.of(snapshot.browseListings(), snapshot.myBids(), snapshot.myAuctions(), snapshot.dashboardListings());
    }

    private static List<AuctionEntrySummary> rows(AuctionSnapshotPayload snapshot) {
        return tabs(snapshot).stream().flatMap(List::stream).toList();
    }

    public static AuctionDelta between(AuctionSnapshotPayload before, AuctionSnapshotPayload after, boolean live) {
        var old = rows(before);
        Map<UUID, Integer> indices = new HashMap<>();
        for (int i = 0; i < old.size(); i++) indices.putIfAbsent(old.get(i).auctionId(), i);
        var positions = new ArrayList<Integer>();
        var replacements = new ArrayList<List<AuctionEntrySummary>>();
        int changed = 0;
        for (var tab : tabs(after)) {
            positions.add(tab.size());
            var patch = new ArrayList<AuctionEntrySummary>();
            for (var row : tab) {
                Integer index = indices.get(row.auctionId());
                if (index == null || index >= 0 && !same(old.get(index), row)) {
                    index = -(++changed);
                    indices.put(row.auctionId(), index);
                    patch.add(row);
                }
                positions.add(index);
            }
            replacements.add(patch);
        }
        return new AuctionDelta(live, after.withTabs(replacements), positions);
    }

    public AuctionSnapshotPayload apply(AuctionSnapshotPayload previous) {
        var old = rows(previous);
        var patch = rows(changes);
        var tabs = new ArrayList<List<AuctionEntrySummary>>();
        int cursor = 0;
        for (int i = 0; i < 4; i++) {
            int length = positions.get(cursor++);
            if (length < 0 || length > 256) throw new IllegalArgumentException();
            var tab = new ArrayList<AuctionEntrySummary>(length);
            for (int j = 0; j < length; j++) {
                int index = positions.get(cursor++);
                tab.add(index < 0 ? patch.get(-index - 1) : old.get(index));
            }
            tabs.add(List.copyOf(tab));
        }
        return changes.withTabs(tabs);
    }

    private static boolean same(AuctionEntrySummary a, AuctionEntrySummary b) {
        if (a == b) return true;
        if (!ItemStack.matches(a.item(), b.item()) || a.contents().size() != b.contents().size()) return false;
        for (int i = 0; i < a.contents().size(); i++) {
            if (!ItemStack.matches(a.contents().get(i), b.contents().get(i))) return false;
        }
        return Objects.equals(a.auctionId(), b.auctionId())
                && Objects.equals(a.sellerId(), b.sellerId())
                && Objects.equals(a.sellerName(), b.sellerName())
                && Objects.equals(a.itemName(), b.itemName())
                && Objects.equals(a.description(), b.description())
                && Objects.equals(a.category(), b.category())
                && Objects.equals(a.rarity(), b.rarity())
                && Objects.equals(a.state(), b.state())
                && Objects.equals(a.startingBid(), b.startingBid())
                && Objects.equals(a.currentBid(), b.currentBid())
                && Objects.equals(a.buyoutPrice(), b.buyoutPrice())
                && Objects.equals(a.reservePrice(), b.reservePrice())
                && Objects.equals(a.format(), b.format())
                && Objects.equals(a.sealedBid(), b.sealedBid())
                && Objects.equals(a.sealedBidRevealed(), b.sealedBidRevealed())
                && Objects.equals(a.viewerBid(), b.viewerBid())
                && Objects.equals(a.reserveActive(), b.reserveActive())
                && Objects.equals(a.reservePriceVisible(), b.reservePriceVisible())
                && Objects.equals(a.reserveMet(), b.reserveMet())
                && Objects.equals(a.bidCount(), b.bidCount())
                && Objects.equals(a.endsAt(), b.endsAt())
                && Objects.equals(a.viewerIsSeller(), b.viewerIsSeller())
                && Objects.equals(a.viewerIsHighestBidder(), b.viewerIsHighestBidder())
                && Objects.equals(a.viewerHasBid(), b.viewerHasBid())
                && Objects.equals(a.viewerReceivesNotifications(), b.viewerReceivesNotifications())
                && Objects.equals(a.notificationSubscriberCount(), b.notificationSubscriberCount())
                && Objects.equals(a.canBid(), b.canBid())
                && Objects.equals(a.canBuyout(), b.canBuyout())
                && Objects.equals(a.canCancel(), b.canCancel())
                && Objects.equals(a.canClaim(), b.canClaim())
                && Objects.equals(a.bidHistory(), b.bidHistory())
                && Objects.equals(a.bundle(), b.bundle())
                && Objects.equals(a.totalItemCount(), b.totalItemCount());
    }
}
