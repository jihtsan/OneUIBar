package io.github.jihtsan.oneuibar;

import static io.github.jihtsan.oneuibar.MenuPage.*;
import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class MenuPageTest {
    @Test public void onlyThreeTopLevelTabsInOrder() {
        assertEquals(List.of(LAYOUT, STYLE, SETTINGS), TABS);
        for (MenuPage page : TABS) assertSame(page, page.tab());
    }

    @Test public void settingsDetailsKeepTheirParentAndRestoreAfterRecreation() {
        for (MenuPage page : List.of(SIGNAL, SYSTEM_ICONS, RECOVERY)) {
            assertSame(SETTINGS, page.tab());
            assertSame(page, MenuPage.restore(page.name()));
        }
    }

    @Test public void launchAndUnrecognizedSavedPageOpenLayout() {
        assertSame(LAYOUT, MenuPage.restore(null));
        assertSame(LAYOUT, MenuPage.restore("REMOVED"));
    }
}
