package net.austizz.ultimate_auction_system.client;

/** GUI pixels. The same cells position the items, their hit targets and the footer. */
record MarketLayout(int left, int top, int width, int height, boolean list) {
    static final int GAP = 6;

    static MarketLayout fit(int screenWidth, int screenHeight, boolean list) {
        int w = Math.min(880, screenWidth - (screenWidth < 430 ? 8 : 24));
        int h = Math.min(600, screenHeight - (screenHeight < 300 ? 8 : 20));
        return new MarketLayout((screenWidth - w) / 2, (screenHeight - h) / 2, w, h, list);
    }

    int inset() { return width < 420 ? 7 : 12; }
    int x() { return left + inset(); }
    int right() { return left + width - inset(); }
    int span() { return right() - x(); }
    int navY() { return top + (height < 280 ? 33 : 36); }
    int toolsY() { return navY() + 28; }
    int cardsY() { return toolsY() + 27; }
    int footerY() { return top + height - 26; }
    int columns() { return list ? 1 : Math.max(2, (span() + GAP) / 160); }
    int rows() { return Math.max(1, (footerY() - cardsY()) / (list ? (span() < 420 ? 40 : 47) : 87)); }
    int capacity() { return rows() * columns(); }
    int pages(int total) { return Math.max(1, Math.ceilDiv(total, capacity())); }

    Cell cell(int index) {
        int col = index % columns();
        int stride = Math.min(list ? 60 : 110, (footerY() - cardsY()) / rows());
        int x0 = col * (span() + GAP) / columns();
        int x1 = (col + 1) * (span() + GAP) / columns();
        return new Cell(x() + x0, cardsY() + index / columns() * stride, x1 - x0 - GAP, stride - GAP, list);
    }

    record Cell(int x, int y, int width, int height, boolean list) {
        int right() { return x + width; }
        int bottom() { return y + height; }
        int actionW() { return Math.min(92, list ? width / 5 : width / 2 - 7); }
        int actionX() { return right() - actionW() - 7; }
        int actionY() { return list ? y + (height - 20) / 2 : bottom() - 27; }
        int watchX() { return list ? actionX() - 24 : right() - 22; }
        int watchY() { return list ? actionY() + 1 : y + 3; }
    }
}
