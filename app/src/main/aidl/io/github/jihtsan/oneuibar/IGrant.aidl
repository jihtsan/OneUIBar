package io.github.jihtsan.oneuibar;

// This binder has no caller-supplied package, permission, or command.
interface IGrant {
    boolean grantBar() = 1;
    void destroy() = 16777114;
}
