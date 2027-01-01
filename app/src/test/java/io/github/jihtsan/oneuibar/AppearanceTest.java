package io.github.jihtsan.oneuibar;

import static io.github.jihtsan.oneuibar.StatusAppearance.*;
import static org.junit.Assert.*;

import java.io.*;
import org.junit.Test;

public class AppearanceTest {
    private static final String DISPLAY = "  Display: mDisplayId=0 (organized)\n";
    private static final String REGIONS = "    mLastStatusBarAppearanceRegions=\n";
    private int read(String s, int x) throws IOException {
        return parse(new BufferedReader(new StringReader(s)), x, 82);
    }

    @Test public void darkWallpaperHasAnEmptyRegionFlag() throws IOException {
        assertEquals(WHITE, read(DISPLAY + REGIONS
                + "      AppearanceRegion{ bounds=[0,0][1440,3120]}\n", 1170));
    }

    @Test public void lightScreenUsesBlackIcons() throws IOException {
        assertEquals(BLACK, read(DISPLAY
                + "    mLastAppearance=LIGHT_STATUS_BARS FORCE_LIGHT_NAVIGATION_BARS\n"
                + REGIONS + "      AppearanceRegion{LIGHT_STATUS_BARS bounds=[0,0][1440,3120]}\n", 1170));
    }

    @Test public void chooseRegionCoveringIndicatorAndIgnoreSecondDisplay() throws IOException {
        String dump = DISPLAY + "mLastAppearance=LIGHT_STATUS_BARS\n" + REGIONS
                + "AppearanceRegion{LIGHT_STATUS_BARS bounds=[0,0][720,160]}\n"
                + "AppearanceRegion{ bounds=[720,0][1440,160]}\n"
                + "AppearanceRegion{LIGHT_STATUS_BARS bounds=[720,160][1440,3120]}\n"
                + "Display: mDisplayId=1\n" + REGIONS
                + "AppearanceRegion{LIGHT_STATUS_BARS bounds=[0,0][1440,3120]}\n";
        assertEquals(BLACK, read(dump, 719));
        assertEquals(WHITE, read(dump, 720));
    }

    @Test public void unrelatedOrMissingOutputFallsBack() throws IOException {
        assertEquals(UNKNOWN, read("Permission denied", 420));
        assertEquals(UNKNOWN, read(DISPLAY + REGIONS + "AppearanceRegion{malformed}", 420));
        assertEquals(UNKNOWN, read("Display: mDisplayId=10\nmLastAppearance=LIGHT_STATUS_BARS", 420));
        assertEquals(WHITE, read(DISPLAY + "mLastAppearance=LIGHT_NAVIGATION_BARS", 420));
        assertEquals(BLACK, read(DISPLAY + "mLastAppearance=LIGHT_STATUS_BARS", 420));
    }
}
