package io.github.jihtsan.oneuibar;

/** Values are in physical pixels here. Offsets follow the panel when it rotates. */
final class Geometry {
    record Center(float x, float y) {}

    static Center place(float x, float y, int rotation, float dx, float dy) {
        return switch (rotation) {
            case 1 -> new Center(x + dy, y - dx);
            case 2 -> new Center(x - dx, y - dy);
            case 3 -> new Center(x - dy, y + dx);
            default -> new Center(x + dx, y + dy);
        };
    }

    static int charge(int level, int scale) {
        return scale <= 0 ? 0 : Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
    }
}
