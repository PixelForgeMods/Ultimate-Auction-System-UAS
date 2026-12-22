package net.austizz.ultimate_auction_system.network;

import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** Only the server resolves the item, player and escrow. Draft fields are present for template saves only. */
public record MarketRequestPayload(int request, String action, UUID auctionId, UUID entryId, int slot,
                                   UUID accountId, String amount, Draft draft) implements CustomPacketPayload {
    public record Draft(String title, String start, String buyout, String reserve, boolean sealed,
                        int minutes, String description) {}

    public static final Type<MarketRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
            UltimateAuctionSystem.MODID, "market_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarketRequestPayload> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeVarInt(message.request);
                buf.writeUtf(message.action, 16);
                UasNetworkCodecs.OPTIONAL_UUID_CODEC.encode(buf, message.auctionId);
                UasNetworkCodecs.OPTIONAL_UUID_CODEC.encode(buf, message.entryId);
                buf.writeInt(message.slot);
                UasNetworkCodecs.OPTIONAL_UUID_CODEC.encode(buf, message.accountId);
                buf.writeUtf(message.amount, 15);
                var draft = message.draft;
                buf.writeBoolean(draft != null);
                if (draft != null) {
                    buf.writeUtf(draft.title, 128);
                    buf.writeUtf(draft.start, 64);
                    buf.writeUtf(draft.buyout, 64);
                    buf.writeUtf(draft.reserve, 64);
                    buf.writeBoolean(draft.sealed);
                    buf.writeVarInt(draft.minutes);
                    buf.writeUtf(draft.description, AuctionActionPayload.MAX_DESCRIPTION_LENGTH);
                }
            }, buf -> new MarketRequestPayload(buf.readVarInt(), buf.readUtf(16),
                    UasNetworkCodecs.OPTIONAL_UUID_CODEC.decode(buf), UasNetworkCodecs.OPTIONAL_UUID_CODEC.decode(buf),
                    buf.readInt(), UasNetworkCodecs.OPTIONAL_UUID_CODEC.decode(buf), buf.readUtf(15),
                    buf.readBoolean() ? new Draft(buf.readUtf(128), buf.readUtf(64), buf.readUtf(64), buf.readUtf(64),
                            buf.readBoolean(), buf.readVarInt(), buf.readUtf(AuctionActionPayload.MAX_DESCRIPTION_LENGTH)) : null));

    @Override public Type<MarketRequestPayload> type() { return TYPE; }
}
