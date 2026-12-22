package net.austizz.ultimate_auction_system.client;

import net.minecraft.client.gui.GuiGraphics;

/** Shared palette and pixel art for the auction house. */
final class AuctionTheme {
    static final int INK = 0xFF000000, PANEL = 0xFF3E3E3E, HEADER = 0xFF565656, CARD = 0xFF242424;
    static final int LINE = 0xFF6B6B6B, MUTED = 0xFFBDBDBD, TEXT = 0xFFFFFFFF;
    static final int HEADING = 0xFFFFAA00, GOLD = 0xFFFFD966, GREEN = 0xFF55FF55, RED = 0xFFFF5555;
    static final int TIME = 0xFFA5D6A7, SELECTED = 0xFF1F6F2B;

    private AuctionTheme() {}

    static void frame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF1E1E1E);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, LINE);
        g.fill(x + 6, y + 6, x + w - 6, y + h - 6, PANEL);
    }

    static void dialog(GuiGraphics g, int x, int y, int w, int h, int footer, Icon icon, int accent) {
        int r = x + w, b = y + h;
        g.fill(x + 3, y + 4, r + 3, b + 4, 0x66000000);
        g.fill(x, y, r, b, INK);
        g.fill(x + 2, y + 2, r - 2, b - 2, 0xFF252525);
        g.fill(x + 2, y + 2, r - 4, b - 4, 0xFF969696);
        g.fill(x + 4, y + 4, r - 4, b - 4, PANEL);
        g.fill(x + 4, y + 4, r - 4, y + 35, INK);
        g.fill(x + 4, y + 4, r - 4, y + 33, HEADER);
        inset(g, x + 10, y + 8, 21, 21);
        icon.draw(g, x + 20, y + 18, accent);
        g.fill(x + 4, b - footer, r - 4, b - 4, HEADER);
        g.fill(x + 4, b - footer, r - 4, b - footer + 1, LINE);
        g.fill(x + 4, b - footer - 1, r - 4, b - footer, CARD);
    }

    static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, LINE);
        g.fill(x, y, x + w - 1, y + h - 1, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CARD);
    }

    static int titleColor(int rarity) {
        return switch (rarity) {
            case 0xFF5555FF -> 0xFFA8B5FF;
            case 0xFFAA00AA -> 0xFFFF91FF;
            case 0xFFAAAAAA -> TEXT;
            default -> rarity;
        };
    }

    static void itemSlot(GuiGraphics g, int x, int y, int size, int rarity) {
        g.fill(x, y, x + size, y + size, 0xFF1C1C1C);
        g.fill(x + 2, y + 2, x + size - 2, y + size - 2, 0x33000000 | (rarity & 0xFFFFFF));
    }

    enum Icon {
        GAVEL(0x030,0x078,0x0FC,0x06E,0x047,0x082,0x100,0x03E,0x07F),
        COIN(0x07C,0x082,0x139,0x151,0x139,0x115,0x139,0x082,0x07C),
        BOX(0x07C,0x0BA,0x111,0x1FF,0x111,0x111,0x101,0x101,0x1FF),
        CHECK(0,0x001,0x003,0x006,0x10C,0x198,0x0F0,0x060,0),
        CALENDAR(0x044,0x1FF,0x145,0x1FF,0x101,0x155,0x101,0x155,0x1FF),
        WARNING(0x010,0x028,0x044,0x054,0x092,0x092,0x101,0x111,0x1FF),
        LOCK(0x038,0x044,0x044,0x1FF,0x1EF,0x1EF,0x1FF,0x1FF,0),
        GRID(0x1EF,0x1EF,0x1EF,0x1EF,0,0x1EF,0x1EF,0x1EF,0x1EF),
        LIST(0x1BF,0x1BF,0,0x1BF,0x1BF,0,0x1BF,0x1BF,0),
        MAIL(0,0x1FF,0x183,0x145,0x129,0x111,0x101,0x1FF,0),
        PLUS(0,0x010,0x010,0x010,0x0FE,0x010,0x010,0x010,0),
        CLOSE(0,0x082,0x044,0x028,0x010,0x028,0x044,0x082,0),
        LENS(0x078,0x084,0x102,0x102,0x102,0x084,0x07C,0x006,0x003),
        FILTER(0x040,0x1FF,0x040,0x004,0x1FF,0x004,0x020,0x1FF,0x020),
        REFRESH(0x07D,0x083,0x107,0x100,0x101,0x001,0x1C1,0x182,0x17C),
        CLOCK(0x07C,0x092,0x111,0x111,0x119,0x101,0x101,0x082,0x07C),
        STAR(0x010,0x010,0x028,0x1C7,0x082,0x044,0x054,0x0AA,0x082),
        SAVED(0x010,0x010,0x038,0x1FF,0x0FE,0x07C,0x07C,0x0EE,0x082),
        PREV(0x008,0x010,0x020,0x040,0x080,0x040,0x020,0x010,0x008),
        NEXT(0x020,0x010,0x008,0x004,0x002,0x004,0x008,0x010,0x020);

        private final int[] rows;
        Icon(int... rows) { this.rows = rows; }

        void draw(GuiGraphics g, int cx, int cy, int color) {
            draw(g, cx, cy, color, 1);
        }

        void draw(GuiGraphics g, int cx, int cy, int color, int scale) {
            int n = rows.length;
            for (int row = 0; row < n; row++) {
                int y = cy - n * scale / 2 + row * scale;
                for (int bits = rows[row]; bits != 0;) {
                    int start = Integer.numberOfTrailingZeros(bits);
                    int end = start + Integer.numberOfTrailingZeros(~(bits >>> start));
                    int right = cx + (n * scale + 1) / 2;
                    g.fill(right - end * scale, y, right - start * scale, y + scale, color);
                    bits &= -1 << end;
                }
            }
        }
    }
}
