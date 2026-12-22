package net.austizz.ultimate_auction_system;

import net.austizz.ultimate_auction_system.network.AuctionDelta;
import net.austizz.ultimate_auction_system.network.AuctionSnapshotPayload;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

@GameTestHolder(UltimateAuctionSystem.MODID)
@PrefixGameTestTemplate(false)
public final class MarketGameTests {
    private static AuctionItem lot(int count, int buyout) {
        var lot = new AuctionItem(new ItemStack(Items.DIAMOND, count), "", LocalDateTime.now().plusSeconds(20),
                LocalDateTime.now().minusHours(1), BigDecimal.TEN, UUID.randomUUID(), UUID.randomUUID(), BigDecimal.valueOf(buyout));
        lot.markEscrowed("test");
        return lot;
    }

    @GameTest(template = "empty")
    public static void competingBidsAndLateExtensionSurviveReload(GameTestHelper helper) {
        var item = lot(1, 1000);
        var end = item.getDateOfEnd();
        boolean enabled = Config.antiSnipe;
        int limit = Config.maxExtensions, window = Config.snipeWindowSeconds;
        try {
            Config.antiSnipe = true;
            Config.maxExtensions = 1;
            Config.snipeWindowSeconds = 600;
            var bids = IntStream.rangeClosed(10, 73).mapToObj(value -> CompletableFuture.runAsync(() ->
                    item.recordBid(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.valueOf(value)))).toList();
            bids.forEach(CompletableFuture::join);
            var access = helper.getLevel().registryAccess();
            var restored = AuctionItem.load(item.save(access), access).orElseThrow();
            helper.assertTrue(restored.getHighestBid().intValueExact() == 73, "Highest bid after reload");
            restored.recordBid(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.valueOf(80));
            helper.assertTrue(restored.getDateOfEnd().equals(end.plusSeconds(Config.extensionSeconds)), "Extension cap");
            var instant = lot(1, 10);
            instant.recordBid(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN);
            helper.assertTrue(instant.getState() == AuctionState.ENDED && instant.save(access).getInt("extensions") == 0, "No buyout extension");
        } finally {
            Config.antiSnipe = enabled;
            Config.maxExtensions = limit;
            Config.snipeWindowSeconds = window;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void matchingAndReceiptPrivacy(GameTestHelper helper) {
        var viewer = UUID.randomUUID();
        var sample = new ItemStack(Items.DIAMOND, 2);
        var best = lot(2, 20);
        var missingPayout = lot(2, 35);
        var rows = List.of(lot(1, 10), lot(2, 30), best, missingPayout);
        helper.assertTrue(MarketBook.cheapest(rows, sample, viewer, BigDecimal.valueOf(25)) == best, "Cheapest exact lot");
        helper.assertTrue(MarketBook.cheapest(rows, sample, best.getPlayerId(), BigDecimal.valueOf(25)) == null, "Self trade");
        best.recordBid(viewer, UUID.randomUUID(), BigDecimal.valueOf(20));
        missingPayout.recordBid(viewer, UUID.randomUUID(), BigDecimal.valueOf(35));
        best.recordFinancialEvent(new AuctionFinancialEvent(null, best.getAuctionId(), AuctionHouse.EVENT_AUCTION_PAYOUT,
                "test-payout", BigDecimal.valueOf(19), true, null, "", null));
        var report = new CompoundTag();
        MarketHistory.describe(rows, sample, best, viewer, report);
        if (Config.priceHistory) helper.assertTrue(java.util.Arrays.equals(report.getLongArray("sales"), new long[]{20}), "Paid sales only");
        helper.assertTrue(report.getCompound("receipt").getString("gross").equals("20"), "Winner receipt");
        var stranger = new CompoundTag();
        MarketHistory.describe(rows, sample, best, UUID.randomUUID(), stranger);
        helper.assertTrue(!stranger.contains("receipt"), "Private receipts");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void marketUpdateCodec(GameTestHelper helper) {
        var house = new AuctionHouse();
        var lot = lot(2, 100);
        house.addEscrowedAuctionForTesting(lot);
        var before = AuctionSnapshotPayload.fromSnapshot(house.buildSnapshot(null, null, AuctionUiQuery.defaults(), "", true));
        long revision = house.marketRevision();
        lot.setDescription("updated");
        helper.assertTrue(house.marketRevision() != revision, "Revision");
        var after = AuctionSnapshotPayload.fromSnapshot(house.buildSnapshot(null, null, AuctionUiQuery.defaults(), "", true));
        var buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            AuctionDelta.CODEC.encode(buf, AuctionDelta.between(before, after, true));
            var result = AuctionDelta.CODEC.decode(buf).apply(before);
            helper.assertTrue(result.browseListings().getFirst().description().equals("updated") && result.rules().equals(after.rules()), "Delta round trip");
        } finally {
            buf.release();
        }
        helper.succeed();
    }
}
