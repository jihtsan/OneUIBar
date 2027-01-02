package io.github.jihtsan.oneuibar;

import java.util.*;

/** Geometry is in dp. Intersect vertically first, then subtract the union of blocked intervals. */
final class SafeArea {
    record Band(float left, float right) {
        float width() { return Math.max(0, right - left); }
    }
    record Block(float left, float top, float right, float bottom, String name) {}
    record Result(float width, Band room, List<Block> blocks, String reason) {
        float margin() { return width - room.right; }
    }

    static Result solve(float width, float y, float halfHeight, float margin, int side,
            List<Block> obstacles) {
        float start = side == 1 ? width / 2 + 8 : margin;
        float end = side == 0 ? width / 2 - 8 : width - margin;
        var blocks = new ArrayList<Block>();
        for (Block b : obstacles) {
            if (b.bottom > y - halfHeight && b.top < y + halfHeight
                    && b.left < width && b.right > 0 && b.right > b.left) blocks.add(b);
        }
        blocks.sort(Comparator.comparingDouble(Block::left));
        var best = new Band(start, start);
        var why = new StringJoiner(" · ");
        for (Block b : blocks) {
            if (b.right <= start || b.left >= end) continue;
            var available = new Band(start, b.left);
            if (available.width() > best.width()) best = available;
            start = Math.max(start, b.right);
            why.add(b.name);
        }
        var last = new Band(start, end);
        if (last.width() > best.width() || (side == 1 && last.width() == best.width())) best = last;
        if (best.width() == 0) {
            float point = Math.max(0, Math.min(width, end));
            best = new Band(point, point);
        }
        return new Result(width, best, List.copyOf(blocks), why.toString());
    }

    static float drift(float free, boolean right, long minute) {
        return (right ? -1 : 1) * Math.max(0, Math.min(free, minute / 2 % 3 * .5f));
    }

    // A measured group already includes every native icon. Only add missing text headroom.
    static float nativeEdge(float measured, float speedWidth, float reserve, float estimate) {
        float observed = measured + Math.max(0, reserve - speedWidth);
        return Math.max(observed, estimate == 0 && reserve == 0 ? 0 : 16 + estimate + reserve);
    }
}
