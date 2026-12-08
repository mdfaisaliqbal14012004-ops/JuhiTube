package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class SnapchatLinkTest {
    @Test public void acceptsSnapchatSpotlightLink() {
        assertTrue(SnapchatLink.isSupported("https://www.snapchat.com/spotlight/123456789"));
    }

    @Test public void acceptsSnapchatShortenerLink() {
        assertTrue(SnapchatLink.isSupported("https://t.snapchat.com/ABC1234"));
    }

    @Test public void rejectsNonSnapchatLink() {
        assertFalse(SnapchatLink.isSupported("https://example.com/snapchat.com"));
        assertFalse(SnapchatLink.isSupported(null));
    }
}