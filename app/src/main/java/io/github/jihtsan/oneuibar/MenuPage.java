package io.github.jihtsan.oneuibar;

import java.util.List;

enum MenuPage {
    STYLE("样式"), LAYOUT("布局"), SETTINGS("设置"),
    SYSTEM_ICONS("管理系统图标"), SIGNAL("信号记录"), RECOVERY("停用与恢复");

    static final List<MenuPage> TABS = List.of(LAYOUT, STYLE, SETTINGS);
    final String title;

    MenuPage(String title) { this.title = title; }

    MenuPage tab() { return TABS.contains(this) ? this : SETTINGS; }

    static MenuPage restore(String saved) {
        for (MenuPage page : values()) if (page.name().equals(saved)) return page;
        return LAYOUT;
    }
}
