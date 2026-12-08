package com.faisal.downkit;

import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fast HTTP file downloader used instead of Android's system DownloadManager.
 *
 * <ul>
 *   <li>Starts immediately on the calling thread (no system queue, no JobScheduler deferral).</li>
 *   <li>Uses several parallel byte-range connections when the server supports ranges.</li>
 *   <li>Resumes a broken connection from the last byte with a short retry delay
 *       (instead of DownloadManager's silent multi-minute "waiting to retry" pause).</li>
 *   <li>Fails fast with a clear HTTP status for permanent errors (403/404/410...).</li>
 * </ul>
 *
 * Pure Java (no Android classes) so it can be unit tested off-device.
 */
public final class ChunkedDownloader {

    public interface ProgressListener {
        /** Called from the downloading thread, at most every {@code progressIntervalMs}. total is -1 when unknown. */
        void onProgress(long downloadedBytes, long totalBytes);
    }

    public interface CancelSignal {
        boolean isCancelled();
    }

    public static final class Result {
        public final long bytes;
        public final String contentType;
        public final int connectionsUsed;

        Result(long bytes, String contentType, int connectionsUsed) {
            this.bytes = bytes;
            this.contentType = contentType;
            this.connectionsUsed = connectionsUsed;
        }
    }

    /** An HTTP or network failure. {@link #httpStatus} is 0 for network errors. */
    public static class DownloadException extends IOException {
        public final int httpStatus;
        public final boolean retryable;

        public DownloadException(String message, int httpStatus, boolean retryable) {
            super(message);
            this.httpStatus = httpStatus;
            this.retryable = retryable;
        }
    }

    public static final class CancelledException extends IOException {
        public CancelledException() { super("Download cancelled"); }
    }

    /** The server ignored a Range request; the download falls back to a single connection. */
    static final class RangeNotHonoredException extends IOException {
        RangeNotHonoredException() { super("Server did not honor byte ranges"); }
    }

    private static final Pattern CONTENT_RANGE =
            Pattern.compile("bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)", Pattern.CASE_INSENSITIVE);
    private static final int BUFFER_SIZE = 64 * 1024;

    private final Map<String, String> headers = new LinkedHashMap<>();
    private int maxConnections = 4;
    private long minChunkBytes = 512L * 1024L;
    private int connectTimeoutMs = 15_000;
    private int readTimeoutMs = 20_000;
    private int maxAttempts = 4;
    private long retryBaseDelayMs = 700;
    private long progressIntervalMs = 250;

    public ChunkedDownloader header(String name, String value) {
        if (name != null && value != null) headers.put(name, value);
        return this;
    }

    public ChunkedDownloader maxConnections(int value) { maxConnections = Math.max(1, value); return this; }
    public ChunkedDownloader minChunkBytes(long value) { minChunkBytes = Math.max(1, value); return this; }
    public ChunkedDownloader timeouts(int connectMs, int readMs) { connectTimeoutMs = connectMs; readTimeoutMs = readMs; return this; }
    public ChunkedDownloader maxAttempts(int value) { maxAttempts = Math.max(1, value); return this; }
    public ChunkedDownloader retryBaseDelayMs(long value) { retryBaseDelayMs = Math.max(0, value); return this; }
    public ChunkedDownloader progressIntervalMs(long value) { progressIntervalMs = Math.max(0, value); return this; }

    /** Downloads {@code url} into {@code target} (overwritten). Blocks until finished. */
    public Result download(String url, File target, ProgressListener listener, CancelSignal cancel) throws IOException {
        final ProgressListener progress = listener != null ? listener : (a, b) -> { };
        final CancelSignal cancelled = cancel != null ? cancel : () -> false;

        Probe probe = openProbe(url, cancelled);
        int parts = planParts(probe.total, probe.rangesSupported);
        if (parts >= 2) {
            try {
                long bytes = downloadParallel(url, target, probe, parts, progress, cancelled);
                return new Result(bytes, probe.contentType, parts);
            } catch (RangeNotHonoredException ex) {
                // Server answered the probe with 206 but ignored later ranges: start over on one connection.
                probe = openProbe(url, cancelled);
                probe.rangesSupported = false;
            }
        }
        long bytes = downloadSingle(url, target, probe, progress, cancelled);
        return new Result(bytes, probe.contentType, 1);
    }

    int planParts(long total, boolean rangesSupported) {
        if (!rangesSupported || total <= 0 || maxConnections < 2) return 1;
        long byMinSize = total / minChunkBytes;
        return (int) Math.max(1, Math.min(maxConnections, byMinSize));
    }

    // ---------------------------------------------------------------- probe

    private static final class Probe {
        HttpURLConnection connection;
        long total = -1;
        boolean rangesSupported;
        String contentType;
    }

    private Probe openProbe(String url, CancelSignal cancel) throws IOException {
        int attempt = 0;
        while (true) {
            checkCancelled(cancel);
            HttpURLConnection connection = null;
            try {
                connection = open(url, "bytes=0-");
                int code = connection.getResponseCode();
                Probe probe = new Probe();
                probe.connection = connection;
                probe.contentType = connection.getContentType();
                if (code == HttpURLConnection.HTTP_PARTIAL) {
                    long[] range = parseContentRange(connection.getHeaderField("Content-Range"));
                    if (range != null && range[0] == 0) {
                        probe.total = range[2];
                        probe.rangesSupported = range[2] > 0;
                    } else {
                        probe.total = parseLength(connection.getHeaderField("Content-Length"));
                    }
                    return probe;
                }
                if (code == HttpURLConnection.HTTP_OK) {
                    probe.total = parseLength(connection.getHeaderField("Content-Length"));
                    probe.rangesSupported = false;
                    return probe;
                }
                connection.disconnect();
                throw statusError(code);
            } catch (CancelledException ex) {
                if (connection != null) connection.disconnect();
                throw ex;
            } catch (DownloadException ex) {
                if (!ex.retryable || ++attempt >= maxAttempts) throw ex;
                sleepBackoff(attempt, cancel);
            } catch (IOException ex) {
                if (connection != null) connection.disconnect();
                if (++attempt >= maxAttempts) throw networkError(ex);
                sleepBackoff(attempt, cancel);
            }
        }
    }

    // ---------------------------------------------------------------- parallel

    private long downloadParallel(String url, File target, Probe probe, int parts,
                                  ProgressListener progress, CancelSignal cancel) throws IOException {
        final long total = probe.total;
        try (RandomAccessFile raf = new RandomAccessFile(target, "rw")) {
            raf.setLength(total);
        }
        final AtomicLong downloaded = new AtomicLong();
        final AtomicBoolean abort = new AtomicBoolean();
        final CancelSignal stop = () -> abort.get() || cancel.isCancelled();
        long partSize = (total + parts - 1) / parts;

        ExecutorService pool = Executors.newFixedThreadPool(parts);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < parts; i++) {
                final long start = i * partSize;
                final long end = Math.min(total - 1, start + partSize - 1);
                final HttpURLConnection initial = i == 0 ? probe.connection : null;
                futures.add(pool.submit(() -> {
                    downloadRange(url, target, start, end, initial, downloaded, stop);
                    return null;
                }));
            }
            IOException failure = null;
            List<Future<?>> remaining = new ArrayList<>(futures);
            while (!remaining.isEmpty()) {
                try {
                    remaining.get(0).get(Math.max(20, Math.min(progressIntervalMs, 200)), TimeUnit.MILLISECONDS);
                } catch (TimeoutException | ExecutionException ignored) {
                    // Results are collected below for every finished part, not only the first one.
                } catch (InterruptedException ex) {
                    abort.set(true);
                    Thread.currentThread().interrupt();
                    throw new CancelledException();
                }
                for (int i = remaining.size() - 1; i >= 0; i--) {
                    Future<?> future = remaining.get(i);
                    if (!future.isDone()) continue;
                    remaining.remove(i);
                    try {
                        future.get();
                    } catch (ExecutionException ex) {
                        // One failed part stops the others immediately instead of letting them finish.
                        abort.set(true);
                        IOException cause = unwrap(ex);
                        if (failure == null || (failure instanceof CancelledException && !(cause instanceof CancelledException))) {
                            failure = cause;
                        }
                    } catch (InterruptedException ex) {
                        abort.set(true);
                        Thread.currentThread().interrupt();
                        throw new CancelledException();
                    }
                }
                if (cancel.isCancelled()) abort.set(true);
                progress.onProgress(downloaded.get(), total);
            }
            if (cancel.isCancelled()) throw new CancelledException();
            if (failure != null) throw failure;
            verifyLength(target, total);
            progress.onProgress(total, total);
            return total;
        } finally {
            pool.shutdownNow();
        }
    }

    private void downloadRange(String url, File target, long start, long end, HttpURLConnection initial,
                               AtomicLong downloaded, CancelSignal stop) throws IOException {
        long position = start;
        long positionAtLastFailure = -1;
        int attempt = 0;
        HttpURLConnection connection = initial;
        byte[] buffer = new byte[BUFFER_SIZE];
        while (true) {
            checkCancelled(stop);
            try {
                if (connection == null) {
                    connection = open(url, "bytes=" + position + "-" + end);
                    int code = connection.getResponseCode();
                    if (code == HttpURLConnection.HTTP_OK) throw new RangeNotHonoredException();
                    if (code != HttpURLConnection.HTTP_PARTIAL) throw statusError(code);
                    long[] range = parseContentRange(connection.getHeaderField("Content-Range"));
                    if (range == null || range[0] != position) throw new RangeNotHonoredException();
                }
                try (InputStream input = connection.getInputStream();
                     RandomAccessFile raf = new RandomAccessFile(target, "rw")) {
                    raf.seek(position);
                    while (position <= end) {
                        checkCancelled(stop);
                        int wanted = (int) Math.min(buffer.length, end - position + 1);
                        int read = input.read(buffer, 0, wanted);
                        if (read < 0) break;
                        raf.write(buffer, 0, read);
                        position += read;
                        downloaded.addAndGet(read);
                    }
                } finally {
                    connection.disconnect();
                    connection = null;
                }
                if (position > end) return;
                throw new EOFException("Connection closed before the part finished");
            } catch (CancelledException | RangeNotHonoredException ex) {
                throw ex;
            } catch (DownloadException ex) {
                if (!ex.retryable) throw ex;
                attempt = nextAttempt(attempt, position, positionAtLastFailure);
                positionAtLastFailure = position;
                if (attempt >= maxAttempts) throw ex;
                sleepBackoff(attempt, stop);
            } catch (IOException ex) {
                attempt = nextAttempt(attempt, position, positionAtLastFailure);
                positionAtLastFailure = position;
                if (attempt >= maxAttempts) throw networkError(ex);
                sleepBackoff(attempt, stop);
            }
        }
    }

    // ---------------------------------------------------------------- single connection

    private long downloadSingle(String url, File target, Probe probe,
                                ProgressListener progress, CancelSignal cancel) throws IOException {
        long total = probe.total;
        boolean canResume = probe.rangesSupported;
        HttpURLConnection connection = probe.connection;
        long position = 0;
        long positionAtLastFailure = -1;
        int attempt = 0;
        long lastReport = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        boolean append = false;
        while (true) {
            checkCancelled(cancel);
            try {
                if (connection == null) {
                    if (canResume && position > 0) {
                        connection = open(url, "bytes=" + position + "-");
                        int code = connection.getResponseCode();
                        long[] range = parseContentRange(connection.getHeaderField("Content-Range"));
                        if (code == HttpURLConnection.HTTP_PARTIAL && range != null && range[0] == position) {
                            append = true;
                        } else if (code == HttpURLConnection.HTTP_OK) {
                            position = 0;
                            append = false;
                        } else {
                            connection.disconnect();
                            throw statusError(code);
                        }
                    } else {
                        connection = open(url, null);
                        int code = connection.getResponseCode();
                        if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                            connection.disconnect();
                            throw statusError(code);
                        }
                        position = 0;
                        append = false;
                    }
                }
                try (InputStream input = connection.getInputStream();
                     OutputStream output = new FileOutputStream(target, append)) {
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        checkCancelled(cancel);
                        output.write(buffer, 0, read);
                        position += read;
                        long now = System.currentTimeMillis();
                        if (now - lastReport >= progressIntervalMs) {
                            lastReport = now;
                            progress.onProgress(position, total);
                        }
                    }
                } finally {
                    connection.disconnect();
                    connection = null;
                }
                if (total > 0 && position < total) {
                    throw new EOFException("Connection closed at " + position + " of " + total + " bytes");
                }
                verifyLength(target, total);
                progress.onProgress(position, total > 0 ? total : position);
                return position;
            } catch (CancelledException ex) {
                throw ex;
            } catch (DownloadException ex) {
                if (!ex.retryable) throw ex;
                attempt = nextAttempt(attempt, position, positionAtLastFailure);
                positionAtLastFailure = position;
                if (attempt >= maxAttempts) throw ex;
                sleepBackoff(attempt, cancel);
            } catch (IOException ex) {
                attempt = nextAttempt(attempt, position, positionAtLastFailure);
                positionAtLastFailure = position;
                if (attempt >= maxAttempts) throw networkError(ex);
                if (!canResume) {
                    position = 0;
                    append = false;
                    progress.onProgress(0, total);
                }
                sleepBackoff(attempt, cancel);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private HttpURLConnection open(String url, String range) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(connectTimeoutMs);
        connection.setReadTimeout(readTimeoutMs);
        connection.setInstanceFollowRedirects(true);
        for (Map.Entry<String, String> header : headers.entrySet()) {
            connection.setRequestProperty(header.getKey(), header.getValue());
        }
        // Without this Android transparently gzips: Content-Length disappears and ranges break.
        connection.setRequestProperty("Accept-Encoding", "identity");
        if (range != null) connection.setRequestProperty("Range", range);
        return connection;
    }

    /** A failure only counts toward the retry limit when no bytes arrived since the previous failure. */
    private static int nextAttempt(int attempt, long position, long positionAtLastFailure) {
        return position > positionAtLastFailure && positionAtLastFailure >= 0 ? 1 : attempt + 1;
    }

    private void sleepBackoff(int attempt, CancelSignal cancel) throws IOException {
        long delay = retryBaseDelayMs * attempt;
        long until = System.currentTimeMillis() + delay;
        try {
            while (System.currentTimeMillis() < until) {
                checkCancelled(cancel);
                Thread.sleep(Math.min(100, Math.max(1, until - System.currentTimeMillis())));
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CancelledException();
        }
    }

    private static void checkCancelled(CancelSignal cancel) throws CancelledException {
        if (cancel.isCancelled() || Thread.currentThread().isInterrupted()) throw new CancelledException();
    }

    private static void verifyLength(File target, long expected) throws IOException {
        if (expected > 0 && target.length() != expected) {
            throw new DownloadException("Downloaded file is incomplete (" + target.length() + " of " + expected + " bytes)", 0, true);
        }
    }

    static DownloadException statusError(int code) {
        boolean retryable = code == 408 || code == 429 || code >= 500;
        return new DownloadException(describeStatus(code), code, retryable);
    }

    static String describeStatus(int code) {
        if (code == 401 || code == 403) return "The media server refused the download (HTTP " + code + "). The link may have expired — fetch the post again and retry.";
        if (code == 404 || code == 410) return "The media file is no longer available (HTTP " + code + "). Fetch the post again and retry.";
        if (code == 429) return "Too many requests (HTTP 429). Wait a minute and try again.";
        if (code >= 500) return "The media server is having problems (HTTP " + code + "). Try again shortly.";
        return "The media server returned HTTP " + code + ".";
    }

    private static DownloadException networkError(IOException cause) {
        String reason = cause.getMessage();
        DownloadException ex = new DownloadException(
                "Network problem while downloading" + (reason == null || reason.isEmpty() ? "." : ": " + reason),
                0, true);
        ex.initCause(cause);
        return ex;
    }

    private static IOException unwrap(ExecutionException ex) {
        Throwable cause = ex.getCause();
        if (cause instanceof IOException) return (IOException) cause;
        IOException wrapped = new IOException(cause == null ? "Download failed" : String.valueOf(cause.getMessage()));
        wrapped.initCause(cause);
        return wrapped;
    }

    /** Returns {start, end, total} (total -1 when "*"), or null when the header is missing/malformed. */
    static long[] parseContentRange(String header) {
        if (header == null) return null;
        Matcher matcher = CONTENT_RANGE.matcher(header.trim());
        if (!matcher.find()) return null;
        try {
            long start = Long.parseLong(matcher.group(1));
            long end = Long.parseLong(matcher.group(2));
            long total = "*".equals(matcher.group(3)) ? -1 : Long.parseLong(matcher.group(3));
            return new long[]{start, end, total};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static long parseLength(String header) {
        if (header == null) return -1;
        try {
            long value = Long.parseLong(header.trim());
            return value >= 0 ? value : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /** Human readable speed, e.g. "2.4 MB/s". */
    public static String formatSpeed(double bytesPerSecond) {
        if (bytesPerSecond <= 0) return "";
        if (bytesPerSecond >= 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB/s", bytesPerSecond / (1024 * 1024));
        return String.format(Locale.ROOT, "%.0f KB/s", bytesPerSecond / 1024);
    }
}
