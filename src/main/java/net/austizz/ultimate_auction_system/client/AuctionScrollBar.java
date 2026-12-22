package net.austizz.ultimate_auction_system.client;

/** Geometry shared by rendering, clicks on the track and dragging the thumb. */
record AuctionScrollBar(int x, int top, int height, int maximum, int thumbHeight, int thumbY) {
    static AuctionScrollBar of(int x, int top, int bottom, int value, int content, int viewport) {
        int max = content - viewport;
        int height = bottom - top;
        if (max <= 0 || height < 2 || viewport <= 0) return null;
        int thumb = Math.min(height - 1, Math.max(16, (int) ((long) height * viewport / content)));
        int y = top + (int) Math.round((height - thumb) * (double) Math.clamp(value, 0, max) / max);
        return new AuctionScrollBar(x, top, height, max, thumb, y);
    }

    boolean contains(double mx, double my) {
        return mx >= x - 2 && mx < x + 6 && my >= top && my < top + height;
    }

    double grab(double y) {
        return y >= thumbY && y < thumbY + thumbHeight ? y - thumbY : thumbHeight / 2.0;
    }

    int value(double y, double grab) {
        double fraction = (y - top - grab) / (height - thumbHeight);
        return (int) Math.round(maximum * Math.clamp(fraction, 0, 1));
    }
}
