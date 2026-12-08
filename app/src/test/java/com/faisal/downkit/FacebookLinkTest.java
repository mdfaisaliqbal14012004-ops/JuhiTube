package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class FacebookLinkTest {
    @Test public void acceptsFacebookWatchLink() {
        assertTrue(FacebookLink.isSupported("https://fb.watch/v/12345/"));
    }

    @Test public void acceptsFacebookPostLink() {
        assertTrue(FacebookLink.isSupported("https://www.facebook.com/reel/123456789"));
    }

    @Test public void rejectsNonFacebookLink() {
        assertFalse(FacebookLink.isSupported("https://example.com/facebook.com"));
        assertFalse(FacebookLink.isSupported(null));
    }
}