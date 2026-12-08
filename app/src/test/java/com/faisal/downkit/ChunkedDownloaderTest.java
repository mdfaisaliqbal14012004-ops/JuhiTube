package com.faisal.downkit;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

public class ChunkedDownloaderTest {
    private static final Pattern RANGE = Pattern.compile("bytes=(\\d+)-(\\d*)");

    /** Tiny HTTP/1.1 server on a plain socket (the JDK's com.sun.net.httpserver is not on Android's unit-test classpath). */
    private ServerSocket server;
    private ExecutorService serverThreads;
    private byte[] payload;
    private File target;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicInteger rangedRequests = new AtomicInteger();
    private final AtomicInteger concurrent = new AtomicInteger();
    private final AtomicInteger maxConcurrent = new AtomicInteger();

    /** Behaviour switches for the fake media server. */
    private volatile boolean honorRanges = true;
    private volatile boolean sendLength = true;
    private volatile int failFirstRequestsWith = 0;
    private volatile int failCount = 0;
    private volatile boolean dropOnceMidway = false;
    private volatile int fixedStatus = 0;
    private volatile int throttleMicrosPerChunk = 0;

    @Before public void setUp() throws IOException {
        payload = new byte[3 * 1024 * 1024 + 123];
        new Random(42).nextBytes(payload);
        target = File.createTempFile("chunked", ".bin");
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        serverThreads = Executors.newCachedThreadPool();
        serverThreads.execute(() -> {
            while (!server.isClosed()) {
                try {
                    Socket socket = server.accept();
                    serverThreads.execute(() -> handle(socket));
                } catch (IOException closed) {
                    return;
                }
            }
        });
    }

    @After public void tearDown() throws IOException {
        server.close();
        serverThreads.shutdownNow();
        target.delete();
    }

    private String url() {
        return "http://127.0.0.1:" + server.getLocalPort() + "/media.mp4";
    }

    private void handle(Socket socket) {
        int now = concurrent.incrementAndGet();
        maxConcurrent.accumulateAndGet(now, Math::max);
        try (Socket s = socket) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
            String requestLine = reader.readLine();
            if (requestLine == null) return;
            String range = null;
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase("Range")) {
                    range = line.substring(colon + 1).trim();
                }
            }
            OutputStream out = s.getOutputStream();
            int number = requests.incrementAndGet();
            if (fixedStatus != 0) {
                writeHead(out, fixedStatus, "Error", 0L, null);
                return;
            }
            if (failCount < failFirstRequestsWith) {
                failCount++;
                writeHead(out, 503, "Service Unavailable", 0L, null);
                return;
            }
            int start = 0, end = payload.length - 1;
            boolean partial = false;
            if (honorRanges && range != null) {
                Matcher m = RANGE.matcher(range);
                if (m.matches()) {
                    rangedRequests.incrementAndGet();
                    start = Integer.parseInt(m.group(1));
                    if (!m.group(2).isEmpty()) end = Math.min(end, Integer.parseInt(m.group(2)));
                    partial = true;
                }
            }
            int length = end - start + 1;
            writeHead(out, partial ? 206 : 200, partial ? "Partial Content" : "OK",
                    sendLength ? (long) length : null,
                    partial ? "bytes " + start + "-" + end + "/" + payload.length : null);
            int pos = start;
            while (pos <= end) {
                int n = Math.min(16 * 1024, end - pos + 1);
                if (dropOnceMidway && number == 1 && pos - start > length / 3) {
                    dropOnceMidway = false;
                    out.flush();
                    return; // abrupt disconnect
                }
                out.write(payload, pos, n);
                pos += n;
                if (throttleMicrosPerChunk > 0) {
                    try { Thread.sleep(0, throttleMicrosPerChunk); } catch (InterruptedException ignored) { }
                }
            }
            out.flush();
        } catch (IOException clientGone) {
            // client aborted (cancellation / early stop of part 0)
        } finally {
            concurrent.decrementAndGet();
        }
    }

    private static void writeHead(OutputStream out, int code, String reason, Long length, String contentRange) throws IOException {
        StringBuilder head = new StringBuilder();
        head.append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n");
        head.append("Content-Type: video/mp4\r\n");
        head.append("Connection: close\r\n");
        if (length != null) head.append("Content-Length: ").append(length).append("\r\n");
        if (contentRange != null) head.append("Content-Range: ").append(contentRange).append("\r\n");
        head.append("\r\n");
        out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private ChunkedDownloader downloader() {
        return new ChunkedDownloader().minChunkBytes(256 * 1024).retryBaseDelayMs(10).timeouts(5000, 5000);
    }

    @Test public void downloadsInParallelWhenRangesSupported() throws Exception {
        ChunkedDownloader.Result result = downloader().maxConnections(4).download(url(), target, null, null);
        assertEquals(payload.length, result.bytes);
        assertEquals(4, result.connectionsUsed);
        assertEquals("video/mp4", result.contentType);
        assertArrayEquals(payload, Files.readAllBytes(target.toPath()));
        assertTrue("expected several range requests", rangedRequests.get() >= 4);
    }

    @Test public void fallsBackToSingleConnectionWhenRangesIgnored() throws Exception {
        honorRanges = false;
        ChunkedDownloader.Result result = downloader().download(url(), target, null, null);
        assertEquals(1, result.connectionsUsed);
        assertArrayEquals(payload, Files.readAllBytes(target.toPath()));
        assertEquals(1, requests.get());
    }

    @Test public void handlesUnknownLength() throws Exception {
        honorRanges = false;
        sendLength = false;
        ChunkedDownloader.Result result = downloader().download(url(), target, null, null);
        assertEquals(payload.length, result.bytes);
        assertArrayEquals(payload, Files.readAllBytes(target.toPath()));
    }

    @Test public void resumesAfterConnectionDropOnSingleConnection() throws Exception {
        dropOnceMidway = true;
        ChunkedDownloader.Result result = downloader().maxConnections(1).download(url(), target, null, null);
        assertArrayEquals(payload, Files.readAllBytes(target.toPath()));
        assertEquals(payload.length, result.bytes);
        assertEquals(2, requests.get());
    }

    @Test public void resumesAfterConnectionDropInParallelMode() throws Exception {
        dropOnceMidway = true;
        downloader().maxConnections(3).download(url(), target, null, null);
        assertArrayEquals(payload, Files.readAllBytes(target.toPath()));
    }

    @Test public void retriesServerErrorsQuickly() throws Exception {
        failFirstRequestsWith = 2;
        long started = System.currentTimeMillis();
        downloader().download(url(), target, null, null);
        assertArrayEquals(payload, Files.readAllBytes(target.toPath()));
        assertTrue(System.currentTimeMillis() - started < 5000);
    }

    @Test public void permanentErrorFailsFastWithoutRetry() {
        fixedStatus = 403;
        try {
            downloader().download(url(), target, null, null);
            fail("expected failure");
        } catch (ChunkedDownloader.DownloadException ex) {
            assertEquals(403, ex.httpStatus);
            assertFalse(ex.retryable);
            assertTrue(ex.getMessage().contains("expired"));
        } catch (IOException ex) {
            fail("unexpected " + ex);
        }
        assertEquals(1, requests.get());
    }

    @Test public void reportsProgressUpToTotal() throws Exception {
        long[] last = {-1, -1};
        downloader().progressIntervalMs(0).download(url(), target, (done, total) -> {
            assertTrue(done <= payload.length);
            last[0] = done;
            last[1] = total;
        }, null);
        assertEquals(payload.length, last[0]);
        assertEquals(payload.length, last[1]);
    }

    @Test public void cancellationStopsDownload() {
        throttleMicrosPerChunk = 999_999;
        honorRanges = false;
        AtomicInteger calls = new AtomicInteger();
        try {
            downloader().progressIntervalMs(0).download(url(), target, (d, t) -> calls.incrementAndGet(),
                    () -> calls.get() > 2);
            fail("expected cancellation");
        } catch (ChunkedDownloader.CancelledException expected) {
            // ok
        } catch (IOException ex) {
            fail("unexpected " + ex);
        }
    }

    @Test public void planPartsRespectsLimits() {
        ChunkedDownloader d = new ChunkedDownloader().maxConnections(4).minChunkBytes(1000);
        assertEquals(1, d.planParts(5000, false));
        assertEquals(1, d.planParts(-1, true));
        assertEquals(1, d.planParts(1500, true));
        assertEquals(2, d.planParts(2500, true));
        assertEquals(4, d.planParts(1_000_000, true));
    }

    @Test public void parsesContentRange() {
        assertTrue(Arrays.equals(new long[]{0, 99, 1000}, ChunkedDownloader.parseContentRange("bytes 0-99/1000")));
        assertTrue(Arrays.equals(new long[]{5, 9, -1}, ChunkedDownloader.parseContentRange("bytes 5-9/*")));
        assertNull(ChunkedDownloader.parseContentRange("garbage"));
        assertNull(ChunkedDownloader.parseContentRange(null));
    }

    @Test public void formatsSpeed() {
        assertEquals("", ChunkedDownloader.formatSpeed(0));
        assertEquals("500 KB/s", ChunkedDownloader.formatSpeed(500 * 1024));
        assertEquals("2.5 MB/s", ChunkedDownloader.formatSpeed(2.5 * 1024 * 1024));
    }
}
