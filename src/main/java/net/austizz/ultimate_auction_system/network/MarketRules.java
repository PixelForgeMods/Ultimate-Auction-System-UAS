package net.austizz.ultimate_auction_system.network;

import net.austizz.ultimate_auction_system.Config;
import net.minecraft.network.RegistryFriendlyByteBuf;

public record MarketRules(long increment, int minMinutes, int maxHours, double cancellationFee, double tax,
                          boolean reserves, boolean sealed, boolean autoBids, boolean orders, boolean history,
                          boolean alerts, boolean templates, int window, int extension, int maxExtensions) {
    public static MarketRules current() {
        return new MarketRules(Math.max(1, Config.minimumBidIncrementDollars), Math.max(5, Config.minAuctionDurationMinutes),
                Math.max(1, Config.maxAuctionDurationHours), Config.cancellationFeeRate, Config.salesTaxRate,
                Config.reservePricesEnabled, Config.sealedBidAuctionsEnabled, Config.autoBids, Config.buyOrders,
                Config.priceHistory, Config.searchAlerts, Config.listingTemplates,
                Config.antiSnipe ? Config.snipeWindowSeconds : 0, Config.extensionSeconds, Config.maxExtensions);
    }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarLong(increment);
        buf.writeVarInt(minMinutes);
        buf.writeVarInt(maxHours);
        buf.writeDouble(cancellationFee);
        buf.writeDouble(tax);
        for (boolean flag : new boolean[]{reserves, sealed, autoBids, orders, history, alerts, templates}) buf.writeBoolean(flag);
        buf.writeVarInt(window);
        buf.writeVarInt(extension);
        buf.writeVarInt(maxExtensions);
    }

    static MarketRules read(RegistryFriendlyByteBuf buf) {
        return new MarketRules(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }
}
