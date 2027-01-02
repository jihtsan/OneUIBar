package io.github.jihtsan.oneuibar;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class NoticeIconsTest {
    private static final String HEADER = "Container{ com.android.systemui:id/notificationIcons}";
    private static final String ICON = "idx=0:::StatusBarIconView(slot=x icon=Icon(typ=RESOURCE pkg=example.one id=0x7f080010) visible user=0 visibleState=ICON notification=ignored";

    @Test public void onlyCollapsedIconsAreEligible() {
        var icons = new NoticeIcons();
        icons.accept(ICON);
        assertFalse(icons.found);
        icons.accept(HEADER);
        icons.accept(ICON);
        icons.accept(ICON.replace("State=ICON", "State=HIDDEN"));
        icons.accept("idx=7:::FrameLayout");
        icons.accept(ICON);
        assertEquals(List.of(new NoticeIcons.Resource("example.one", 0x7f080010)), icons.icons);
    }

    @Test public void userFieldMayEndAtClosingParenthesis() {
        var icons = new NoticeIcons();
        icons.accept(HEADER);
        icons.accept(ICON.replace("user=0 ", "user=0), "));
        assertEquals("example.one", icons.icons.get(0).pkg());
    }

    @Test public void atMostThreeIconsAndOneOverflowDot() {
        var icons = new NoticeIcons();
        icons.accept(HEADER);
        for (int i = 0; i < 10; i++) icons.accept(ICON);
        assertEquals(4, icons.icons.size());
        assertSame(NoticeIcons.DOT, icons.icons.get(3));
    }

    @Test public void unsupportedIconsAndOtherProfilesUseDots() {
        var icons = new NoticeIcons();
        icons.accept(HEADER);
        icons.accept(ICON.replace("user=0", "user=10"));
        icons.accept(ICON.replace("RESOURCE", "BITMAP") + ICON);
        icons.accept(ICON.replace("State=ICON", "State=DOT"));
        icons.accept(ICON);
        assertEquals(List.of(NoticeIcons.DOT, NoticeIcons.DOT, NoticeIcons.DOT), icons.icons);
    }
}
