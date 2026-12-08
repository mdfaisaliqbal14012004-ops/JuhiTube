package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class LanguageManagerTest {
    @Test public void returnsEnglishStringsByDefault() {
        assertEquals("Download", LanguageManager.get("en", LanguageManager.KEY_DOWNLOAD_BTN));
        assertEquals("EN ▾", LanguageManager.getMenuLabel("en"));
    }

    @Test public void returnsHindiTranslations() {
        assertEquals("डाउनलोड", LanguageManager.get("hi", LanguageManager.KEY_DOWNLOAD_BTN));
        assertEquals("HI ▾", LanguageManager.getMenuLabel("hi"));
    }

    @Test public void returnsBengaliTranslations() {
        assertEquals("ডাউনলোড", LanguageManager.get("bn", LanguageManager.KEY_DOWNLOAD_BTN));
        assertEquals("BN ▾", LanguageManager.getMenuLabel("bn"));
    }

    @Test public void returnsSpanishTranslations() {
        assertEquals("Descargar", LanguageManager.get("es", LanguageManager.KEY_DOWNLOAD_BTN));
        assertEquals("ES ▾", LanguageManager.getMenuLabel("es"));
    }

    @Test public void fallsBackToEnglishForUnknownLanguage() {
        assertEquals("Download", LanguageManager.get("unknown_lang", LanguageManager.KEY_DOWNLOAD_BTN));
        assertEquals("EN ▾", LanguageManager.getMenuLabel("unknown_lang"));
    }
}