package com.faisal.downkit;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class YouTubeMetadataTest {
    @Test
    public void returnsNullWhenNoDirectStreamUrlExists() {
        String html = "<html><body><h1>YouTube Watch Page</h1></body></html>";
        assertNull(YouTubeMetadata.extractStreamUrl(html));
    }

    @Test
    public void skipsAudioOnlyAndSabrStreamsInFallbackMatcher() {
        String audioHtml = "<script>var u = \"https://rr1---sn.googlevideo.com/videoplayback?mime=audio%2Fmp4&itag=140\";</script>";
        assertNull(YouTubeMetadata.extractStreamUrl(audioHtml));

        String sabrHtml = "<script>var s = \"https://rr1---sn.googlevideo.com/videoplayback?sabr=1&c=WEB\";</script>";
        assertNull(YouTubeMetadata.extractStreamUrl(sabrHtml));
    }

    @Test
    public void extractsDirectVideoPlaybackUrlAndCleansEscapes() {
        String html = "<script>var u = \"https:\\/\\/rr1---sn.googlevideo.com\\/videoplayback?itag=18\\u0026mime=video%2Fmp4\";</script>";
        assertEquals(
                "https://rr1---sn.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4",
                YouTubeMetadata.extractStreamUrl(html)
        );
    }

    @Test
    public void toCommonMetadataPreservesNullVideoUrlWhenStreamProtected() {
        YouTubeMetadata meta = new YouTubeMetadata("Sample", null, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
        InstagramMetadata common = meta.toCommonMetadata();
        assertNull(common.videoUrl);
        assertEquals(List.of("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"), common.imageUrls);
    }
}
