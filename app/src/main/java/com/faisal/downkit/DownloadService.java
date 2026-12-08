package com.faisal.downkit;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs downloads inside the app with {@link ChunkedDownloader} instead of handing them to Android's
 * system DownloadManager (which queues jobs, silently pauses them for minutes on errors and gets
 * throttled by some phone makers). A foreground service keeps downloads alive if the user leaves the app.
 */
public class DownloadService extends Service {
    static final String ACTION_START = "com.faisal.downkit.action.START_DOWNLOAD";
    static final String ACTION_CANCEL = "com.faisal.downkit.action.CANCEL_DOWNLOAD";
    static final String EXTRA_JOB_ID = "job_id";

    private static final String CHANNEL_PROGRESS = "downloads_progress";
    private static final String CHANNEL_DONE = "downloads_done";
    private static final int PROGRESS_NOTIFICATION_ID = 7301;
    private static final int MAX_PARALLEL_JOBS = 3;

    static final String BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService workers;
    private NotificationManager notifications;
    private DownloadJobStore store;
    private volatile int activeJobs;
    private long lastNotificationUpdate;

    /** Adds the job to the store and starts it right away. Call from the UI while the app is visible. */
    static void start(Context context, DownloadJob job) {
        DownloadJobStore.get(context).add(job);
        Intent intent = new Intent(context, DownloadService.class)
                .setAction(ACTION_START)
                .putExtra(EXTRA_JOB_ID, job.id);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent);
            else context.startService(intent);
        } catch (RuntimeException ex) {
            job.state = DownloadJob.STATE_FAILED;
            job.error = "Android blocked the download from starting. Open JuhiTube and tap Try again.";
            DownloadJobStore.get(context).update(job);
        }
    }

    static void cancel(Context context, long jobId) {
        DownloadJob job = DownloadJobStore.get(context).find(jobId);
        if (job != null) job.cancelRequested = true;
    }

    @Override public void onCreate() {
        super.onCreate();
        workers = Executors.newFixedThreadPool(MAX_PARALLEL_JOBS);
        notifications = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        store = DownloadJobStore.get(this);
        createChannels();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        // Must go foreground on every start triggered by startForegroundService().
        goForeground();
        if (intent == null) {
            stopIfIdle();
            return START_NOT_STICKY;
        }
        long jobId = intent.getLongExtra(EXTRA_JOB_ID, 0);
        DownloadJob job = store.find(jobId);
        if (ACTION_CANCEL.equals(intent.getAction())) {
            if (job != null) job.cancelRequested = true;
            stopIfIdle();
            return START_NOT_STICKY;
        }
        if (job == null || !job.isActive()) {
            stopIfIdle();
            return START_NOT_STICKY;
        }
        activeJobs++;
        workers.execute(() -> {
            try {
                runJob(job);
            } finally {
                mainHandler.post(() -> {
                    activeJobs--;
                    postNotification(true);
                    stopIfIdle();
                });
            }
        });
        return START_NOT_STICKY;
    }

    private void runJob(DownloadJob job) {
        File dir = new File(getCacheDir(), "downloads");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File temp = new File(dir, Math.abs(job.id) + ".part");
        job.state = DownloadJob.STATE_RUNNING;
        job.error = null;
        job.downloadedBytes = 0;
        store.update(job);
        postNotification(true);

        final long[] speedWindow = {System.currentTimeMillis(), 0};
        try {
            ChunkedDownloader downloader = buildDownloader(job.url, job.platform);
            ChunkedDownloader.Result result = downloader.download(job.url, temp, (done, total) -> {
                long now = System.currentTimeMillis();
                long elapsed = now - speedWindow[0];
                if (elapsed >= 1000) {
                    double instant = (done - speedWindow[1]) * 1000.0 / elapsed;
                    job.bytesPerSecond = job.bytesPerSecond <= 0 ? instant : job.bytesPerSecond * 0.5 + instant * 0.5;
                    speedWindow[0] = now;
                    speedWindow[1] = done;
                }
                job.downloadedBytes = done;
                job.totalBytes = total;
                postNotification(false);
            }, () -> job.cancelRequested);

            String[] type = DownloadJob.resolveType(job.extension, result.contentType);
            String displayName = DownloadJob.withExtension(job.filename, type[0]);
            MediaStoreWriter.Saved saved = MediaStoreWriter.saveToDownloads(this, temp, displayName, type[1]);
            job.downloadedBytes = result.bytes;
            job.totalBytes = result.bytes;
            job.savedUri = saved.uri;
            job.savedName = saved.displayName;
            job.bytesPerSecond = 0;
            job.state = DownloadJob.STATE_SUCCESS;
            store.update(job);
            postCompleted(job, type[1]);
        } catch (ChunkedDownloader.CancelledException ex) {
            job.state = DownloadJob.STATE_CANCELLED;
            job.bytesPerSecond = 0;
            store.update(job);
        } catch (Exception ex) {
            job.state = DownloadJob.STATE_FAILED;
            job.bytesPerSecond = 0;
            String message = ex.getMessage();
            job.error = message == null || message.trim().isEmpty() ? "Could not download this file." : message;
            store.update(job);
            postFailed(job);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    static ChunkedDownloader buildDownloader(String url, String platform) {
        String lower = url == null ? "" : url.toLowerCase(java.util.Locale.ROOT);
        boolean youTube = lower.contains("googlevideo.com");
        ChunkedDownloader downloader = new ChunkedDownloader()
                .header("User-Agent", youTube ? YouTubeMetadata.ANDROID_PLAYER_USER_AGENT : BROWSER_USER_AGENT)
                .header("Accept", "*/*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .maxConnections(youTube ? 1 : 4);
        if ("Instagram".equalsIgnoreCase(platform) || lower.contains("cdninstagram.com") || lower.contains("fbcdn.net")) {
            downloader.header("Referer", "https://www.instagram.com/");
        }
        return downloader;
    }

    // ------------------------------------------------------------------ notifications

    private void goForeground() {
        Notification notification = buildProgressNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(PROGRESS_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(PROGRESS_NOTIFICATION_ID, notification);
        }
    }

    private void stopIfIdle() {
        if (activeJobs > 0) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForegroundLegacy();
        }
        stopSelf();
    }

    @SuppressWarnings("deprecation")
    private void stopForegroundLegacy() {
        stopForeground(true);
    }

    /** Android 15+: a dataSync foreground service is stopped after a long time limit; end gracefully. */
    public void onTimeout(int startId, int foregroundServiceType) {
        for (DownloadJob job : store.all()) if (job.isActive()) job.cancelRequested = true;
        stopSelf();
    }

    private synchronized void postNotification(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastNotificationUpdate < 1000) return;
        lastNotificationUpdate = now;
        if (notifications == null || activeJobs <= 0 && !store.hasActiveJobs()) return;
        try {
            notifications.notify(PROGRESS_NOTIFICATION_ID, buildProgressNotification());
        } catch (RuntimeException ignored) { }
    }

    private Notification buildProgressNotification() {
        int running = 0;
        long done = 0, total = 0;
        boolean unknown = false;
        DownloadJob single = null;
        List<DownloadJob> jobs = store.all();
        for (DownloadJob job : jobs) {
            if (!job.isActive()) continue;
            running++;
            single = job;
            done += job.downloadedBytes;
            if (job.totalBytes > 0) total += job.totalBytes; else unknown = true;
        }
        String title = running <= 1
                ? (single != null && single.title != null && !single.title.trim().isEmpty() ? single.title.trim() : "Downloading media")
                : "Downloading " + running + " files";
        String text = single == null ? "Preparing download…"
                : (running == 1 ? single.historyDetail() : DownloadJob.formatBytes(done) + (total > 0 && !unknown ? " / " + DownloadJob.formatBytes(total) : ""));
        Notification.Builder builder = newBuilder(CHANNEL_PROGRESS)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openAppIntent());
        if (total > 0 && !unknown) {
            builder.setProgress(100, (int) Math.min(100, done * 100 / total), false);
        } else {
            builder.setProgress(0, 0, true);
        }
        return builder.build();
    }

    private void postCompleted(DownloadJob job, String mimeType) {
        if (notifications == null) return;
        PendingIntent open = openAppIntent();
        if (job.savedUri != null && job.savedUri.startsWith("content://")) {
            Intent view = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(job.savedUri), mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            open = PendingIntent.getActivity(this, (int) (job.id & 0x7fffffff), view,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        Notification notification = newBuilder(CHANNEL_DONE)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(job.title != null && !job.title.trim().isEmpty() ? job.title.trim() : "Download complete")
                .setContentText("Saved to Downloads" + (job.savedName != null ? " · " + job.savedName : ""))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build();
        try {
            notifications.notify((int) (job.id & 0x7fffffff), notification);
        } catch (RuntimeException ignored) { }
    }

    private void postFailed(DownloadJob job) {
        if (notifications == null) return;
        Notification notification = newBuilder(CHANNEL_DONE)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Download failed")
                .setContentText(job.error)
                .setStyle(new Notification.BigTextStyle().bigText(job.error))
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build();
        try {
            notifications.notify((int) (job.id & 0x7fffffff), notification);
        } catch (RuntimeException ignored) { }
    }

    private PendingIntent openAppIntent() {
        Intent intent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @SuppressWarnings("deprecation")
    private Notification.Builder newBuilder(String channel) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return new Notification.Builder(this, channel);
        return new Notification.Builder(this);
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || notifications == null) return;
        NotificationChannel progress = new NotificationChannel(CHANNEL_PROGRESS, "Download progress", NotificationManager.IMPORTANCE_LOW);
        progress.setShowBadge(false);
        NotificationChannel done = new NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT);
        notifications.createNotificationChannel(progress);
        notifications.createNotificationChannel(done);
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        super.onDestroy();
        for (DownloadJob job : store.all()) if (job.isActive()) job.cancelRequested = true;
        if (workers != null) workers.shutdownNow();
    }
}
