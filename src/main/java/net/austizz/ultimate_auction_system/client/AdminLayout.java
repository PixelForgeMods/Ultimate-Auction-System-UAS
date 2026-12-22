package net.austizz.ultimate_auction_system.client;

/** Navigation, viewport and statistics share the same width thresholds. */
record AdminLayout(int width, int height, int sections) {
    boolean sidebar() { return width >= 720 && height >= 52 + sections * 26 + 20; }
    int columns() { return sidebar() ? 1 : width >= 480 ? 5 : 3; }
    int rows() { return Math.ceilDiv(sections, columns()); }
    int contentTop() { return 42 + (sidebar() ? 0 : rows() * 21) + 6; }
    int contentWidth() { return width - 28 - (sidebar() ? 128 : 0); }

    Cell nav(int index) {
        if (sidebar()) return new Cell(14, contentTop() + index * 26, 118, 22);
        int row = index / columns();
        int col = index % columns();
        int count = Math.min(columns(), sections - row * columns());
        int span = width - 24;
        int x = col * span / count;
        return new Cell(14 + x, 40 + row * 21, (col + 1) * span / count - x - 4, 18);
    }

    static int statColumns(int width) { return width >= 455 ? 3 : width >= 316 ? 2 : 1; }
    record Cell(int x, int y, int width, int height) {}
}
