package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class InstagramLinkTest {
    @Test public void acceptsPublicReelUrl() {
        assertTrue(InstagramLink.isSupported("https://www.instagram.com/reel/ABC123/"));
        assertEquals("ABC123", InstagramLink.extractShortcode("https://www.instagram.com/reel/ABC123/"));
    }
    @Test public void acceptsPostUrlWithQuery() {
        assertTrue(InstagramLink.isSupported("https://instagram.com/p/ABC123/?igsh=abc"));
        assertEquals("ABC123", InstagramLink.extractShortcode("https://instagram.com/p/ABC123/?igsh=abc"));
    }
    @Test public void acceptsShareReelUrl() {
        assertTrue(InstagramLink.isSupported("https://www.instagram.com/share/reel/XYZ789/?igsh=123"));
        assertEquals("XYZ789", InstagramLink.extractShortcode("https://www.instagram.com/share/reel/XYZ789/?igsh=123"));
    }
    @Test public void acceptsInstagrAmShortenerUrl() {
        assertTrue(InstagramLink.isSupported("https://instagr.am/p/SHORT123/"));
        assertEquals("SHORT123", InstagramLink.extractShortcode("https://instagr.am/p/SHORT123/"));
    }
    @Test public void rejectsNonInstagramHost() {
        assertFalse(InstagramLink.isSupported("https://instagram.example/reel/ABC123/"));
    }
    @Test public void rejectsUnsupportedInstagramPage() {
        assertFalse(InstagramLink.isSupported("https://www.instagram.com/accounts/login/"));
    }
    @Test public void rejectsNullAndBlank() {
        assertFalse(InstagramLink.isSupported(null));
        assertFalse(InstagramLink.isSupported("  "));
    }
    @Test public void rejectsJavascriptScheme() {
        assertFalse(InstagramLink.isSupported("javascript://instagram.com/reel/x"));
    }
}
