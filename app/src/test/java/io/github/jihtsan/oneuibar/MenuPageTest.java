package io.github.jihtsan.oneuibar;

import static io.github.jihtsan.oneuibar.MenuPage.*;
import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class MenuPageTest {
    @Test public void onlyThreeTopLevelTabsInOrder() {
        assertEquals(List.of(STYLE, LAYOUT, SETTINGS), TABS);
        for (MenuPage page : TABS) assertSame(page, page.tab());
    }

    @Test public void settingsDetailsKeepTheirParentAndRestoreAfterRecreation() {
        for (MenuPage page : List.of(SIGNAL, SYSTEM_ICONS, RECOVERY)) {
            assertSame(SETTINGS, page.tab());
            assertSame(page, MenuPage.restore(page.name()));
        }
    }

    @Test public void launchAndUnrecognizedSavedPageOpenStyle() {
        assertSame(STYLE, MenuPage.restore(null));
        assertSame(STYLE, MenuPage.restore("REMOVED"));
    }
}
