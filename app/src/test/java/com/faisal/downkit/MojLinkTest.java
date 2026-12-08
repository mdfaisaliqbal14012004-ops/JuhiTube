package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class MojLinkTest {
    @Test public void acceptsMojAppInLink() {
        assertTrue(MojLink.isSupported("https://mojapp.in/@user/video/12345"));
    }

    @Test public void acceptsMojAppDomain() {
        assertTrue(MojLink.isSupported("https://moj.app/video/12345"));
    }

    @Test public void acceptsMojOneLinkDomain() {
        assertTrue(MojLink.isSupported("https://moj.onelink.me/abc123"));
    }

    @Test public void rejectsNonMojLink() {
        assertFalse(MojLink.isSupported("https://example.com/mojapp.in"));
        assertFalse(MojLink.isSupported("https://moj.onelink.me.attacker.com/video"));
        assertFalse(MojLink.isSupported("https://evil-moj.onelink.me/video"));
        assertFalse(MojLink.isSupported(null));
    }
}