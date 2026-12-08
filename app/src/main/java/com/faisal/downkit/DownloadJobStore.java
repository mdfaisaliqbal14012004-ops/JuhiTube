package com.faisal.downkit;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Process-wide, in-memory list of {@link DownloadJob}s, persisted to SharedPreferences on every
 * state change (not on every progress tick). The UI reads progress straight from memory, so polling
 * it every half second costs nothing — unlike querying the system DownloadManager on the main thread.
 */
public final class DownloadJobStore {
    private static final String PREFS = "downkit_jobs";
    private static final String KEY = "jobs_v1";
    private static final int MAX_FINISHED_JOBS = 300;
    private static final AtomicInteger SEQ = new AtomicInteger();

    private static DownloadJobStore instance;

    private final SharedPreferences prefs;
    private final Map<Long, DownloadJob> jobs = new LinkedHashMap<>();

    public static synchronized DownloadJobStore get(Context context) {
        if (instance == null) instance = new DownloadJobStore(context.getApplicationContext());
        return instance;
    }

    private DownloadJobStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    /**
     * Ids are negative so they can never collide with the positive row ids of downloads made by older
     * app versions through Android's DownloadManager (those records are still shown in history).
     */
    public static long newId() {
        return -(System.currentTimeMillis() * 100L + (SEQ.incrementAndGet() % 100));
    }

    public static boolean isAppJobId(long id) {
        return id < 0;
    }

    public synchronized void add(DownloadJob job) {
        jobs.put(job.id, job);
        trim();
        save();
    }

    public synchronized DownloadJob find(long id) {
        return jobs.get(id);
    }

    public synchronized List<DownloadJob> all() {
        return new ArrayList<>(jobs.values());
    }

    public synchronized boolean hasActiveJobs() {
        for (DownloadJob job : jobs.values()) if (job.isActive()) return true;
        return false;
    }

    /** Persists the job's current state; call after any state change. */
    public synchronized void update(DownloadJob job) {
        if (jobs.containsKey(job.id)) save();
    }

    /** Removes finished jobs (used by "Clear history"); running downloads keep going. */
    public synchronized void removeFinished() {
        List<Long> remove = new ArrayList<>();
        for (DownloadJob job : jobs.values()) if (!job.isActive()) remove.add(job.id);
        for (Long id : remove) jobs.remove(id);
        save();
    }

    private void trim() {
        int finished = 0;
        for (DownloadJob job : jobs.values()) if (!job.isActive()) finished++;
        if (finished <= MAX_FINISHED_JOBS) return;
        List<Long> remove = new ArrayList<>();
        for (DownloadJob job : jobs.values()) {
            if (finished <= MAX_FINISHED_JOBS) break;
            if (!job.isActive()) {
                remove.add(job.id);
                finished--;
            }
        }
        for (Long id : remove) jobs.remove(id);
    }

    private void load() {
        jobs.clear();
        boolean changed = false;
        try {
            JSONArray array = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                DownloadJob job = new DownloadJob(
                        o.getLong("id"),
                        o.getString("url"),
                        o.optString("extension", "mp4"),
                        o.optString("filename", ""),
                        o.has("thumbnailUrl") ? o.optString("thumbnailUrl") : null,
                        o.has("platform") ? o.optString("platform") : null,
                        o.has("title") ? o.optString("title") : null,
                        o.optLong("createdAt", 0));
                job.state = o.optInt("state", DownloadJob.STATE_FAILED);
                job.downloadedBytes = o.optLong("downloaded", 0);
                job.totalBytes = o.optLong("total", -1);
                job.error = o.has("error") ? o.optString("error") : null;
                job.savedUri = o.has("savedUri") ? o.optString("savedUri") : null;
                job.savedName = o.has("savedName") ? o.optString("savedName") : null;
                if (job.isActive()) {
                    // The app process was killed mid-download; let the user retry instead of showing a stuck bar.
                    job.state = DownloadJob.STATE_FAILED;
                    job.error = "Interrupted. Tap Try again.";
                    changed = true;
                }
                jobs.put(job.id, job);
            }
        } catch (Exception ignored) {
            jobs.clear();
        }
        if (changed) save();
    }

    private void save() {
        JSONArray array = new JSONArray();
        try {
            for (DownloadJob job : jobs.values()) {
                JSONObject o = new JSONObject();
                o.put("id", job.id);
                o.put("url", job.url);
                o.put("extension", job.extension);
                o.put("filename", job.filename);
                if (job.thumbnailUrl != null) o.put("thumbnailUrl", job.thumbnailUrl);
                if (job.platform != null) o.put("platform", job.platform);
                if (job.title != null) o.put("title", job.title);
                o.put("createdAt", job.createdAt);
                o.put("state", job.state);
                o.put("downloaded", job.downloadedBytes);
                o.put("total", job.totalBytes);
                if (job.error != null) o.put("error", job.error);
                if (job.savedUri != null) o.put("savedUri", job.savedUri);
                if (job.savedName != null) o.put("savedName", job.savedName);
                array.put(o);
            }
            prefs.edit().putString(KEY, array.toString()).apply();
        } catch (Exception ignored) { }
    }
}
