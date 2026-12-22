package net.austizz.ultimate_auction_system.client;

/** Geometry shared by drawing, hit testing and scrolling the create/relist form. */
record ListingFormLayout(int left, int top, int span, boolean bundle, boolean narrow) {
    static final int HEADER = 42;
    static final int FOOTER = 85;
    static final int CONTROL = 22;
    static final int GAP = 6;

    static ListingFormLayout fit(int x, int y, int width, int scroll, boolean bundle) {
        return new ListingFormLayout(x + 16, y + HEADER - scroll, width - 32, bundle, width < 380);
    }

    int titleY() { return top + (narrow ? 38 : 60); }
    int priceY() { return titleY() + (bundle ? 40 : 0); }
    int priceWidth() { return (span - GAP * 2) / 3; }
    int priceX(int i) { return left + i * (priceWidth() + GAP); }
    int optionsY() { return priceY() + 40; }
    int half() { return (span - GAP) / 2; }
    int dateX() { return left + half() + GAP; }
    int descriptionY() { return optionsY() + 40; }
    int descriptionHeight() { return narrow ? 46 : 54; }
    int contentHeight() { return descriptionY() - top + descriptionHeight() + 3; }
    int height() { return HEADER + contentHeight() + FOOTER; }
}
