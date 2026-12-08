package com.faisal.downkit;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class DownloadsActivity extends Activity {
    private LinearLayout list;
    private androidx.swiperefreshlayout.widget.SwipeRefreshLayout swipeRefreshLayout;

    @Override protected void onCreate(Bundle savedInstanceState) {
        boolean dark = getSharedPreferences("downkit_settings", MODE_PRIVATE).getBoolean("dark_mode", false);
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloads);
        setupEdgeToEdgeAndInsets();
        list = findViewById(R.id.downloadList);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setColorSchemeColors(getColorForAttr(R.attr.downkitAccent));
            swipeRefreshLayout.setOnRefreshListener(() -> {
                loadDownloads();
                swipeRefreshLayout.setRefreshing(false);
            });
        }
        findViewById(R.id.refreshDownloads).setOnClickListener(v -> loadDownloads());
        findViewById(R.id.navHome).setOnClickListener(v -> finish());
        findViewById(R.id.navDownloads).setOnClickListener(v -> loadDownloads());
        findViewById(R.id.navSettings).setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finish();
        });
        updateNavigation(R.id.navDownloads);
        loadDownloads();
    }

    private void updateNavigation(int selectedId) {
        int accent = getColorForAttr(R.attr.downkitAccent);
        int secondary = getColorForAttr(R.attr.downkitTextSecondary);
        TextView[] items = {findViewById(R.id.navHome), findViewById(R.id.navDownloads), findViewById(R.id.navSettings)};
        int[] ids = {R.id.navHome, R.id.navDownloads, R.id.navSettings};
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null) continue;
            boolean selected = ids[i] == selectedId;
            int color = selected ? accent : secondary;
            items[i].setTextColor(color);
            items[i].setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(color));
            items[i].setTypeface(android.graphics.Typeface.create("sans-serif-medium", selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
            items[i].setBackgroundResource(selected ? R.drawable.bg_nav_selected : 0);
            items[i].setAlpha(selected ? 1f : 0.75f);
        }
    }

    private void setupEdgeToEdgeAndInsets() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        View root = findViewById(android.R.id.content);
        if (root != null) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                int statusBarInset = 0;
                int navBarInset = 0;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    android.graphics.Insets statusBar = insets.getInsets(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.displayCutout());
                    android.graphics.Insets navBar = insets.getInsets(android.view.WindowInsets.Type.navigationBars());
                    statusBarInset = statusBar.top;
                    navBarInset = navBar.bottom;
                } else {
                    statusBarInset = insets.getSystemWindowInsetTop();
                    navBarInset = insets.getSystemWindowInsetBottom();
                }
                View headerContainer = findViewById(R.id.downloadsHeaderContainer);
                if (headerContainer != null) {
                    headerContainer.setPadding(dp(22), statusBarInset + dp(22), dp(22), dp(22));
                }
                View bottomNavigation = findViewById(R.id.bottomNavigation);
                if (bottomNavigation != null) {
                    bottomNavigation.setPadding(dp(12), dp(4), dp(12), navBarInset + dp(4));
                }
                return insets;
            });
        }
    }

    @Override protected void onResume() { super.onResume(); if (list != null) loadDownloads(); }

    private void loadDownloads() {
        list.removeAllViews();
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) { showEmpty("Download service is unavailable."); return; }
        Cursor cursor = null;
        int count = 0;
        try {
            cursor = manager.query(new DownloadManager.Query());
            if (cursor == null) { showEmpty("No download records found yet."); return; }
            while (cursor.moveToNext()) {
                count++;
                long downloadId = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                String title = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                long downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                long total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                String localUri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                String mediaType = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE));
                addDownloadCard(manager, downloadId, title, status, downloaded, total, localUri, mediaType);
            }
        } catch (Exception ex) {
            showEmpty("Could not read downloads: " + ex.getMessage());
        } finally { if (cursor != null) cursor.close(); }
        if (count == 0) showEmpty("No downloads yet. Start a download from the Home screen and it will appear here.");
    }

    private void addDownloadCard(DownloadManager manager, long downloadId, String title, int status, long downloaded, long total, String localUri, String mediaType) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackgroundResource(R.drawable.bg_surface_card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        list.addView(card, params);

        TextView name = new TextView(this);
        name.setText(title == null || title.trim().isEmpty() ? "Media download" : title);
        name.setTextColor(getColorForAttr(R.attr.downkitTextPrimary));
        name.setTextSize(15);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(name);

        TextView state = new TextView(this);
        String detail = DownloadStatusText.describe(status);
        if (total > 0 && status != DownloadManager.STATUS_SUCCESSFUL) {
            detail += " · " + (downloaded * 100 / total) + "%";
        } else if (status == DownloadManager.STATUS_SUCCESSFUL && total > 0) {
            detail += " · " + formatBytes(total);
        }
        state.setText(detail);
        state.setTextColor(getColorForAttr(R.attr.downkitTextSecondary));
        state.setTextSize(12);
        LinearLayout.LayoutParams stateParams = new LinearLayout.LayoutParams(-1, -2);
        stateParams.topMargin = dp(5);
        card.addView(state, stateParams);

        if (status == DownloadManager.STATUS_SUCCESSFUL && (localUri != null || downloadId > 0)) {
            Button open = new Button(this);
            open.setText("Open file");
            open.setAllCaps(false);
            open.setOnClickListener(v -> openFile(manager, downloadId, localUri, mediaType));
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(46));
            buttonParams.topMargin = dp(8);
            card.addView(open, buttonParams);
        }
    }

    private void openFile(DownloadManager manager, long downloadId, String fallbackUri, String mediaType) {
        try {
            Uri uri = manager.getUriForDownloadedFile(downloadId);
            if (uri == null && fallbackUri != null && !fallbackUri.startsWith("file://")) {
                uri = Uri.parse(fallbackUri);
            }
            if (uri == null) {
                startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                return;
            }
            String mime = (mediaType != null && !mediaType.trim().isEmpty()) ? mediaType : "*/*";
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception ex) {
            Toast.makeText(this, "No app can open this file.", Toast.LENGTH_SHORT).show();
        }
    }

    private void showEmpty(String message) {
        TextView empty = new TextView(this);
        empty.setText(message);
        empty.setTextColor(getColorForAttr(R.attr.downkitTextSecondary));
        empty.setTextSize(13);
        empty.setPadding(dp(8), dp(18), dp(8), dp(18));
        list.addView(empty);
    }

    private int getColorForAttr(int attr) {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024f);
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f));
    }
}
