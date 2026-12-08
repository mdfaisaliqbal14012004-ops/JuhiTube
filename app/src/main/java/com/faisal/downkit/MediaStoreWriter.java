package com.faisal.downkit;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Copies a finished download into the public Downloads folder so it shows up in Files and Gallery apps. */
final class MediaStoreWriter {
    private MediaStoreWriter() { }

    static final class Saved {
        final String uri;
        final String displayName;

        Saved(String uri, String displayName) {
            this.uri = uri;
            this.displayName = displayName;
        }
    }

    static Saved saveToDownloads(Context context, File source, String displayName, String mimeType) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return saveScoped(context, source, displayName, mimeType);
        }
        return saveLegacy(context, source, displayName, mimeType);
    }

    private static Saved saveScoped(Context context, File source, String displayName, String mimeType) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Could not create the file in Downloads.");
        try (InputStream input = new FileInputStream(source);
             OutputStream output = resolver.openOutputStream(uri)) {
            if (output == null) throw new IOException("Could not write to Downloads.");
            copy(input, output);
        } catch (IOException | RuntimeException ex) {
            try { resolver.delete(uri, null, null); } catch (Exception ignored) { }
            throw ex instanceof IOException ? (IOException) ex : new IOException("Could not save the file: " + ex.getMessage(), ex);
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
        return new Saved(uri.toString(), displayName);
    }

    @SuppressWarnings("deprecation")
    private static Saved saveLegacy(Context context, File source, String displayName, String mimeType) throws IOException {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("The Downloads folder is not available.");
        File destination = new File(dir, displayName);
        try (InputStream input = new FileInputStream(source);
             OutputStream output = new FileOutputStream(destination)) {
            copy(input, output);
        }
        // Register the file with the media database so Gallery shows it and it can be opened by content:// Uri.
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Uri> scanned = new AtomicReference<>();
        MediaScannerConnection.scanFile(context, new String[]{destination.getAbsolutePath()}, new String[]{mimeType},
                (path, uri) -> {
                    scanned.set(uri);
                    latch.countDown();
                });
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        Uri uri = scanned.get();
        return new Saved(uri != null ? uri.toString() : Uri.fromFile(destination).toString(), displayName);
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[128 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        output.flush();
    }
}
