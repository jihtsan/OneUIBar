package io.github.jihtsan.oneuibar;

// No command, package, file path or raw service output crosses this interface.
interface IAppearance {
    int inkAt(int x, int y) = 1;
    void destroy() = 16777114;
}
