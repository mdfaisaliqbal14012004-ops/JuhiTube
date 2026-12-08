package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class ShareChatLinkTest {
    @Test public void acceptsShareChatPostLink() {
        assertTrue(ShareChatLink.isSupported("https://sharechat.com/post/ABC12345"));
    }

    @Test public void acceptsShareChatMobileSubdomain() {
        assertTrue(ShareChatLink.isSupported("https://m.sharechat.com/post/XYZ9876"));
    }

    @Test public void acceptsShareChatOneLinkDomain() {
        assertTrue(ShareChatLink.isSupported("https://sharechat.onelink.me/abc123"));
    }

    @Test public void rejectsNonShareChatLink() {
        assertFalse(ShareChatLink.isSupported("https://example.com/sharechat.com"));
        assertFalse(ShareChatLink.isSupported("https://sharechat.onelink.me.attacker.com/post"));
        assertFalse(ShareChatLink.isSupported("https://evil-sharechat.onelink.me/post"));
        assertFalse(ShareChatLink.isSupported(null));
    }
}