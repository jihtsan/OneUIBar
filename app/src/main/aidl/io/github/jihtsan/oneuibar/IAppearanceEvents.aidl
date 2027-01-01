package io.github.jihtsan.oneuibar;

// No log data crosses this interface.
oneway interface IAppearanceEvents {
    void attributesChanged();
    void streamClosed();
}
