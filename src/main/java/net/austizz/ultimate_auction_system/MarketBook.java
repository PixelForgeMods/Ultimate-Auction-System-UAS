package net.austizz.ultimate_auction_system;

import net.austizz.ultimate_auction_system.network.MarketRequestPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.math.BigDecimal;
import java.util.*;

/** Server-thread only. Instructions authorize one purchase or bids on one auction.
 * Cash stays in UBS until the ordinary escrow / buyout path succeeds. */
public final class MarketBook extends SavedData {
    private final Map<UUID, Map<UUID, CompoundTag>> books = new HashMap<>();
    private final Map<ServerPlayer, Integer> lastRequest = new WeakHashMap<>();
    private final Map<UUID, Long> checked = new HashMap<>();
    private static final int LIMIT = 8;
    private final Map<UUID, Deque<UUID>> pendingClaims = new LinkedHashMap<>();
    private boolean reconcileOrders;
    private int nextPlayer;
    private final Map<UUID, Integer> offsets = new HashMap<>();

    public static MarketBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MarketBook::new, MarketBook::load, null), "uas_market");
    }

    static MarketBook load(CompoundTag root, HolderLookup.Provider registries) {
        MarketBook book = new MarketBook();
        for (var raw : root.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            if (entry.hasUUID("owner") && entry.hasUUID("id"))
                book.entries(entry.getUUID("owner")).put(entry.getUUID("id"), entry);
        }
        book.reconcileOrders = !book.books.isEmpty();
        return book;
    }

    private Map<UUID, CompoundTag> entries(UUID owner) {
        return books.computeIfAbsent(owner, ignored -> new LinkedHashMap<>());
    }

    @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        books.values().forEach(book -> book.values().forEach(row -> list.add(row.copy())));
        root.put("entries", list);
        return root;
    }

    public CompoundTag handle(AuctionHouse house, ServerPlayer player, MarketRequestPayload request) {
        var report = new CompoundTag();
        int tick = player.server.getTickCount();
        Integer last = lastRequest.get(player);
        if (last != null && tick - last < 2) {
            report.putString("error", "Please try again.");
            return report;
        }
        lastRequest.put(player, tick);
        UUID owner = player.getUUID();
        var rows = entries(owner);
        var searches = AuctionSavedSearchSavedData.get(player.server).list(owner);
        if (rows.values().removeIf(row -> "ALERT".equals(row.getString("kind"))
                && searches.stream().noneMatch(search -> search.searchId().equals(row.getUUID("id"))))) setDirty();
        AuctionItem item = house.getAuctionItem(request.auctionId());
        int slot = request.slot();
        ItemStack sample = item != null && !item.isBundle() ? item.getItem()
                : request.auctionId() == null && slot >= 0 && slot < 36 ? player.getInventory().getItem(slot) : ItemStack.EMPTY;
        String action = request.action();
        if (action.equals("CLAIM")) {
            if (house.tradingBlocked()) report.putString("error", "Instruction unavailable.");
            else {
                var queue = pendingClaims.computeIfAbsent(owner, ignored -> claimable(house, owner));
                report.putInt("claimed", claimBatch(house, player, queue));
                report.putInt("queued", queue.size());
                if (queue.isEmpty()) pendingClaims.remove(owner);
            }
        } else if (!action.equals("VIEW")) {
            String error = update(house, player, rows, request, item, sample, searches);
            if (error != null) report.putString("error", error);
            else {
                report.putBoolean("saved", true);
                setDirty();
            }
        }
        if (item != null || !sample.isEmpty()) MarketHistory.describe(house.marketItems(), sample, item, owner, report);
        report.putBoolean("single", !sample.isEmpty());
        ListTag visible = new ListTag();
        for (var entry : rows.values()) {
            if ("ALERT".equals(entry.getString("kind"))) continue;
            var row = entry.copy();
            row.remove("sample");
            row.remove("account");
            row.remove("owner");
            visible.add(row);
        }
        for (var search : searches) {
            var row = new CompoundTag();
            row.putString("kind", "ALERT");
            row.putString("name", search.name());
            row.putUUID("id", search.searchId());
            row.putBoolean("enabled", rows.containsKey(search.searchId()));
            visible.add(row);
        }
        report.put("entries", visible);
        return report;
    }

    private String update(AuctionHouse house, ServerPlayer player, Map<UUID, CompoundTag> rows,
                          MarketRequestPayload request, AuctionItem item, ItemStack sample, List<AuctionSavedSearch> searches) {
        UUID id = request.entryId();
        if ("REMOVE".equals(request.action())) {
            if (id == null || rows.remove(id) == null) return "Instruction unavailable.";
            checked.remove(id);
            return null;
        }
        String kind = request.action();
        UUID owner = player.getUUID();
        if ("ALERT".equals(kind)) {
            if (!Config.searchAlerts || searches.stream().noneMatch(s -> s.searchId().equals(request.entryId()))) return "Instruction unavailable.";
            if (rows.remove(id) != null) return null;
        } else {
            if (rows.values().stream().filter(r -> kind.equals(r.getString("kind"))).count() >= LIMIT)
                return "Limit reached. Remove an entry first.";
            id = UUID.randomUUID();
        }
        var entry = new CompoundTag();
        entry.putUUID("owner", owner);
        entry.putUUID("id", id);
        entry.putString("kind", kind);
        switch (kind) {
            case "ALERT" -> {}
            case "TEMPLATE" -> {
                var draft = request.draft();
                if (!Config.listingTemplates || draft == null || draft.title().length() > 80
                        || !draft.start().matches("[0-9]{1,15}") || !draft.buyout().matches("[0-9]{0,15}")
                        || !draft.reserve().matches("[0-9]{0,15}")) return "Check your listing prices.";
                entry.putString("name", draft.title());
                entry.putString("start", draft.start());
                entry.putString("buyout", draft.buyout());
                entry.putString("reserve", draft.reserve());
                entry.putString("description", draft.description());
                entry.putString("format", draft.sealed() ? "SEALED" : "NORMAL");
                entry.putInt("minutes", Math.clamp(draft.minutes(), Config.minAuctionDurationMinutes, Math.max(Config.minAuctionDurationMinutes, Config.maxAuctionDurationHours * 60)));
            }
            case "AUTO", "ORDER" -> {
                if (house.tradingBlocked() || item == null || request.accountId() == null || !request.amount().matches("[1-9][0-9]{0,14}")
                        || !house.validMarketAccount(owner, request.accountId()))
                    return "Check the account and limit.";
                long cap = Long.parseLong(request.amount());
                if (kind.equals("AUTO")) {
                    if (!Config.autoBids || item.isSealedBid() || owner.equals(item.getPlayerId())
                            || item.getState() != AuctionState.ACTIVE || item.isExpired()
                            || nextPrice(house, item).compareTo(BigDecimal.valueOf(cap)) > 0) return "Instruction unavailable.";
                    if (rows.values().stream().anyMatch(row -> row.hasUUID("listing") && item.getAuctionId().equals(row.getUUID("listing"))))
                        return "Remove your previous auto-bid first.";
                    entry.putUUID("listing", item.getAuctionId());
                } else {
                    if (!Config.buyOrders || sample.isEmpty()) return "Instruction unavailable.";
                    var encoded = UasItemStackNbt.saveOptional(sample, player.registryAccess());
                    if (encoded.isEmpty() || encoded.sizeInBytes() > 65536) return "Instruction unavailable.";
                    if (rows.values().stream().anyMatch(row -> encoded.equals(row.get("sample"))))
                        return "Remove your previous order first.";
                    entry.put("sample", encoded);
                }
                entry.putUUID("account", request.accountId());
                entry.putLong("cap", cap);
                entry.putString("name", item.getTotalItemCount() + " × " + item.getDisplayTitle());
            }
            default -> { return "Instruction unavailable."; }
        }
        rows.put(id, entry);
        return null;
    }

    private Deque<UUID> claimable(AuctionHouse house, UUID owner) {
        var queue = new ArrayDeque<UUID>();
        for (var item : house.marketItems()) {
            boolean won = item.getHighestBidderId() != null && item.isReserveMet();
            if (AuctionHouse.canViewerClaimAuction(item.getState(), item.isExpired(), won && owner.equals(item.getHighestBidderId()),
                    owner.equals(item.getPlayerId()), won)) queue.add(item.getAuctionId());
        }
        return queue;
    }

    private int claimBatch(AuctionHouse house, ServerPlayer player, Deque<UUID> queue) {
        int claimed = 0;
        var delivery = AuctionDeliverySavedData.get(player.server);
        for (int i = 0; i < 8 && !queue.isEmpty(); i++) {
            if (house.claimAuction(player, queue.remove(), delivery).success()) claimed++;
        }
        return claimed;
    }

    private void continueClaims(MinecraftServer server, AuctionHouse house) {
        // Rotate after one batch per player. Eligibility is checked again by the normal claim path.
        int batches = Math.min(4, pendingClaims.size());
        for (int i = 0; i < batches; i++) {
            UUID id = pendingClaims.keySet().iterator().next();
            var queue = pendingClaims.remove(id);
            var player = server.getPlayerList().getPlayer(id);
            if (player == null) continue;
            int count = claimBatch(house, player, queue);
            if (!queue.isEmpty()) pendingClaims.put(id, queue);
            player.displayClientMessage(Component.translatable("Collected {0} • {1} queued", count, queue.size()), true);
        }
    }

    void notifySearches(AuctionHouse house, MinecraftServer server, AuctionItem item) {
        for (var viewer : server.getPlayerList().getPlayers()) {
            UUID id = viewer.getUUID();
            if (id.equals(item.getPlayerId()) || !books.containsKey(id)
                    || AuctionAdminSavedData.isBlocked(server, id, AuctionBanAction.WATCH)) continue;
            for (var search : AuctionSavedSearchSavedData.get(server).list(id)) {
                if (entries(id).containsKey(search.searchId()) && house.matchesSavedSearch(item, search.toQuery())) {
                    viewer.sendSystemMessage(Component.translatable("New match for {0} • {1}", search.name(), item.getDisplayTitle()));
                    break;
                }
            }
        }
    }

    void tick(MinecraftServer server, AuctionHouse house) {
        if (house.tradingBlocked()) return;
        continueClaims(server, house);
        if (books.isEmpty()) return;
        if (reconcileOrders) {
            // Auction and instruction saves can be a generation apart after an interrupted world save.
            // A completed purchase in the auction store always takes precedence over an old order.
            for (var item : house.marketItems()) {
                if (item.filledOrder() == null) continue;
                var owner = books.get(item.getHighestBidderId());
                if (owner != null && owner.remove(item.filledOrder()) != null) setDirty();
            }
            reconcileOrders = false;
        }
        int budget = 8;
        var players = server.getPlayerList().getPlayers();
        for (int n = 0; n < players.size(); n++) {
            var player = players.get(Math.floorMod(nextPlayer++, players.size()));
            var rows = books.get(player.getUUID());
            if (rows == null || rows.isEmpty()) continue;
            var queue = List.copyOf(rows.values());
            int start = offsets.getOrDefault(player.getUUID(), 0);
            for (int i = 0; i < queue.size(); i++) {
                var entry = queue.get((start + i) % queue.size());
                String kind = entry.getString("kind");
                boolean auto = kind.equals("AUTO");
                if (!(auto && Config.autoBids || kind.equals("ORDER") && Config.buyOrders)) continue;
                UUID id = entry.getUUID("id");
                if (Objects.equals(checked.get(id), house.marketRevision())) continue;
                budget--;
                checked.put(id, house.marketRevision());
                if (execute(house, player, entry, auto)) {
                    rows.remove(id);
                    checked.remove(id);
                    setDirty();
                }
                if (budget == 0) {
                    offsets.put(player.getUUID(), (start + i + 1) % queue.size());
                    return;
                }
            }
        }
    }

    private static BigDecimal nextPrice(AuctionHouse house, AuctionItem item) {
        BigDecimal step = house.minimumAcceptedBid(item).max(BigDecimal.ONE);
        return item.getBuyoutPrice().map(step::min).orElse(step);
    }

    private boolean execute(AuctionHouse house, ServerPlayer player, CompoundTag entry, boolean auto) {
        BigDecimal cap = BigDecimal.valueOf(entry.getLong("cap"));
        AuctionItem item;
        BigDecimal bid = null;
        if (auto) {
            item = house.getAuctionItem(entry.getUUID("listing"));
            if (item == null || item.isExpired() || item.getState() != AuctionState.ACTIVE || item.isSealedBid()) return true;
            if (player.getUUID().equals(item.getHighestBidderId())) return false;
            bid = nextPrice(house, item);
            if (bid.compareTo(cap) > 0) {
                player.sendSystemMessage(Component.translatable("Auto-bid limit reached • {0}", entry.getString("name")));
                return true;
            }
        } else {
            var sample = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("sample"));
            if (sample.isEmpty()) return true;
            item = cheapest(house.marketItems(), sample, player.getUUID(), cap);
            if (item == null) return false;
        }
        var buyout = item.getBuyoutPrice();
        boolean useBid = auto && (buyout.isEmpty() || bid.compareTo(buyout.get()) < 0);
        if (!AuctionRateLimiter.checkAndMark(player, useBid ? AuctionRateLimiter.Action.BID : AuctionRateLimiter.Action.BUYOUT).success()) {
            checked.remove(entry.getUUID("id"));
            return false;
        }
        UUID account = entry.getUUID("account");
        var result = useBid ? house.placeBidWithEscrow(player, item.getAuctionId(), bid, account)
                : house.buyout(player, item.getAuctionId(), account);
        if (!auto && player.getUUID().equals(item.getHighestBidderId())) item.markOrderFilled(entry.getUUID("id"));
        if (!result.success()) {
            player.sendSystemMessage(Component.translatable("Instruction stopped • {0}", entry.getString("name")));
            return true;
        }
        return !auto || item.getState() != AuctionState.ACTIVE;
    }

    static AuctionItem cheapest(Collection<AuctionItem> listings, ItemStack sample, UUID owner, BigDecimal cap) {
        AuctionItem best = null;
        for (var item : listings) {
            if (item.getState() != AuctionState.ACTIVE || item.isSealedBid() || item.getBuyoutPrice().isEmpty()
                    || owner.equals(item.getPlayerId()) || owner.equals(item.getHighestBidderId())
                    || !item.matchesLot(sample) || item.isExpired()) continue;
            BigDecimal price = item.getBuyoutPrice().orElseThrow();
            if (price.compareTo(cap) <= 0 && (best == null || price.compareTo(best.getBuyoutPrice().orElseThrow()) < 0)) best = item;
        }
        return best;
    }
}
