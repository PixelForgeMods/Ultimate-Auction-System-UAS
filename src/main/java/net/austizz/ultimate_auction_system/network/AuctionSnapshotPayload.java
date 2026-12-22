package net.austizz.ultimate_auction_system.network;

import net.austizz.ultimate_auction_system.AuctionHouseSnapshot;
import net.austizz.ultimate_auction_system.AuctionListingSummary;
import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.IdentityHashMap;
import java.util.function.Function;

public record AuctionSnapshotPayload(
        List<AuctionEntrySummary> browseListings,
        List<AuctionEntrySummary> myBids,
        List<AuctionEntrySummary> myAuctions,
        List<AuctionEntrySummary> dashboardListings,
        List<AuctionDeliverySummary> deliveries,
        List<AuctionModFilterSummaryPayload> modFilters,
        List<AuctionSavedSearchPayload> savedSearches,
        List<AuctionAccountSummary> accounts,
        AuctionAccountSummary account,
        AuctionPendingListingSummary pendingListing,
        double listingFeeRate,
        String message,
        boolean success,
        boolean adminMode,
        AuctionAdminDashboardPayload adminDashboard,
        java.util.UUID openAuctionId,
        MarketRules rules
) implements CustomPacketPayload {
    public static final Type<AuctionSnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(UltimateAuctionSystem.MODID, "auction_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionSnapshotPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).encode(buf, payload.browseListings());
                AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).encode(buf, payload.myBids());
                AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).encode(buf, payload.myAuctions());
                AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).encode(buf, payload.dashboardListings());
                AuctionDeliverySummary.STREAM_CODEC.apply(ByteBufCodecs.list(128)).encode(buf, payload.deliveries());
                AuctionModFilterSummaryPayload.STREAM_CODEC.apply(ByteBufCodecs.list(256)).encode(buf, payload.modFilters());
                AuctionSavedSearchPayload.STREAM_CODEC.apply(ByteBufCodecs.list(64)).encode(buf, payload.savedSearches());
                AuctionAccountSummary.STREAM_CODEC.apply(ByteBufCodecs.list(16)).encode(buf, payload.accounts());
                AuctionAccountSummary.STREAM_CODEC.encode(buf, payload.account());
                AuctionPendingListingSummary.STREAM_CODEC.encode(buf, payload.pendingListing());
                ByteBufCodecs.DOUBLE.encode(buf, payload.listingFeeRate());
                ByteBufCodecs.STRING_UTF8.encode(buf, payload.message());
                ByteBufCodecs.BOOL.encode(buf, payload.success());
                ByteBufCodecs.BOOL.encode(buf, payload.adminMode());
                AuctionAdminDashboardPayload.STREAM_CODEC.encode(buf, payload.adminDashboard());
                ByteBufCodecs.optional(UasNetworkCodecs.UUID_CODEC).encode(buf, java.util.Optional.ofNullable(payload.openAuctionId()));
                payload.rules().write(buf);
            },
            buf -> new AuctionSnapshotPayload(
                    AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).decode(buf),
                    AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).decode(buf),
                    AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).decode(buf),
                    AuctionEntrySummary.STREAM_CODEC.apply(ByteBufCodecs.list(256)).decode(buf),
                    AuctionDeliverySummary.STREAM_CODEC.apply(ByteBufCodecs.list(128)).decode(buf),
                    AuctionModFilterSummaryPayload.STREAM_CODEC.apply(ByteBufCodecs.list(256)).decode(buf),
                    AuctionSavedSearchPayload.STREAM_CODEC.apply(ByteBufCodecs.list(64)).decode(buf),
                    AuctionAccountSummary.STREAM_CODEC.apply(ByteBufCodecs.list(16)).decode(buf),
                    AuctionAccountSummary.STREAM_CODEC.decode(buf),
                    AuctionPendingListingSummary.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    AuctionAdminDashboardPayload.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.optional(UasNetworkCodecs.UUID_CODEC).decode(buf).orElse(null), MarketRules.read(buf)
            )
    );

    public AuctionSnapshotPayload(
        List<AuctionEntrySummary> browseListings,
        List<AuctionEntrySummary> myBids,
        List<AuctionEntrySummary> myAuctions,
        List<AuctionEntrySummary> dashboardListings,
        List<AuctionDeliverySummary> deliveries,
        List<AuctionModFilterSummaryPayload> modFilters,
        List<AuctionSavedSearchPayload> savedSearches,
        List<AuctionAccountSummary> accounts,
        AuctionAccountSummary account,
        AuctionPendingListingSummary pendingListing,
        double listingFeeRate,
        String message,
        boolean success,
        boolean adminMode,
        AuctionAdminDashboardPayload adminDashboard,
        java.util.UUID openAuctionId
) {
        this(browseListings, myBids, myAuctions, dashboardListings, deliveries, modFilters, savedSearches, accounts, account,
                pendingListing, listingFeeRate, message, success, adminMode, adminDashboard, openAuctionId, MarketRules.current());
    }

    public AuctionSnapshotPayload {
        dashboardListings = dashboardListings == null ? List.of() : dashboardListings;
        savedSearches = savedSearches == null ? List.of() : savedSearches;
        accounts = accounts == null ? List.of() : accounts;
        adminDashboard = adminDashboard == null ? AuctionAdminDashboardPayload.EMPTY : adminDashboard;
    }

    public static AuctionSnapshotPayload fromSnapshot(AuctionHouseSnapshot snapshot) {
        return fromSnapshot(snapshot, null);
    }

    public static AuctionSnapshotPayload fromSnapshot(AuctionHouseSnapshot snapshot, java.util.UUID openAuctionId) {
        // Tabs share the same summaries. Convert stacks, money and histories once per packet.
        var converted = new IdentityHashMap<AuctionListingSummary, AuctionEntrySummary>();
        Function<AuctionListingSummary, AuctionEntrySummary> convert =
                entry -> converted.computeIfAbsent(entry, AuctionEntrySummary::fromListing);
        return new AuctionSnapshotPayload(
                snapshot.browseListings().stream().map(convert).toList(),
                snapshot.myBids().stream().map(convert).toList(),
                snapshot.myAuctions().stream().map(convert).toList(),
                snapshot.dashboardListings().stream().map(convert).toList(),
                snapshot.deliveries().stream().map(AuctionDeliverySummary::fromEntry).toList(),
                snapshot.modFilters().stream().map(AuctionModFilterSummaryPayload::fromSummary).toList(),
                snapshot.savedSearches().stream().map(AuctionSavedSearchPayload::fromSearch).toList(),
                snapshot.accounts().stream().map(AuctionAccountSummary::fromSnapshot).toList(),
                AuctionAccountSummary.fromSnapshot(snapshot.primaryAccount()),
                AuctionPendingListingSummary.fromPreview(snapshot.pendingListing()),
                snapshot.listingFeeRate(),
                snapshot.message(),
                snapshot.success(),
                snapshot.adminMode(),
                AuctionAdminDashboardPayload.fromSnapshot(snapshot.adminDashboard()),
                openAuctionId
        );
    }

    AuctionSnapshotPayload withTabs(List<List<AuctionEntrySummary>> tabs) {
        return new AuctionSnapshotPayload(tabs.get(0), tabs.get(1), tabs.get(2), tabs.get(3), deliveries, modFilters,
                savedSearches, accounts, account, pendingListing, listingFeeRate, message, success, adminMode, adminDashboard, openAuctionId, rules);
    }

    @Override
    public Type<AuctionSnapshotPayload> type() {
        return TYPE;
    }
}
