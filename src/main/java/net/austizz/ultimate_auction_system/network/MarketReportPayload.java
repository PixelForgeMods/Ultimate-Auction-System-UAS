package net.austizz.ultimate_auction_system.network;

import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** On-demand, player-specific data for the market tools. No client-supplied NBT. */
public record MarketReportPayload(int request, CompoundTag data) implements CustomPacketPayload {
    public static final Type<MarketReportPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(UltimateAuctionSystem.MODID, "market_report"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarketReportPayload> CODEC = StreamCodec.of(
            (buf, report) -> {
                buf.writeVarInt(report.request);
                buf.writeNbt(report.data);
            }, buf -> new MarketReportPayload(buf.readVarInt(), buf.readNbt()));
    @Override public Type<MarketReportPayload> type() { return TYPE; }
}
