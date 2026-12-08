package com.faisal.downkit;

/** Pure theme-mode helpers shared by the settings UI and unit tests. */
public final class ThemeMode {
    private ThemeMode() { }
    public static boolean next(boolean isDark) { return !isDark; }
    public static String label(boolean isDark) { return isDark ? "Dark mode" : "Light mode"; }
}
