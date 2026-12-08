package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class InstagramFetchDiagnosticsTest {
    @Test public void explainsRateLimitWithoutClaimingMediaIsPrivate() {
        assertTrue(InstagramFetchDiagnostics.forHttpStatus(429).contains("too many requests"));
    }
    @Test public void explainsLoginRedirectClearly() {
        assertTrue(InstagramFetchDiagnostics.forResponse(200, "https://www.instagram.com/accounts/login/", "<html></html>").contains("login"));
    }
    @Test public void explainsMetadataMissingSeparatelyFromNetworkFailure() {
        assertTrue(InstagramFetchDiagnostics.forResponse(200, "https://www.instagram.com/reel/abc/", "<html></html>").contains("metadata"));
    }
    @Test public void usesProvidedPlatformNameInDiagnostics() {
        String httpMsg = InstagramFetchDiagnostics.forHttpStatus(403, "Pinterest");
        assertTrue(httpMsg.startsWith("Pinterest "));
        assertFalse(httpMsg.contains("Instagram"));

        String emptyMsg = InstagramFetchDiagnostics.forParsedResponse(200, "https://www.tiktok.com/x", "   ", null, "TikTok");
        assertNotNull(emptyMsg);
        assertTrue(emptyMsg.startsWith("TikTok "));
        assertFalse(emptyMsg.contains("Instagram"));
    }
}
