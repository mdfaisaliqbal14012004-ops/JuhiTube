package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class PinterestLinkTest {
    @Test public void acceptsPinterestComLink() {
        assertTrue(PinterestLink.isSupported("https://www.pinterest.com/pin/123456789/"));
    }

    @Test public void acceptsPinItShortener() {
        assertTrue(PinterestLink.isSupported("https://pin.it/ABC1234"));
    }

    @Test public void rejectsNonPinterestLink() {
        assertFalse(PinterestLink.isSupported("https://example.com/pinterest.com"));
        assertFalse(PinterestLink.isSupported(null));
    }
}