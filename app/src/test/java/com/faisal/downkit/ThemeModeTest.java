package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class ThemeModeTest {
    @Test public void togglesLightToDarkAndBack() {
        assertTrue(ThemeMode.next(false));
        assertFalse(ThemeMode.next(true));
    }
    @Test public void exposesAccurateModeLabels() {
        assertEquals("Dark mode", ThemeMode.label(true));
        assertEquals("Light mode", ThemeMode.label(false));
    }
}
