package net.austizz.ultimate_auction_system.display;

import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.austizz.ultimate_auction_system.registry.UasBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = UltimateAuctionSystem.MODID)
public final class AuctionDisplayEvents {
    private AuctionDisplayEvents() {
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.getState().is(UasBlocks.AUCTION_DISPLAY.get())) return;
        if (event.getPlayer() instanceof ServerPlayer player
                && event.getLevel().getBlockEntity(event.getPos()) instanceof AuctionDisplayBlockEntity display
                && !display.canRemove(player)) event.setCanceled(true);
    }

    // Old builds did not tag their entities. Require the exact UAS style AND translation keys.
    // The entity may load long after its root, or in a different chunk, or have no root left.
    @SubscribeEvent
    public static void onLegacyLabel(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getEntity() instanceof TextDisplay label)
                || !label.isSilent() || !label.isNoGravity() || !label.isInvulnerable()) return;
        CompoundTag tag = label.saveWithoutId(new CompoundTag());
        if (tag.getInt("background") != 0x400B1724 || tag.getInt("line_width") != 320
                || !tag.getBoolean("shadow") || !"center".equals(tag.getString("billboard"))) return;
        String text = tag.getString("text");
        if (text.contains("\"translate\":\"No Auction currently Displayed.\"")
                || (text.contains("\"translate\":\"Highest bid: {0}: {1}\"")
                && text.contains("\"translate\":\"Ends in: {0}\""))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLegacyMarkers(ChunkEvent.Load event) {
        if (event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)) return;
        Block marker = UasBlocks.AUCTION_DISPLAY_PART.get();
        List<BlockPos> markers = new ArrayList<>();
        // findBlocks checks section palettes first. Never access the level during chunk promotion.
        event.getChunk().findBlocks(state -> state.is(marker), (pos, state) -> markers.add(pos.immutable()));
        if (markers.isEmpty()) return;
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (!level.isLoaded(markers.getFirst())) return;
            for (BlockPos pos : markers) {
                if (level.getBlockState(pos).is(marker)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }));
    }
}
