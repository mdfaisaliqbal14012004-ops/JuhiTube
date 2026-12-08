package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class YouTubeLinkTest {
    @Test public void acceptsStandardWatchUrl() {
        assertTrue(YouTubeLink.isSupported("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
    }

    @Test public void acceptsShortenedUrl() {
        assertTrue(YouTubeLink.isSupported("https://youtu.be/dQw4w9WgXcQ"));
    }

    @Test public void acceptsShortsUrl() {
        assertTrue(YouTubeLink.isSupported("https://www.youtube.com/shorts/dQw4w9WgXcQ"));
    }

    @Test public void extractsVideoIdCorrectly() {
        assertEquals("dQw4w9WgXcQ", YouTubeLink.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", YouTubeLink.extractVideoId("https://youtu.be/dQw4w9WgXcQ?t=10"));
        assertEquals("dQw4w9WgXcQ", YouTubeLink.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"));
    }

    @Test public void acceptsLiveAndEmbedUrls() {
        assertTrue(YouTubeLink.isSupported("https://www.youtube.com/live/dQw4w9WgXcQ?feature=share"));
        assertTrue(YouTubeLink.isSupported("https://www.youtube.com/embed/dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", YouTubeLink.extractVideoId("https://www.youtube.com/live/dQw4w9WgXcQ?feature=share"));
        assertEquals("dQw4w9WgXcQ", YouTubeLink.extractVideoId("https://www.youtube.com/embed/dQw4w9WgXcQ"));
    }

    @Test public void rejectsNonYouTubeUrlAndMalformedParams() {
        assertFalse(YouTubeLink.isSupported("https://example.com/v/dQw4w9WgXcQ"));
        assertNull(YouTubeLink.extractVideoId("https://youtube.example/v/x"));
        assertNull(YouTubeLink.extractVideoId("https://www.youtube.com/watch?av=dQw4w9WgXcQ"));
        assertFalse(YouTubeLink.isSupported("https://www.youtube.com/watch?av=dQw4w9WgXcQ"));
    }
}