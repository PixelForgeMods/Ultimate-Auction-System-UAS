package net.austizz.ultimate_auction_system.client;

/** World axes projected onto the editor camera's right and down vectors. */
final class EditorAxes {
    private final double[] dx = new double[3], dy = new double[3];

    void project(float yaw, float elevation, int radius) {
        double a = Math.toRadians(yaw), b = Math.toRadians(elevation);
        dx[0] = Math.cos(a);
        dx[1] = 0;
        dx[2] = Math.sin(a);
        dy[0] = -Math.sin(a) * Math.sin(b);
        dy[1] = -Math.cos(b);
        dy[2] = Math.cos(a) * Math.sin(b);
        for (int i = 0; i < 3; i++) {
            // Compress the near axis without burying its handle under the pivot.
            double length = Math.hypot(dx[i], dy[i]);
            double extent = Math.max(15, radius * length);
            if (length < 0.001) {
                dx[i] = -extent;
                dy[i] = extent;
            } else {
                dx[i] *= extent / length;
                dy[i] *= extent / length;
            }
        }
    }

    int x(int i) { return (int) Math.round(dx[i]); }
    int y(int i) { return (int) Math.round(dy[i]); }

    int pick(double x, double y) {
        int result = -1;
        double best = 100;
        for (int i = 0; i < 3; i++) {
            double u = x - dx[i], v = y - dy[i];
            if (u * u + v * v < best) {
                best = u * u + v * v;
                result = i;
            }
        }
        return result;
    }

    double drag(int i, double x, double y) {
        return (dx[i] * x + dy[i] * y) / Math.hypot(dx[i], dy[i]);
    }
}
