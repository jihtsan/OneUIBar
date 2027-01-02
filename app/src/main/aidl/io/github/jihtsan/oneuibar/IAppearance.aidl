package io.github.jihtsan.oneuibar;
import io.github.jihtsan.oneuibar.IAppearanceEvents;

// No command, package, file path or raw service output crosses this interface.
interface IAppearance {
    int inkAt(int x, int y) = 1;
    boolean listen(IAppearanceEvents events) = 2;
    int[] barBounds() = 3;
    void destroy() = 16777114;
}
