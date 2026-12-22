package net.austizz.ultimate_auction_system;

import net.austizz.ultimate_auction_system.display.AuctionDisplayBlockEntity;
import net.austizz.ultimate_auction_system.display.AuctionDisplayEvents;
import net.austizz.ultimate_auction_system.display.DisplayTargets;
import net.austizz.ultimate_auction_system.registry.UasBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@GameTestHolder(UltimateAuctionSystem.MODID)
@PrefixGameTestTemplate(false)
public final class AuctionDisplayGameTests {
    @GameTest(template = "empty")
    public static void duplicateLabels(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, UasBlocks.AUCTION_DISPLAY.get().defaultBlockState());
        var display = (AuctionDisplayBlockEntity) level.getBlockEntity(pos);
        AuctionDisplayBlockEntity.serverTick(level, pos, display.getBlockState(), display);
        AABB area = new AABB(pos).inflate(2);
        var unrelated = oldLabel(level, pos, "{\"text\":\"Test\"}");
        level.addLegacyChunkEntities(Stream.of(
                oldLabel(level, pos, "{\"translate\":\"No Auction currently Displayed.\"}"),
                oldLabel(level, pos, "{\"translate\":\"Highest bid: {0}: {1}\",\"extra\":[{\"translate\":\"Ends in: {0}\"}]}"),
                unrelated));
        helper.runAfterDelay(22, () -> {
            var labels = level.getEntitiesOfClass(TextDisplay.class, area);
            helper.assertTrue(labels.size() == 1 && labels.contains(unrelated), "Unexpected labels = " + labels.size());
            unrelated.discard();
            helper.succeed();
        });
    }

    private static TextDisplay oldLabel(ServerLevel level, BlockPos pos, String text) {
        TextDisplay label = EntityType.TEXT_DISPLAY.create(level);
        label.setPos(pos.getX() + 0.5, pos.getY() + 1.65, pos.getZ() + 0.5);
        CompoundTag tag = label.saveWithoutId(new CompoundTag());
        tag.putString("text", text);
        tag.putInt("line_width", 320);
        tag.putInt("background", 0x400B1724);
        tag.putBoolean("shadow", true);
        tag.putString("billboard", "center");
        label.load(tag);
        label.setSilent(true);
        label.setNoGravity(true);
        label.setInvulnerable(true);
        return label;
    }

    @GameTest(template = "empty")
    public static void markerMigration(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, UasBlocks.AUCTION_DISPLAY_PART.get().defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        AuctionDisplayEvents.onLegacyMarkers(new ChunkEvent.Load(level.getChunkAt(pos), false));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(level.getBlockState(pos).isAir(), "Legacy marker left in world");
            helper.assertTrue(level.getBlockState(pos.above()).is(Blocks.STONE), "Adjacent block changed");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void virtualTarget(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, UasBlocks.AUCTION_DISPLAY.get().defaultBlockState());
        var display = (AuctionDisplayBlockEntity) level.getBlockEntity(pos);
        CompoundTag tag = new CompoundTag();
        tag.putInt("SizeX", 16);
        tag.putInt("SizeY", 3);
        tag.putInt("SizeZ", 5);
        display.loadWithComponents(tag, level.registryAccess());
        BlockPos second = pos.east();
        level.setBlockAndUpdate(second, UasBlocks.AUCTION_DISPLAY.get().defaultBlockState());
        var overlapping = (AuctionDisplayBlockEntity) level.getBlockEntity(second);
        overlapping.loadWithComponents(tag, level.registryAccess());
        helper.runAfterDelay(2, () -> {
            var targets = DisplayTargets.of(level);
            var eye = Vec3.atLowerCornerOf(pos).add(19, 2, 4);
            var direction = new Vec3(-1, 0, 0);
            var miss = BlockHitResult.miss(eye.add(-5, 0, 0), Direction.EAST, pos.east(14));
            var wall = new BlockHitResult(eye.add(-2, 0, 0), Direction.EAST, pos.east(16), false);
            helper.assertTrue(targets.pick(eye, direction, 4, miss) == overlapping, "Nearest overlapping face");
            level.removeBlock(second, false);
            helper.assertTrue(targets.pick(eye, direction, 4, miss) == display, "Missed far face");
            helper.assertTrue(targets.pick(eye, direction, 2, miss) == null, "Beyond reach");
            helper.assertTrue(targets.pick(eye, direction, 4, wall) == null, "Through wall");
            helper.assertTrue(targets.pick(eye.add(0, 2, 0), direction, 4, miss) == null, "Above box");
            helper.assertTrue(targets.pick(eye.add(-4, 0, 0), direction.reverse(), 4, miss) == display, "Inside box");
            level.removeBlock(pos, false);
            helper.assertTrue(targets.pick(eye, direction, 4, miss) == null, "Stale target");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void displaySelections(GameTestHelper helper) {
        var house = new AuctionHouse();
        var now = LocalDateTime.now();
        var a = new AuctionItem(new ItemStack(Items.DIAMOND), "", now.plusHours(1), now, BigDecimal.TEN, UUID.randomUUID());
        var b = new AuctionItem(new ItemStack(Items.GOLD_INGOT), "", now.plusHours(2), now, BigDecimal.ONE, UUID.randomUUID());
        var sealed = new AuctionItem(UUID.randomUUID(), List.of(new ItemStack(Items.COAL)), "", "",
                now.plusHours(3), now, BigDecimal.ONE, UUID.randomUUID(), UUID.randomUUID(),
                BigDecimal.ZERO, BigDecimal.ZERO, AuctionFormat.SEALED_BID);
        sealed.recordSealedBid(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.valueOf(500));
        house.addEscrowedAuctionForTesting(a);
        house.addEscrowedAuctionForTesting(b);
        house.addEscrowedAuctionForTesting(sealed);
        var first = house.displayAuctions();
        helper.assertTrue(first == house.displayAuctions(), "Stable selections should be shared");
        helper.assertTrue(first.highestBid() == a && first.endingSoon() == a, "Public price and end order");
        b.toggleNotificationSubscriber(UUID.randomUUID());
        helper.assertTrue(house.displayAuctions().mostWatched() == b, "Subscription must invalidate selection");
        b.recordBid(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.valueOf(100));
        helper.assertTrue(house.displayAuctions().highestBid() == b, "Bid must invalidate selection");
        b.setState(AuctionState.ENDED);
        house.removeAuctionItem(a);
        helper.assertTrue(house.displayAuctions().active().equals(List.of(sealed)), "Removed and ended auctions");
        helper.assertTrue(DisplayAuctions.select(List.of(sealed), now.plusDays(1)).active().isEmpty(), "Expiry");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void displayOutsideFirstPage(GameTestHelper helper) {
        var house = new AuctionHouse();
        var now = LocalDateTime.now();
        UUID lastId = null;
        for (int i = 1; i <= 121; i++) {
            var item = new AuctionItem(new ItemStack(Items.DIAMOND), "", now.plusMinutes(i), now, BigDecimal.TEN, UUID.randomUUID());
            house.addEscrowedAuctionForTesting(item);
            lastId = item.getAuctionId();
        }
        var snapshot = house.buildSnapshot(null, null, null, "", true, false, lastId);
        helper.assertTrue(snapshot.browseListings().size() == 120, "Browse page limit");
        helper.assertTrue(snapshot.browseListings().getFirst().auctionId().equals(lastId), "Missing focused auction");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void displayFootprint(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, UasBlocks.AUCTION_DISPLAY.get().defaultBlockState());
        var display = (AuctionDisplayBlockEntity) level.getBlockEntity(pos);
        CompoundTag tag = new CompoundTag();
        tag.putInt("SizeX", 3);
        tag.putInt("SizeY", 3);
        tag.putInt("SizeZ", 3);
        display.loadWithComponents(tag, level.registryAccess());
        AuctionDisplayBlockEntity.serverTick(level, pos, display.getBlockState(), display);
        long markers = BlockPos.betweenClosedStream(pos, pos.offset(2, 2, 2))
                .filter(p -> level.getBlockState(p).is(UasBlocks.AUCTION_DISPLAY_PART.get())).count();
        helper.assertTrue(markers == 0, "Extra blocks = " + markers);
        helper.succeed();
    }
}
