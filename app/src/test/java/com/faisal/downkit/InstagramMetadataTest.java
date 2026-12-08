package com.faisal.downkit;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class InstagramMetadataTest {
    @Test public void extractsVideoAndImageRegardlessOfAttributeOrder() {
        String html = "<html><head>" +
                "<meta content='https://cdn.example/video.mp4' property='og:video:secure_url'>" +
                "<meta property=\"og:image\" content=\"https://cdn.example/cover.jpg\">" +
                "<meta content=\"A &amp; B\" property=\"og:title\">" +
                "</head></html>";
        InstagramMetadata result = InstagramMetadata.parse(html);
        assertEquals("https://cdn.example/video.mp4", result.videoUrl);
        assertEquals("A & B", result.title);
        assertEquals(List.of("https://cdn.example/cover.jpg"), result.imageUrls);
    }

    @Test public void collectsCarouselImagesWithoutDuplicates() {
        String html = "<meta property='og:image' content='https://cdn.example/1.jpg'>" +
                "<meta content='https://cdn.example/2.jpg' property='og:image'>" +
                "<meta property='og:image' content='https://cdn.example/1.jpg'>";
        InstagramMetadata result = InstagramMetadata.parse(html);
        assertEquals(2, result.imageUrls.size());
    }

    @Test public void ignoresNonHttpMediaUrls() {
        InstagramMetadata result = InstagramMetadata.parse("<meta property='og:image' content='javascript:alert(1)'>");
        assertTrue(result.imageUrls.isEmpty());
    }

    @Test public void extractsEmbeddedInstagramJsonVideoAndCarouselImages() {
        String html = "<script>{\"video_url\":\"https:\\/\\/cdn.example\\/clip.mp4\","
                + "\"display_url\":\"https:\\/\\/cdn.example\\/one.jpg\","
                + "\"display_url\":\"https:\\/\\/cdn.example\\/two.jpg\"}</script>";
        InstagramMetadata result = InstagramMetadata.parse(html);
        assertEquals("https://cdn.example/clip.mp4", result.videoUrl);
        assertEquals(2, result.imageUrls.size());
    }

    @Test public void ignoresStaticResourceIconsAndDecodesEscapedUrls() {
        String html = "<meta property='og:image' content='https://static.cdninstagram.com/rsrc.php/v3/icon.png'>"
                + "<meta property='og:image' content='https://cdn.example/photo.jpg?a=1&amp;b=2&#x2F;test'>"
                + "<meta property='og:title' content='John&#039;s &apos;Reel&apos; &#x27;Test&#x27;'>";
        InstagramMetadata result = InstagramMetadata.parse(html);
        assertEquals(List.of("https://cdn.example/photo.jpg?a=1&b=2/test"), result.imageUrls);
        assertEquals("John's 'Reel' 'Test'", result.title);
        assertEquals("https://cdn.example/a/b=1", InstagramMetadata.cleanUrl("https:\\u002f\\u002fcdn.example\\u002fa\\u002fb\\u003d1"));
    }

    @Test public void cleansTrailingQuotesAndEscapesFromMediaUrls() {
        assertEquals("https://cdn.example/video.mp4?a=1&b=2", InstagramMetadata.cleanUrl("https:\\/\\/cdn.example\\/video.mp4?a=1&amp;b=2\\\""));
        assertEquals("https://cdn.example/video.mp4", InstagramMetadata.cleanUrl("\"https://cdn.example/video.mp4\\\\\""));
    }
}
