package net.austizz.ultimate_auction_system.client;

import net.austizz.ultimate_auction_system.network.AuctionEntrySummary;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.network.chat.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;

/** One visible listing. Layout and text that do not change between frames live with the widgets. */
final class MarketCard {
    private final AuctionEntrySummary entry;
    private final MarketLayout.Cell cell;
    private final AbstractButton details;
    private final int accent;
    private final String price;
    private final long end;
    private final Component caption;
    private final Component title;
    private final String seller;
    private final String buyout;
    private final String activity;
    private final boolean narrowList;
    private long clockSecond = -1;
    private String clock = "";

    MarketCard(Font font, AuctionEntrySummary entry, MarketLayout.Cell cell, AbstractButton details, int accent, String price) {
        this.entry = entry;
        this.cell = cell;
        this.details = details;
        this.accent = accent;
        this.price = price;
        this.end = endTime(entry);
        this.narrowList = cell.list() && cell.width() < 420;
        Component label = Component.translatable(entry.viewerIsHighestBidder() ? "WINNING"
                : entry.bidCount() == 0 ? "Starting Bid" : "Current Bid");
        this.caption = !cell.list() && font.width(label) > cell.actionX() - cell.x() - 13
                ? Component.translatable(entry.viewerIsHighestBidder() ? "Leading" : "Bid") : label;
        int width = cell.list() ? priceX() - cell.x() - 48 : cell.width() - 73;
        Component bold = Component.literal(entry.itemName()).withStyle(net.minecraft.ChatFormatting.BOLD);
        this.title = font.width(bold) <= width ? bold : Component.literal(fit(font, entry.itemName(), width));
        this.seller = fit(font, entry.sellerName(), width);
        this.activity = Component.translatable("Bids {0}", entry.bidCount()).getString();
        String buy = Component.translatable("Buyout").getString() + " " + entry.buyoutPrice();
        this.buyout = entry.canBuyout() ? buy : "";
    }

    private static long endTime(AuctionEntrySummary entry) {
        if (!"ACTIVE".equals(entry.state())) return 0;
        try {
            return LocalDateTime.parse(entry.endsAt()).atZone(ZoneId.systemDefault()).toEpochSecond();
        } catch (DateTimeParseException ignored) {
            return 0;
        }
    }

    private static String fit(Font font, String value, int width) {
        if (font.width(value) <= width) return value;
        return font.plainSubstrByWidth(value, Math.max(0, width - font.width("..."))) + "...";
    }

    private String countdown(long now) {
        if (end == 0) return Component.translatable(entry.state()).getString();
        long left = end - now;
        if (left <= 0) return Component.translatable("Ended").getString();
        if (left < 60) return Component.translatable("{0}s", left).getString();
        if (left < 3600) return Component.translatable("{0}m", left / 60).getString();
        if (left < 86400) return Component.translatable("{0}h {1}m", left / 3600, left / 60 % 60).getString();
        return Component.translatable("{0}d {1}h", left / 86400, left / 3600 % 24).getString();
    }

    private int priceX() {
        if (narrowList) return cell.watchX() - 68;
        return cell.list() ? cell.x() + cell.width() * 2 / 5 : cell.x() + 9;
    }

    boolean draw(GuiGraphics g, Font font, int mx, int my, long now) {
        int x = cell.x(), y = cell.y(), right = cell.right(), bottom = cell.bottom();
        boolean hover = details.isMouseOver(mx, my) || details.isFocused();
        g.fill(x, y, right, bottom, hover ? GOLD : 0xFF242424);
        g.fill(x + 2, y + 2, right - 2, bottom - 2, hover ? 0xFF494949 : 0xFF414141);

        boolean list = cell.list();
        int size = narrowList ? 26 : list ? 32 : 38;
        int px = x + 7, py = y + (list ? (cell.height() - size) / 2 : 7);
        itemSlot(g, px, py, size, accent);
        g.pose().pushPose();
        g.pose().translate(px + (size - 24) / 2, py + (size - 24) / 2 - 1, 0);
        g.pose().scale(1.5F, 1.5F, 1);
        g.renderItem(entry.item(), 0, 0);
        g.pose().popPose();
        if (entry.bundle() || entry.item().getCount() > 1) {
            String count = entry.bundle() ? "+" + (entry.contents().size() - 1) : String.valueOf(entry.item().getCount());
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            g.drawString(font, count, px + size - font.width(count) - 2, py + size - 11, TEXT);
            g.pose().popPose();
        }

        int tx = px + size + 7;
        int ty = list ? y + cell.height() / 2 - 11 : py + 2;
        g.drawString(font, title, tx, ty, titleColor(accent), true);
        g.drawString(font, seller, tx, ty + 13, MUTED, false);
        if (clockSecond != now) {
            clock = countdown(now);
            clockSecond = now;
        }
        int timeX = narrowList ? priceX() : list ? cell.x() + cell.width() * 3 / 5 : tx;
        int timeY = narrowList ? ty + 13 : list ? ty + 6 : ty + 27;
        int timeColor = end > 0 && end - now <= 900 ? RED : TIME;
        int timeW = (list ? cell.watchX() : right - 5) - timeX - 13;
        Icon.CLOCK.draw(g, timeX + 4, timeY + 4, timeColor);
        g.drawString(font, fit(font, clock, timeW), timeX + 13, timeY, timeColor, false);
        if (!list) {
            g.fill(x + 2, cell.actionY() - 5, right - 2, bottom - 2, 0xFF303030);
            g.fill(x + 2, cell.actionY() - 6, right - 2, cell.actionY() - 5, LINE);
        }
        int priceX = priceX();
        int priceW = (narrowList ? cell.watchX() : list ? timeX : cell.actionX()) - priceX - 4;
        int labelY = cell.actionY() - 1;
        if (!narrowList) g.drawString(font, fit(font, caption.getString(), priceW), priceX, labelY, entry.viewerIsHighestBidder() ? GREEN : MUTED, false);
        g.drawString(font, fit(font, price, priceW), priceX, narrowList ? ty : labelY + 12, GOLD, false);
        if (!list && cell.height() >= 96) {
            int baseline = y + 49 + (cell.height() - 96) / 2;
            boolean showBuyout = !buyout.isEmpty() && font.width(buyout) <= cell.width() - 16;
            if (!showBuyout || font.width(activity) + font.width(buyout) <= cell.width() - 20) {
                g.drawString(font, activity, x + 8, baseline, MUTED, false);
            }
            if (showBuyout) g.drawString(font, buyout, right - 8 - font.width(buyout), baseline, GREEN, false);
        }
        if (list && cell.width() >= 525) {
            int buyX = cell.x() + cell.width() / 4;
            int space = priceX - buyX - 5;
            if (tx + Math.max(font.width(title), font.width(seller)) < buyX) {
                g.drawString(font, activity, buyX, ty, MUTED, false);
                if (font.width(buyout) <= space) g.drawString(font, buyout, buyX, ty + 13, GREEN, false);
            }
        }
        return mx >= px && mx < px + size && my >= py && my < py + size
                || mx >= tx && mx < tx + font.width(title) && my >= ty && my < ty + 10;
    }

    AuctionEntrySummary entry() { return entry; }
}
