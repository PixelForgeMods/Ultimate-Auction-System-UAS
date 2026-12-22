package net.austizz.ultimate_auction_system.client;

import net.austizz.ultimate_auction_system.banking.UasMoneyFormatter;
import net.austizz.ultimate_auction_system.network.AuctionEntrySummary;
import net.austizz.ultimate_auction_system.network.MarketRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;
import static net.austizz.ultimate_auction_system.client.AuctionButton.Style;

/** A single modal shared by browsing, auction details and the listing editor. */
final class MarketPanel {
    private enum Page {
        PRICE("Sale prices"), SELLER("Seller"), AUTO("Auto-bids"), ORDER("Buy orders"),
        RECEIPT("Receipt"), TEMPLATE("Templates"), ALERT("Search alerts"), CLAIM("Claim all");
        final String key;
        Page(String key) { this.key = key; }
    }

    private final AuctionHouseScreen host;
    private final Font font;
    private final AuctionEntrySummary listing;
    private final MarketRules rules;
    private final boolean editing;
    private final List<Page> pages = new ArrayList<>();
    private Page page;
    private CompoundTag data;
    private PriceChart chart;
    private List<CompoundTag> rows = List.of();
    private int left, top, width, bottom, offset, capacity, timeout;
    private String amount = "";
    private boolean review, error;
    private Component status = Component.empty();

    MarketPanel(AuctionHouseScreen host, Font font, MarketRules rules, AuctionEntrySummary listing, boolean editing) {
        this.host = host;
        this.font = font;
        this.rules = rules;
        this.listing = listing;
        this.editing = editing;
        if ((listing != null || editing) && rules.history()) pages.add(Page.PRICE);
        if (listing != null) {
            pages.add(Page.SELLER);
            if (rules.autoBids() && !listing.viewerIsSeller() && !listing.sealedBid() && listing.canBid()) pages.add(Page.AUTO);
            if (rules.orders() && !listing.bundle()) pages.add(Page.ORDER);
            if (listing.viewerIsSeller() || listing.viewerIsHighestBidder()) pages.add(Page.RECEIPT);
        } else if (editing) {
            if (rules.templates()) pages.add(Page.TEMPLATE);
        } else {
            if (rules.orders()) pages.add(Page.ORDER);
            if (rules.autoBids()) pages.add(Page.AUTO);
            if (rules.alerts()) pages.add(Page.ALERT);
            pages.add(Page.CLAIM);
        }
        if (pages.isEmpty()) pages.add(Page.PRICE);
        page = pages.getFirst();
    }

    void request(String action, UUID id) {
        if (timeout > 0) return;
        timeout = 120;
        status = tr("Loading…");
        error = false;
        host.requestTools(action, id, amount);
        host.rebuildWidgets();
    }

    void tick() {
        if (timeout > 0 && --timeout == 0) {
            error = true;
            status = tr("Please try again.");
            host.rebuildWidgets();
        }
    }

    void receive(CompoundTag report) {
        timeout = 0;
        error = report.contains("error");
        if (report.contains("entries")) {
            data = report;
            chart = PriceChart.of(data.getLongArray("sales"));
        }
        status = error ? tr(report.getString("error")) : report.contains("claimed")
                ? tr("Lots claimed • {0}", report.getInt("claimed")) : report.getBoolean("saved") ? tr("Updated.") : Component.empty();
        if (report.getInt("queued") > 0) status = tr("Collected {0} • {1} queued", report.getInt("claimed"), report.getInt("queued"));
        if (!status.getString().isBlank()) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    error ? SoundEvents.NOTE_BLOCK_BASS.value() : SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f));
        }
        if (!error && review) {
            review = false;
            amount = "";
        }
        host.rebuildWidgets();
    }

    void next(int direction) {
        if (timeout == 0) select(pages.get(Math.floorMod(pages.indexOf(page) + direction, pages.size())));
    }

    private void select(Page target) {
        page = target;
        offset = 0;
        amount = "";
        review = false;
        status = Component.empty();
        host.rebuildWidgets();
    }

    private AuctionButton button(int x, int y, int w, String key, Style style, Runnable action) {
        AuctionButton b = host.addAuctionButton(x, y, w, 20, key, style, ignored -> action.run());
        b.active = timeout == 0;
        if (font.width(b.getMessage()) > w - 10) b.setTooltip(Tooltip.create(b.getMessage()));
        return b;
    }

    void widgets(int x, int y, int w, int h) {
        left = x + 14;
        width = w - 28;
        top = y + 67;
        bottom = y + h - 49;
        int footer = y + h - 32;
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            int a = width * i / pages.size(), b = width * (i + 1) / pages.size();
            button(left + a, y + 39, b - a - 2, p.key, p == page ? Style.TAB_ACTIVE : Style.DARK, () -> select(p))
                    .setTooltip(Tooltip.create(tr("{0} • PgUp / PgDn", tr(p.key))));
        }
        button(left, footer, 72, "Back", Style.GRAY, () -> {
            if (review) select(page);
            else host.closeModal();
        }).active = true;
        if (data == null) {
            if (timeout == 0) button(left + width - 84, footer, 84, "Refresh", Style.GRAY, () -> request("VIEW", null));
            return;
        }
        if (page == Page.PRICE && editing && chart.prices().length > 0) {
            button(left + width - 120, footer, 120, "Use prices", Style.GREEN,
                    () -> host.applyListing(Long.toString(chart.opening()), Long.toString(chart.buyout()), null));
        } else if (page == Page.CLAIM) {
            button(left + width - 100, footer, 100, "Claim all", Style.GREEN, () -> request("CLAIM", null));
        } else if (listing != null && (page == Page.AUTO || page == Page.ORDER)) {
            spendingWidgets(footer);
        } else if (page == Page.TEMPLATE || page == Page.ALERT || page == Page.AUTO || page == Page.ORDER) {
            if (page == Page.TEMPLATE) button(left + width - 112, footer, 112, "Save template", Style.GREEN, () -> request("TEMPLATE", null));
            rows = data.getList("entries", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                    .filter(r -> page.name().equals(r.getString("kind"))).toList();
            capacity = Math.max(1, (bottom - top - 26) / 28);
            offset = Math.min(offset, Math.max(0, rows.size() - 1) / capacity * capacity);
            for (int i = offset; i < Math.min(offset + capacity, rows.size()); i++) {
                var row = rows.get(i);
                int rowY = top + 3 + 28 * (i - offset);
                if (page == Page.ALERT) {
                    boolean on = row.getBoolean("enabled");
                    button(left + width - 85, rowY, 80, on ? "Enabled" : "Disabled", on ? Style.GREEN : Style.GRAY,
                            () -> request("ALERT", row.getUUID("id")));
                } else {
                    if (page == Page.TEMPLATE) button(left + width - 169, rowY, 82, "Apply", Style.GREEN,
                            () -> host.applyListing(row.getString("start"), row.getString("buyout"), row));
                    button(left + width - 84, rowY, 79, "Remove", Style.RED, () -> request("REMOVE", row.getUUID("id")));
                }
            }
            if (rows.size() > capacity) {
                button(left, bottom - 20, 84, "Previous page", Style.GRAY, () -> { offset -= capacity; host.rebuildWidgets(); }).active &= offset > 0;
                button(left + width - 84, bottom - 20, 84, "Next", Style.GRAY, () -> { offset += capacity; host.rebuildWidgets(); }).active &= offset + capacity < rows.size();
            }
        }
    }

    private void spendingWidgets(int footer) {
        if (review) {
            button(left + width - 118, footer, 118, page == Page.AUTO ? "Enable auto-bid" : "Place order", Style.GREEN,
                    () -> request(page.name(), null)).active &= host.canFundTools();
            return;
        }
        int fieldWidth = Math.min(148, width / 2);
        var field = new AuctionEditBox(font, left, bottom - 21, fieldWidth, 20, tr("Spending limit"));
        field.setMaxLength(15);
        field.setFilter(s -> s.matches("[0-9]*"));
        field.setValue(amount);
        field.setHint(tr("Spending limit"));
        host.addToolField(field);
        button(left + fieldWidth + 6, bottom - 21, width - fieldWidth - 6, "Change account", Style.GRAY, host::openAccountSelector);
        var confirm = button(left + width - 100, footer, 100, "Review", Style.GREEN, () -> {
            review = true;
            host.rebuildWidgets();
        });
        confirm.active &= host.canFundTools() && amount.matches("[1-9][0-9]*");
        field.setResponder(s -> {
            amount = s;
            confirm.active = timeout == 0 && host.canFundTools() && s.matches("[1-9][0-9]*");
        });
    }

    private static Component tr(String key, Object... args) { return Component.translatable(key, args); }
    private static String cash(long value) { return UasMoneyFormatter.display(BigDecimal.valueOf(value)); }
    private void line(GuiGraphics g, Component label, int y, int color, int span) {
        g.drawString(font, font.plainSubstrByWidth(label.getString(), span), left + 5, y, color, false);
    }
    private void pair(GuiGraphics g, int y, String label, String value) {
        inset(g, left, y, width, 21);
        line(g, tr(label), y + 7, MUTED, width / 2);
        g.drawString(font, value, left + width - 6 - font.width(value), y + 7, GREEN, false);
    }
    private void message(GuiGraphics g, Component text, int y, int maxY) {
        for (var line : font.split(text, width - 16)) {
            if (y + 9 > maxY) break;
            g.drawString(font, line, left + 7, y, TEXT, false);
            y += 12;
        }
    }

    void draw(GuiGraphics g, int mx, int my) {
        int footer = bottom + 23;
        if (data == null || page != Page.PRICE && page != Page.SELLER && page != Page.RECEIPT) {
            int reserve = page == Page.CLAIM || page == Page.TEMPLATE || listing != null || data == null ? 207 : 88;
            if (error && font.width(status) > width - reserve) {
                g.renderTooltip(font, status, left + 80, bottom + 12);
            }
            g.drawString(font, font.plainSubstrByWidth(status.getString(), width - reserve), left + 80, footer, error ? RED : GREEN, false);
        }
        if (data == null) return;
        if (page == Page.PRICE) {
            if (chart.prices().length == 0) {
                message(g, tr("No settled sales for this exact stack yet."), top + 9, bottom);
                return;
            }
            line(g, tr("{0} sales • Average {1} • Median {2}", chart.prices().length, cash(chart.average()), cash(chart.median())), top + 2, GOLD, width - 8);
            int i = chart.draw(g, left, top + 17, width, bottom - top - 40, mx, my);
            line(g, i < 0 ? tr("Suggested start {0} • Buyout {1}", cash(chart.opening()), cash(chart.buyout()))
                    : tr("Sale {0} of {1} • {2}", i + 1, chart.prices().length, cash(chart.prices()[i])), bottom - 15, GREEN, width - 8);
        } else if (page == Page.SELLER) {
            line(g, Component.literal(listing.sellerName()), top + 3, GOLD, width - 8);
            pair(g, top + 19, "Active listings", String.valueOf(data.getInt("active")));
            pair(g, top + 43, "Completed sales", String.valueOf(data.getInt("sold")));
            pair(g, top + 67, "Sales volume", UasMoneyFormatter.display(new BigDecimal(data.getString("volume"))));
        } else if (page == Page.RECEIPT) {
            var receipt = data.getCompound("receipt");
            String[] keys = {"gross","LISTING_FEE","CANCELLATION_FEE","SALES_TAX","AUCTION_PAYOUT"};
            String[] labels = {"Final price","Listing fee","Cancellation fee","Sales tax","Seller payout"};
            int y = top;
            for (int i = 0; i < keys.length; i++) if (receipt.contains(keys[i])) {
                pair(g, y, labels[i], UasMoneyFormatter.exact(new BigDecimal(receipt.getString(keys[i]))));
                y += 23;
            }
            if (y == top) message(g, tr("No completed payments yet."), top + 8, bottom);
        } else if (page == Page.CLAIM) {
            message(g, tr("Collect all wins and unsold lots in batches while online. Check Deliveries if your inventory fills up."), top + 10, bottom);
        } else if (listing != null) {
            int room = bottom - top;
            int card = room < 124 ? 31 : 43;
            inset(g, left, top, width, card);
            int slotX = left + 10, slotY = top + (card - 16) / 2;
            g.renderItem(listing.item(), slotX, slotY);
            g.drawString(font, font.plainSubstrByWidth(listing.totalItemCount() + " × " + listing.itemName(), width - 48),
                    left + 36, slotY - 2, GOLD, false);
            g.drawString(font, font.plainSubstrByWidth(host.toolAccount(), width - 48), left + 36, slotY + 10, GREEN, false);
            int noteY = top + card + 7;
            if (room >= 142) {
                pair(g, noteY, page == Page.AUTO ? "Current Bid" : "Buyout",
                        page == Page.AUTO ? listing.currentBid() : listing.buyoutPrice());
                noteY += 27;
            }
            message(g, tr(page == Page.AUTO ? "While online, bid the next minimum up to your limit. This can trigger a buyout."
                    : "While online, buy one identical stack at the cheapest available buyout within your limit."), noteY, bottom - 25);
            if (page == Page.AUTO && rules.window() > 0 && room > 144)
                line(g, tr("Last {0}s • +{1}s up to {2} times", rules.window(), rules.extension(), rules.maxExtensions()), bottom - 40, GOLD, width - 8);
            if (review) pair(g, bottom - 22, "Spending limit", UasMoneyFormatter.exact(new BigDecimal(amount)));
        } else {
            if (rows.isEmpty()) {
                message(g, tr(switch (page) {
                    case ALERT -> "Save a search in Filters to enable alerts here.";
                    case TEMPLATE -> "Save these prices, terms and description for your next listing.";
                    default -> "Open a listing and choose Market tools to get started.";
                }), top + 10, bottom);
            }
            for (int i = offset; i < Math.min(offset + capacity, rows.size()); i++) {
                var row = rows.get(i);
                int y = top + 28 * (i - offset);
                inset(g, left, y, width, 26);
                String label = row.getString("name");
                if (page == Page.TEMPLATE) {
                    int minutes = row.getInt("minutes");
                    label = tr(minutes % 60 == 0 ? "Start {0} • {1} h" : "Start {0} • {1} min",
                            cash(Long.parseLong(row.getString("start"))), minutes % 60 == 0 ? minutes / 60 : minutes).getString() + "  " + label;
                }
                if (row.contains("cap")) label = cash(row.getLong("cap")) + "  " + label;
                line(g, Component.literal(label), y + 9, TEXT, width - (page == Page.TEMPLATE ? 176 : 94));
            }
            if (rows.size() > capacity) g.drawCenteredString(font, (offset / capacity + 1) + " / " + Math.ceilDiv(rows.size(), capacity), left + width / 2, bottom - 14, MUTED);
        }
    }
}
