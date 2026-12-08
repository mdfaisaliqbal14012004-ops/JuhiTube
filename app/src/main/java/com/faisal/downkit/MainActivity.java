package com.faisal.downkit;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private EditText urlInput;
    private TextView statusText;
    private ProgressBar progress;
    private LinearLayout previewPanel;
    private TextView previewTitle, previewDetails;
    private ImageView previewImage;
    private InstagramMetadata currentMetadata;
    private LinearLayout historyContent, historyList, historyStats;
    private LinearLayout homeContent, settingsContent;
    private TextView themeModeDescription;
    private Button settingsThemeButton;
    private TextView historySummary;
    private androidx.swiperefreshlayout.widget.SwipeRefreshLayout swipeRefreshLayout;
    private String currentPlatform = "Instagram";
    private int activeDownloadCount = 0;
    private boolean suppressNextClipboardAutofill = false;
    private static final int REQUEST_WRITE_STORAGE = 1001;
    private static final java.util.concurrent.atomic.AtomicInteger DOWNLOAD_SEQ = new java.util.concurrent.atomic.AtomicInteger(0);
    private static final android.util.LruCache<String, Bitmap> THUMBNAIL_CACHE = new android.util.LruCache<String, Bitmap>(
            (int) Math.max(4096L, (Runtime.getRuntime().maxMemory() / 1024L) / 8L)) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };
    private final Handler historyHandler = new Handler(Looper.getMainLooper());
    private final List<TrackedDownload> trackedDownloads = new ArrayList<>();
    private final List<PendingDownload> pendingStorageDownloads = new ArrayList<>();
    private static final long PROGRESS_POLL_MS = 700;
    private static final int REQUEST_POST_NOTIFICATIONS = 1002;
    private final Runnable historyRefresh = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (historyContent != null && historyContent.getVisibility() == View.VISIBLE) {
                refreshHistory();
            }
            if (activeDownloadCount > 0) {
                historyHandler.postDelayed(this, PROGRESS_POLL_MS);
            }
        }
    };
    /** Downloads started from the home screen whose progress is shown under the Download button. */
    private final List<Long> homeWatchedJobIds = new ArrayList<>();
    private final Runnable homeDownloadProgressRefresh = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            boolean stillActive = updateHomeDownloadStatus();
            if (historyContent != null && historyContent.getVisibility() == View.VISIBLE) refreshHistory();
            if (stillActive) historyHandler.postDelayed(this, PROGRESS_POLL_MS);
        }
    };
    private String currentLanguage = LanguageManager.LANG_EN;
    private static final String HISTORY_PREF = "download_history_v1";
    /** Metadata lookups (bounded, so Instagram fallbacks can run in parallel without piling up threads). */
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    /** Parallel Instagram fallback requests run here (never on {@link #executor}, which waits for them). */
    private final ExecutorService lookupExecutor = Executors.newFixedThreadPool(8);
    /** Thumbnails get their own small pool so they never compete with metadata lookups. */
    private final ExecutorService thumbnailExecutor = Executors.newFixedThreadPool(3);
    /** Thumbnail URLs that failed (expired/blocked) — never re-requested on every history refresh. */
    private static final java.util.Set<String> FAILED_THUMBNAILS = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private final java.util.Set<String> loadingThumbnails = new java.util.HashSet<>();
    private String lastHistorySignature = null;
    private DownloadJobStore jobStore;


    private android.content.SharedPreferences getAppPreferences() {
        return getSharedPreferences("downkit_settings", MODE_PRIVATE);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        boolean darkMode = getAppPreferences().getBoolean("dark_mode", false);
        setTheme(darkMode ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setupEdgeToEdgeAndInsets();
        urlInput = findViewById(R.id.urlInput);
        statusText = findViewById(R.id.statusText);
        progress = findViewById(R.id.progress);
        View paste = findViewById(R.id.pasteButton);
        View download = findViewById(R.id.downloadButton);
        previewPanel = findViewById(R.id.previewPanel);
        previewTitle = findViewById(R.id.previewTitle);
        previewDetails = findViewById(R.id.previewDetails);
        previewImage = findViewById(R.id.previewImage);
        homeContent = findViewById(R.id.homeContent);
        historyContent = findViewById(R.id.historyContent);
        settingsContent = findViewById(R.id.settingsContent);
        themeModeDescription = findViewById(R.id.themeModeDescription);
        settingsThemeButton = findViewById(R.id.settingsThemeButton);
        historyList = findViewById(R.id.historyList);
        historyStats = findViewById(R.id.historyStats);
        historySummary = findViewById(R.id.historySummary);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setColorSchemeColors(resolveThemeColor(R.attr.downkitAccent));
            swipeRefreshLayout.setOnRefreshListener(this::onPullToRefresh);
        }
        jobStore = DownloadJobStore.get(this);
        loadTrackedDownloads();
        TextView homeNav = findViewById(R.id.homeNav);
        TextView downloadsNav = findViewById(R.id.downloadsNav);
        TextView settingsNav = findViewById(R.id.settingsNav);
        homeNav.setOnClickListener(v -> showHome());
        downloadsNav.setOnClickListener(v -> showHistory());
        settingsNav.setOnClickListener(v -> showSettings());
        updateNavigation(R.id.homeNav);
        settingsThemeButton.setOnClickListener(v -> toggleTheme());
        findViewById(R.id.clearHistoryButton).setOnClickListener(v -> confirmClearHistory());
        updateSettingsThemeLabel(darkMode);
        View downloadPrimary = findViewById(R.id.downloadPrimaryButton);
        Button downloadAll = findViewById(R.id.downloadAllButton);
        downloadPrimary.setOnClickListener(v -> downloadPrimaryMedia());
        downloadAll.setOnClickListener(v -> downloadAllAvailableMedia());
        ImageView themeToggle = findViewById(R.id.themeToggle);
        themeToggle.setImageResource(darkMode ? R.drawable.ic_moon : R.drawable.ic_sun);
        themeToggle.setOnClickListener(v -> toggleTheme());

        View headerFaq = findViewById(R.id.headerFaq);
        if (headerFaq != null) {
            headerFaq.setOnClickListener(v -> startActivity(new Intent(this, FaqActivity.class)));
        }

        View headerLang = findViewById(R.id.headerLang);
        if (headerLang != null) {
            headerLang.setOnClickListener(this::showLanguageMenu);
        }

        View cardAboutDev = findViewById(R.id.cardAboutDev);
        if (cardAboutDev != null) {
            cardAboutDev.setOnClickListener(v -> startActivity(new Intent(this, AboutDeveloperActivity.class)));
        }

        View cardFaqMain = findViewById(R.id.cardFaqMain);
        if (cardFaqMain != null) {
            cardFaqMain.setOnClickListener(v -> startActivity(new Intent(this, FaqActivity.class)));
        }

        currentLanguage = getAppPreferences().getString("app_language", LanguageManager.LANG_EN);
        applyAppLanguage(currentLanguage);

        String shared = extractSharedText(getIntent());
        if (shared != null) urlInput.setText(shared);

        paste.setOnClickListener(v -> pasteFromClipboard());
        download.setOnClickListener(v -> findMedia());

        View clearButton = findViewById(R.id.clearButton);
        if (clearButton != null) {
            clearButton.setOnClickListener(v -> {
                if (urlInput != null) urlInput.setText("");
                clearPreviewAndResetStatus();
                clearButton.setVisibility(View.GONE);
                paste.setVisibility(View.VISIBLE);
            });
        }
        if (urlInput != null) {
            urlInput.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    boolean hasText = s != null && s.length() > 0;
                    if (clearButton != null) clearButton.setVisibility(hasText ? View.VISIBLE : View.GONE);
                    paste.setVisibility(hasText ? View.GONE : View.VISIBLE);
                    if (currentMetadata != null || (previewPanel != null && previewPanel.getVisibility() == View.VISIBLE)) {
                        currentMetadata = null;
                        if (previewPanel != null) previewPanel.setVisibility(View.GONE);
                    }
                }
                @Override public void afterTextChanged(android.text.Editable s) {}
            });
            boolean initialHasText = urlInput.getText() != null && urlInput.getText().length() > 0;
            if (clearButton != null) clearButton.setVisibility(initialHasText ? View.VISIBLE : View.GONE);
            paste.setVisibility(initialHasText ? View.GONE : View.VISIBLE);
        }

        View cardReels = findViewById(R.id.cardReels);
        View cardPhotos = findViewById(R.id.cardPhotos);
        View cardCarousel = findViewById(R.id.cardCarousel);
        if (cardReels != null) cardReels.setOnClickListener(v -> showMediaHint("Reels & Shorts"));
        if (cardPhotos != null) cardPhotos.setOnClickListener(v -> showMediaHint("Photos"));
        if (cardCarousel != null) cardCarousel.setOnClickListener(v -> showMediaHint("Videos & Carousel"));

        View tabIconReels = findViewById(R.id.tabIconReels);
        View tabIconPhotos = findViewById(R.id.tabIconPhotos);
        View tabIconCarousel = findViewById(R.id.tabIconCarousel);
        View tabIconVideos = findViewById(R.id.tabIconVideos);
        if (tabIconReels != null) tabIconReels.setOnClickListener(v -> showMediaHint("Reels & Shorts"));
        if (tabIconPhotos != null) tabIconPhotos.setOnClickListener(v -> showMediaHint("Photos"));
        if (tabIconCarousel != null) tabIconCarousel.setOnClickListener(v -> showMediaHint("Carousel"));
        if (tabIconVideos != null) tabIconVideos.setOnClickListener(v -> showMediaHint("Videos"));

        refreshHistory();
        scheduleHomeDownloadProgressRefresh();
    }

    private void clearPreviewAndResetStatus() {
        currentMetadata = null;
        if (previewPanel != null) previewPanel.setVisibility(View.GONE);
        if (previewImage != null) previewImage.setVisibility(View.GONE);
        if (statusText != null) {
            statusText.setText(LanguageManager.get(currentLanguage, LanguageManager.KEY_STATUS_READY));
            statusText.setTextColor(resolveThemeColor(R.attr.downkitTextSecondary));
        }
    }

    private void onPullToRefresh() {
        if (homeContent != null && homeContent.getVisibility() == View.VISIBLE) {
            suppressNextClipboardAutofill = true;
            if (urlInput != null) urlInput.setText("");
            clearPreviewAndResetStatus();
            if (progress != null) progress.setVisibility(View.GONE);
            if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
        } else if (historyContent != null && historyContent.getVisibility() == View.VISIBLE) {
            refreshHistory();
            if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
        } else if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setRefreshing(false);
        }
    }

    private void showLanguageMenu(View anchorView) {
        if (anchorView == null) anchorView = findViewById(R.id.headerLang);
        if (anchorView == null) return;

        View popupView = getLayoutInflater().inflate(R.layout.popup_language_menu, null);
        int widthPx = dp(230);
        PopupWindow popupWindow = new PopupWindow(popupView, widthPx, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popupWindow.setElevation(dp(12));
        popupWindow.setOutsideTouchable(true);
        popupWindow.setFocusable(true);
        popupWindow.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));

        int accentColor = resolveThemeColor(R.attr.downkitAccent);

        int[] optionIds = {R.id.langOptionEn, R.id.langOptionHi, R.id.langOptionBn, R.id.langOptionEs, R.id.langOptionId};
        int[] textIds = {R.id.langTextEn, R.id.langTextHi, R.id.langTextBn, R.id.langTextEs, R.id.langTextId};
        int[] checkIds = {R.id.checkEn, R.id.checkHi, R.id.checkBn, R.id.checkEs, R.id.checkId};
        String[] codes = {LanguageManager.LANG_EN, LanguageManager.LANG_HI, LanguageManager.LANG_BN, LanguageManager.LANG_ES, LanguageManager.LANG_ID};

        for (int i = 0; i < codes.length; i++) {
            final String code = codes[i];
            boolean isSelected = code.equalsIgnoreCase(currentLanguage);

            View optionView = popupView.findViewById(optionIds[i]);
            TextView textView = popupView.findViewById(textIds[i]);
            View checkView = popupView.findViewById(checkIds[i]);

            if (textView != null && isSelected) {
                textView.setTextColor(accentColor);
                textView.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            }
            if (checkView != null) {
                checkView.setVisibility(isSelected ? View.VISIBLE : View.GONE);
            }

            if (optionView != null) {
                optionView.setOnClickListener(v -> {
                    popupWindow.dismiss();
                    if (!code.equalsIgnoreCase(currentLanguage)) {
                        getAppPreferences().edit().putString("app_language", code).apply();
                        currentLanguage = code;
                        applyAppLanguage(code);
                        Toast.makeText(this, "Language updated", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }

        int xOffset = -(widthPx - anchorView.getWidth());
        popupWindow.showAsDropDown(anchorView, xOffset, dp(6));
    }

    private void applyAppLanguage(String langCode) {
        TextView headerLang = findViewById(R.id.headerLang);
        if (headerLang != null) {
            headerLang.setText(LanguageManager.getMenuLabel(langCode));
        }

        TextView mainTitle = findViewById(R.id.mainTitle);
        if (mainTitle != null) {
            mainTitle.setText(LanguageManager.get(langCode, LanguageManager.KEY_TITLE));
        }

        TextView mainSubTitle = findViewById(R.id.mainSubTitle);
        if (mainSubTitle != null) {
            mainSubTitle.setText(LanguageManager.get(langCode, LanguageManager.KEY_SUBTITLE));
        }

        TextView mainBadge = findViewById(R.id.mainBadge);
        if (mainBadge != null) {
            mainBadge.setText(LanguageManager.get(langCode, LanguageManager.KEY_BADGE));
        }

        TextView pasteTitle = findViewById(R.id.pasteTitle);
        if (pasteTitle != null) {
            pasteTitle.setText(LanguageManager.get(langCode, LanguageManager.KEY_PASTE_TITLE));
        }

        TextView pasteSubTitle = findViewById(R.id.pasteSubTitle);
        if (pasteSubTitle != null) {
            pasteSubTitle.setText(LanguageManager.get(langCode, LanguageManager.KEY_PASTE_SUBTITLE));
        }

        if (urlInput != null) {
            urlInput.setHint(LanguageManager.get(langCode, LanguageManager.KEY_INPUT_HINT));
        }

        TextView pasteBtn = findViewById(R.id.pasteButton);
        if (pasteBtn != null) {
            pasteBtn.setText(LanguageManager.get(langCode, LanguageManager.KEY_PASTE_BTN));
        }

        TextView clearBtn = findViewById(R.id.clearButton);
        if (clearBtn != null) {
            clearBtn.setText(LanguageManager.get(langCode, LanguageManager.KEY_CLEAR_BTN));
        }

        TextView downloadBtnText = findViewById(R.id.downloadBtnText);
        if (downloadBtnText != null) {
            downloadBtnText.setText(LanguageManager.get(langCode, LanguageManager.KEY_DOWNLOAD_BTN));
        }

        TextView homeNav = findViewById(R.id.homeNav);
        if (homeNav != null) {
            homeNav.setText(LanguageManager.get(langCode, LanguageManager.KEY_NAV_HOME));
        }

        TextView downloadsNav = findViewById(R.id.downloadsNav);
        if (downloadsNav != null) {
            downloadsNav.setText(LanguageManager.get(langCode, LanguageManager.KEY_NAV_DOWNLOADS));
        }

        TextView settingsNav = findViewById(R.id.settingsNav);
        if (settingsNav != null) {
            settingsNav.setText(LanguageManager.get(langCode, LanguageManager.KEY_NAV_SETTINGS));
        }

        if (statusText != null && currentMetadata == null && progress.getVisibility() != View.VISIBLE) {
            statusText.setText(LanguageManager.get(langCode, LanguageManager.KEY_STATUS_READY));
        }
    }

    private void showMediaHint(String type) {
        if (urlInput != null) {
            urlInput.setHint("Paste " + type + " link here...");
            urlInput.requestFocus();
        }
        if (statusText != null) {
            statusText.setText("Ready for " + type + ". Paste or share a public " + type + " link above.");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        lastHistorySignature = null;
        refreshHistory();
        scheduleHistoryPolling();
        scheduleHomeDownloadProgressRefresh();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && suppressNextClipboardAutofill) {
            suppressNextClipboardAutofill = false;
            return;
        }
        if (hasFocus) checkClipboardForInstagramLink();
    }

    private void scheduleHistoryPolling() {
        historyHandler.removeCallbacks(historyRefresh);
        if (activeDownloadCount > 0 && historyContent != null && historyContent.getVisibility() == View.VISIBLE) {
            historyHandler.postDelayed(historyRefresh, 1000);
        }
    }

    private void checkClipboardForInstagramLink() {
        try {
            String current = urlInput != null ? urlInput.getText().toString().trim() : "";
            if (!current.isEmpty()) return;
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) return;
            android.content.ClipDescription desc = clipboard.getPrimaryClipDescription();
            if (desc != null && !desc.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_PLAIN)
                    && !desc.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_HTML)) {
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence text = clip.getItemAt(0).coerceToText(this);
                if (text != null) {
                    String candidate = extractFirstHttpUrl(text.toString());
                    if (isSupportedLink(candidate) && urlInput != null) {
                        urlInput.setText(candidate);
                        Toast.makeText(this, "Media link detected & inserted from clipboard", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    @Override protected void onPause() {
        historyHandler.removeCallbacks(historyRefresh);
        historyHandler.removeCallbacks(homeDownloadProgressRefresh);
        super.onPause();
    }

    private void showHome() {
        updateNavigation(R.id.homeNav);
        homeContent.setVisibility(View.VISIBLE);
        historyContent.setVisibility(View.GONE);
        settingsContent.setVisibility(View.GONE);
        historyHandler.removeCallbacks(historyRefresh);
    }

    private void showHistory() {
        updateNavigation(R.id.downloadsNav);
        homeContent.setVisibility(View.GONE);
        historyContent.setVisibility(View.VISIBLE);
        settingsContent.setVisibility(View.GONE);
        refreshHistory();
        scheduleHistoryPolling();
    }

    private void showSettings() {
        updateNavigation(R.id.settingsNav);
        homeContent.setVisibility(View.GONE);
        historyContent.setVisibility(View.GONE);
        settingsContent.setVisibility(View.VISIBLE);
        historyHandler.removeCallbacks(historyRefresh);
        updateSettingsThemeLabel(getAppPreferences().getBoolean("dark_mode", false));
    }

    private void updateNavigation(int selectedId) {
        int accent = resolveThemeColor(R.attr.downkitAccent);
        int secondary = resolveThemeColor(R.attr.downkitTextSecondary);
        TextView[] items = {findViewById(R.id.homeNav), findViewById(R.id.downloadsNav), findViewById(R.id.settingsNav)};
        int[] ids = {R.id.homeNav, R.id.downloadsNav, R.id.settingsNav};
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null) continue;
            boolean selected = ids[i] == selectedId;
            int color = selected ? accent : secondary;
            items[i].setTextColor(color);
            items[i].setCompoundDrawableTintList(ColorStateList.valueOf(color));
            items[i].setTypeface(android.graphics.Typeface.create("sans-serif-medium", selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
            items[i].setBackgroundResource(selected ? R.drawable.bg_nav_selected : 0);
            items[i].setAlpha(selected ? 1f : 0.75f);
        }
    }



    private void toggleTheme() {
        boolean current = getAppPreferences().getBoolean("dark_mode", false);
        getAppPreferences().edit().putBoolean("dark_mode", ThemeMode.next(current)).apply();
        recreate();
    }

    private void updateSettingsThemeLabel(boolean darkMode) {
        if (themeModeDescription != null) themeModeDescription.setText("Current appearance: " + ThemeMode.label(darkMode));
        if (settingsThemeButton != null) settingsThemeButton.setText(darkMode ? "Switch to light mode" : "Switch to dark mode");
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setTitle("Clear download history?")
                .setMessage("This removes download records from JuhiTube only. Files already saved in your Downloads folder will not be deleted, and Android transfers are not cancelled.")
                .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Clear history", (dialog, which) -> {
                    trackedDownloads.clear();
                    saveTrackedDownloads();
                    jobStore.removeFinished();
                    lastHistorySignature = null;
                    refreshHistory();
                    Toast.makeText(this, "Download history cleared", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String shared = extractSharedText(intent);
        if (shared != null) {
            showHome();
            clearPreviewAndResetStatus();
            urlInput.setText(shared);
        }
    }

    private String extractSharedText(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return null;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        return extractFirstHttpUrl(text);
    }

    private String extractFirstHttpUrl(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        Matcher matcher = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE).matcher(trimmed);
        return matcher.find() ? matcher.group().replaceAll("[),.]+$", "") : trimmed;
    }

    private boolean isSupportedLink(String link) {
        return InstagramLink.isSupported(link) || YouTubeLink.isSupported(link)
                || SnapchatLink.isSupported(link) || PinterestLink.isSupported(link)
                || FacebookLink.isSupported(link) || MojLink.isSupported(link)
                || ShareChatLink.isSupported(link);
    }

    private String upgradeHttpToHttps(String rawUrl) {
        if (rawUrl != null && rawUrl.regionMatches(true, 0, "http://", 0, 7)) {
            return "https://" + rawUrl.substring(7);
        }
        return rawUrl;
    }

    private void pasteFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence value = clip.getItemAt(0).coerceToText(this);
            if (value != null) {
                String extracted = extractFirstHttpUrl(value.toString());
                urlInput.setText(extracted != null ? extracted : value);
            }
        } else Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
    }

    private void findMedia() {
        String rawInput = urlInput.getText().toString().trim();
        String link = extractFirstHttpUrl(rawInput);
        if (link == null || link.isEmpty()) link = rawInput;
        if (!link.equals(rawInput)) {
            urlInput.setText(link);
        }

        boolean isInsta = InstagramLink.isSupported(link);
        boolean isYouTube = YouTubeLink.isSupported(link);
        boolean isSnapchat = SnapchatLink.isSupported(link);
        boolean isPinterest = PinterestLink.isSupported(link);
        boolean isFacebook = FacebookLink.isSupported(link);
        boolean isMoj = MojLink.isSupported(link);
        boolean isShareChat = ShareChatLink.isSupported(link);

        if (!isInsta && !isYouTube && !isSnapchat && !isPinterest && !isFacebook && !isMoj && !isShareChat) {
            statusText.setText("Please enter a valid Instagram, YouTube, Snapchat, Pinterest, Facebook, Moj, or ShareChat link.");
            if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
            return;
        }
        final String platform = isYouTube ? "YouTube" : (isSnapchat ? "Snapchat" : (isPinterest ? "Pinterest" : (isFacebook ? "Facebook" : (isMoj ? "Moj" : (isShareChat ? "ShareChat" : "Instagram")))));
        final String fetchTarget = upgradeHttpToHttps(link);
        currentPlatform = platform;
        previewPanel.setVisibility(View.GONE);
        currentMetadata = null;
        progress.setVisibility(View.VISIBLE);
        statusText.setText("Checking public media metadata...");
        executor.execute(() -> {
            InstagramMetadata metadata = null;
            String error = null;
            try {
                if (isYouTube) {
                    String videoId = YouTubeLink.extractVideoId(fetchTarget);
                    metadata = YouTubeMetadata.resolve(videoId).toCommonMetadata();
                } else {
                    metadata = resolvePublicMetadata(fetchTarget, platform);
                }
            } catch (Exception ex) {
                error = ex.getMessage() == null ? "Could not load this media link." : ex.getMessage();
            }
            final InstagramMetadata result = metadata;
            final String problem = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
                progress.setVisibility(View.GONE);
                if (result != null && (result.videoUrl != null || !result.imageUrls.isEmpty())) {
                    currentMetadata = result;
                    previewTitle.setText(result.title == null || result.title.isEmpty() ? "Media content" : result.title);
                    String kind;
                    if (result.videoUrl != null) {
                        kind = "Video available";
                    } else if (isYouTube) {
                        kind = "Thumbnail only (direct video stream protected)";
                    } else {
                        kind = "Photo post";
                    }
                    previewDetails.setText(kind + " • " + platform + " content");
                    previewPanel.setVisibility(View.VISIBLE);
                    previewImage.setVisibility(View.GONE);
                    if (!result.imageUrls.isEmpty()) loadPreviewImage(result.imageUrls.get(0));
                    if (isYouTube && result.videoUrl == null) {
                        statusText.setText("YouTube protected this video stream; thumbnail preview is available to save.");
                    } else {
                        statusText.setText("Public media metadata found. Review the available items below.");
                    }
                } else {
                    statusText.setText(problem == null
                            ? "No supported public media metadata was found. The media may be restricted or private."
                            : problem);
                }
            });
        });
    }

    private InstagramMetadata resolvePublicMetadata(String pageUrl, String platform) throws Exception {
        if (InstagramLink.isSupported(pageUrl)) {
            String shortcode = InstagramLink.extractShortcode(pageUrl);
            InstagramMetadata metadata = null;
            Exception primaryException = null;

            String normalizedUrl = normalizeInstagramPageUrl(pageUrl);
            String browserUa = "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
            String previewUa = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)";

            // Previously these 4 lookups ran one after another (each with a 15 s timeout), so a
            // photo post or a slow response could take 1-2 minutes before anything happened.
            // Now they run at the same time; the first answer that has a video wins.
            List<java.util.concurrent.Callable<InstagramMetadata>> lookups = new ArrayList<>();
            lookups.add(() -> fetchMetadataFromUrl(normalizedUrl, browserUa, platform));
            lookups.add(() -> fetchMetadataFromUrl(normalizedUrl, previewUa, platform));
            if (shortcode != null) {
                lookups.add(() -> fetchMetadataFromUrl("https://www.instagram.com/p/" + shortcode + "/embed/captioned/", browserUa, platform));
                lookups.add(() -> fetchMetadataFromUrl("https://www.instagram.com/p/" + shortcode + "/?__a=1&__d=dis", browserUa, platform));
            }

            java.util.concurrent.CompletionService<InstagramMetadata> completion =
                    new java.util.concurrent.ExecutorCompletionService<>(lookupExecutor);
            java.util.Map<java.util.concurrent.Future<InstagramMetadata>, Integer> order = new java.util.HashMap<>();
            for (int i = 0; i < lookups.size(); i++) order.put(completion.submit(lookups.get(i)), i);

            InstagramMetadata[] results = new InstagramMetadata[lookups.size()];
            long deadline = System.currentTimeMillis() + 20_000;
            try {
                for (int received = 0; received < lookups.size(); received++) {
                    long wait = deadline - System.currentTimeMillis();
                    if (wait <= 0) break;
                    java.util.concurrent.Future<InstagramMetadata> done = completion.poll(wait, java.util.concurrent.TimeUnit.MILLISECONDS);
                    if (done == null) break;
                    int index = order.get(done);
                    try {
                        results[index] = done.get();
                        if (results[index] != null && results[index].videoUrl != null) break;
                    } catch (java.util.concurrent.ExecutionException ex) {
                        if (index == 0) {
                            Throwable cause = ex.getCause();
                            primaryException = cause instanceof Exception ? (Exception) cause : new Exception(String.valueOf(cause));
                        }
                    }
                }
            } finally {
                for (java.util.concurrent.Future<InstagramMetadata> future : order.keySet()) future.cancel(true);
            }

            // Merge in priority order: first title, first video, all unique images.
            String title = null;
            String video = null;
            java.util.LinkedHashSet<String> images = new java.util.LinkedHashSet<>();
            for (InstagramMetadata result : results) {
                if (result == null) continue;
                if (title == null) title = result.title;
                if (video == null) video = result.videoUrl;
                images.addAll(result.imageUrls);
            }
            if (video != null || !images.isEmpty()) {
                metadata = new InstagramMetadata(title, video, new ArrayList<>(images));
                return metadata;
            }
            if (primaryException != null) throw primaryException;
            throw new Exception("Instagram did not answer in time or did not expose media for this post. Check your internet connection and try again.");
        }

        return fetchMetadataFromUrl(pageUrl, "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36", platform);
    }

    private InstagramMetadata fetchMetadataFromUrl(String urlString, String userAgent, String platform) throws Exception {
        String targetUrl = urlString;
        int redirects = 0;
        while (redirects < 6) {
            if (!targetUrl.regionMatches(true, 0, "http://", 0, 7)
                    && !targetUrl.regionMatches(true, 0, "https://", 0, 8)) {
                throw new Exception("Unsupported redirect URL scheme.");
            }
            URL requestUrl = new URL(targetUrl);
            HttpURLConnection connection = (HttpURLConnection) requestUrl.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(12000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", userAgent);
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("Cache-Control", "no-cache");
            connection.setRequestProperty("Pragma", "no-cache");
            connection.setRequestProperty("Referer", "https://www.instagram.com/");
            connection.setRequestProperty("X-IG-App-ID", "936619743392459");
            connection.setRequestProperty("Sec-Fetch-Dest", "document");
            connection.setRequestProperty("Sec-Fetch-Mode", "navigate");

            try {
                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location != null && !location.trim().isEmpty()) {
                        java.net.URI resolved = new java.net.URI(targetUrl).resolve(location.trim());
                        targetUrl = resolved.toASCIIString();
                        redirects++;
                        continue;
                    }
                }
                if (code < 200 || code >= 300) throw new Exception(InstagramFetchDiagnostics.forHttpStatus(code, platform));
                String finalUrl = connection.getURL() == null ? targetUrl : connection.getURL().toString();
                String lowerFinalUrl = finalUrl.toLowerCase(java.util.Locale.ROOT);
                if (lowerFinalUrl.contains("/accounts/login") || lowerFinalUrl.contains("/challenge/")) {
                    throw new Exception(InstagramFetchDiagnostics.forParsedResponse(code, finalUrl, "<html></html>", null, platform));
                }
                StringBuilder html = new StringBuilder();
                try (InputStream input = connection.getInputStream();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null && html.length() < 3_000_000) html.append(line).append('\n');
                }
                String htmlString = html.toString();
                InstagramMetadata metadata = InstagramMetadata.parse(htmlString);
                String diagnostic = InstagramFetchDiagnostics.forParsedResponse(code, finalUrl, htmlString, metadata, platform);
                if (diagnostic != null) throw new Exception(diagnostic);
                return metadata;
            } finally { connection.disconnect(); }
        }
        throw new Exception("Too many redirects while loading this link.");
    }

    private String normalizeInstagramPageUrl(String rawUrl) throws Exception {
        String shortcode = InstagramLink.extractShortcode(rawUrl);
        if (shortcode != null && !shortcode.isEmpty()) {
            return "https://www.instagram.com/p/" + shortcode + "/";
        }
        java.net.URI uri = new java.net.URI(rawUrl.trim());
        String path = uri.getRawPath();
        if (path == null || path.isEmpty()) throw new Exception("The Instagram link does not contain a post path.");
        return new java.net.URI("https", "www.instagram.com", path, null, null).toASCIIString();
    }

    private void loadPreviewImage(String imageUrl) {
        thumbnailExecutor.execute(() -> {
            Bitmap bitmap = decodeSampledBitmapFromUrl(imageUrl, 1080, 720, 10000);
            if (bitmap != null) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    previewImage.setImageBitmap(bitmap);
                    previewImage.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private Bitmap decodeSampledBitmapFromUrl(String rawUrl, int maxWidth, int maxHeight, int timeoutMs) {
        String cleaned = InstagramMetadata.cleanUrl(rawUrl);
        if (cleaned == null || cleaned.isEmpty()) return null;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(cleaned).openConnection();
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            int total = 0;
            try (InputStream input = connection.getInputStream()) {
                while ((read = input.read(chunk)) != -1 && total < 8_000_000) {
                    buffer.write(chunk, 0, read);
                    total += read;
                }
            }
            byte[] data = buffer.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            int sampleSize = 1;
            if (bounds.outWidth > maxWidth || bounds.outHeight > maxHeight) {
                int halfW = bounds.outWidth / 2;
                int halfH = bounds.outHeight / 2;
                while ((halfW / sampleSize) >= maxWidth && (halfH / sampleSize) >= maxHeight) {
                    sampleSize *= 2;
                }
            }
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            return BitmapFactory.decodeByteArray(data, 0, data.length, decodeOpts);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void downloadPrimaryMedia() {
        if (currentMetadata == null) return;
        String thumb = (!currentMetadata.imageUrls.isEmpty()) ? currentMetadata.imageUrls.get(0) : null;
        String title = currentMetadata.title;
        if (currentMetadata.videoUrl != null) enqueueDownload(currentMetadata.videoUrl, "mp4", thumb, currentPlatform, title);
        else if (!currentMetadata.imageUrls.isEmpty()) enqueueDownload(currentMetadata.imageUrls.get(0), "jpg", thumb, currentPlatform, title);
        else statusText.setText("No downloadable media is available.");
    }

    private void downloadAllAvailableMedia() {
        if (currentMetadata == null) return;
        List<PendingDownload> batch = new ArrayList<>();
        String thumb = (!currentMetadata.imageUrls.isEmpty()) ? currentMetadata.imageUrls.get(0) : null;
        String title = currentMetadata.title;
        if (currentMetadata.videoUrl != null) {
            batch.add(new PendingDownload(currentMetadata.videoUrl, "mp4", thumb, currentPlatform, title));
        }
        for (String image : currentMetadata.imageUrls) {
            batch.add(new PendingDownload(image, "jpg", image, currentPlatform, title));
        }
        if (batch.isEmpty()) {
            statusText.setText("No downloadable media is available.");
            return;
        }
        boolean hasDuplicate = false;
        for (PendingDownload item : batch) {
            if (hasExistingDownload(item.url)) {
                hasDuplicate = true;
                break;
            }
        }
        if (hasDuplicate) {
            new AlertDialog.Builder(this)
                    .setTitle("Download already in progress")
                    .setMessage("One or more items from this post are already downloaded or still in progress. Download another copy?")
                    .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                    .setPositiveButton("Download again", (dialog, which) -> startDownloadBatch(batch))
                    .show();
            return;
        }
        startDownloadBatch(batch);
    }

    private void startDownloadBatch(List<PendingDownload> batch) {
        if (!hasLegacyStoragePermission()) {
            pendingStorageDownloads.clear();
            pendingStorageDownloads.addAll(batch);
            requestLegacyStoragePermission();
            return;
        }
        int count = 0;
        for (PendingDownload item : batch) {
            if (enqueueDownloadInternal(item.url, item.extension, item.thumbnailUrl, item.platform, item.title)) {
                count++;
            }
        }
        if (count > 0) {
            statusText.setText("Starting " + count + " download(s)…");
            refreshHistory();
            scheduleHistoryPolling();
            scheduleHomeDownloadProgressRefresh();
            maybeRequestNotificationPermission();
        }
    }

    /** Android 13+: ask once so the download progress / "saved" notification can be shown. Downloads work either way. */
    private void maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED) return;
        if (getAppPreferences().getBoolean("asked_notification_permission", false)) return;
        getAppPreferences().edit().putBoolean("asked_notification_permission", true).apply();
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQUEST_POST_NOTIFICATIONS);
    }

    private boolean hasLegacyStoragePermission() {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) return true;
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLegacyStoragePermission() {
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_WRITE_STORAGE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_WRITE_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                int count = 0;
                for (PendingDownload item : pendingStorageDownloads) {
                    if (enqueueDownloadInternal(item.url, item.extension, item.thumbnailUrl, item.platform, item.title)) {
                        count++;
                    }
                }
                pendingStorageDownloads.clear();
                if (count > 0) {
                    statusText.setText(count == 1 ? "Starting download…" : "Starting " + count + " download(s)…");
                    refreshHistory();
                    scheduleHistoryPolling();
                    scheduleHomeDownloadProgressRefresh();
                }
            } else {
                pendingStorageDownloads.clear();
                statusText.setText("Storage permission is required to save downloads on this Android version.");
            }
        }
    }

    private void enqueueDownload(String mediaUrl, String extension, String thumbnailUrl, String platform, String title) {
        String cleanUrl = InstagramMetadata.cleanUrl(mediaUrl);
        if (cleanUrl == null || cleanUrl.isEmpty()) {
            statusText.setText("Invalid media URL.");
            return;
        }
        if (hasExistingDownload(cleanUrl)) {
            new AlertDialog.Builder(this)
                    .setTitle("Download already in progress")
                    .setMessage("This media is already downloaded or still in progress. Download another copy?")
                    .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                    .setPositiveButton("Download again", (dialog, which) -> startDownload(cleanUrl, extension, thumbnailUrl, platform, title))
                    .show();
            return;
        }
        startDownload(cleanUrl, extension, thumbnailUrl, platform, title);
    }

    private void startDownload(String mediaUrl, String extension, String thumbnailUrl, String platform, String title) {
        if (!hasLegacyStoragePermission()) {
            pendingStorageDownloads.clear();
            pendingStorageDownloads.add(new PendingDownload(mediaUrl, extension, thumbnailUrl, platform, title));
            requestLegacyStoragePermission();
            return;
        }
        if (enqueueDownloadInternal(mediaUrl, extension, thumbnailUrl, platform, title)) {
            statusText.setText("Starting download…");
            statusText.setTextColor(Color.rgb(22, 163, 74));
            refreshHistory();
            scheduleHistoryPolling();
            scheduleHomeDownloadProgressRefresh();
            maybeRequestNotificationPermission();
        }
    }

    private boolean hasExistingDownload(String mediaUrl) {
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return false;
        for (TrackedDownload item : trackedDownloads) {
            if (!sameMediaResource(mediaUrl, item.url)) continue;
            if (DownloadJobStore.isAppJobId(item.id)) {
                DownloadJob job = jobStore.find(item.id);
                if (job != null && (job.isActive() || job.state == DownloadJob.STATE_SUCCESS)) return true;
                continue;
            }
            try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(item.id))) {
                if (cursor != null && cursor.moveToFirst()) {
                    int state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    if (state == DownloadManager.STATUS_PENDING || state == DownloadManager.STATUS_RUNNING
                            || state == DownloadManager.STATUS_PAUSED
                            || state == DownloadManager.STATUS_SUCCESSFUL) return true;
                }
            } catch (Exception ignored) { }
        }
        return false;
    }

    private boolean sameMediaResource(String first, String second) {
        try {
            Uri a = Uri.parse(InstagramMetadata.cleanUrl(first));
            Uri b = Uri.parse(InstagramMetadata.cleanUrl(second));
            return a.getHost() != null && b.getHost() != null
                    && a.getHost().equalsIgnoreCase(b.getHost())
                    && java.util.Objects.equals(a.getPath(), b.getPath());
        } catch (Exception ignored) {
            return first != null && first.equals(second);
        }
    }

    private void scheduleHomeDownloadProgressRefresh() {
        historyHandler.removeCallbacks(homeDownloadProgressRefresh);
        historyHandler.post(homeDownloadProgressRefresh);
    }

    /**
     * Updates the status line under the Download button from the in-memory job list.
     * Unlike the old DownloadManager polling it also reports failures and completion, so the
     * text can no longer get stuck on an old "Downloading… x%" value.
     * @return true while any watched download is still running.
     */
    private boolean updateHomeDownloadStatus() {
        if (homeWatchedJobIds.isEmpty()) return false;
        List<DownloadJob> jobs = new ArrayList<>();
        for (Long id : homeWatchedJobIds) {
            DownloadJob job = jobStore.find(id);
            if (job != null) jobs.add(job);
        }
        if (jobs.isEmpty()) {
            homeWatchedJobIds.clear();
            return false;
        }
        int active = 0, succeeded = 0;
        DownloadJob firstActive = null, firstFailure = null;
        for (DownloadJob job : jobs) {
            if (job.isActive()) {
                active++;
                if (firstActive == null) firstActive = job;
            } else if (job.state == DownloadJob.STATE_SUCCESS) {
                succeeded++;
            } else if (firstFailure == null) {
                firstFailure = job;
            }
        }
        String message;
        int color;
        if (active > 0) {
            message = jobs.size() == 1 ? firstActive.homeStatus()
                    : firstActive.homeStatus() + "  ·  " + succeeded + " of " + jobs.size() + " done";
            color = Color.rgb(22, 163, 74);
        } else if (firstFailure != null) {
            message = jobs.size() == 1 ? firstFailure.homeStatus()
                    : succeeded + " of " + jobs.size() + " saved. " + firstFailure.homeStatus();
            color = Color.rgb(220, 75, 75);
        } else {
            message = jobs.size() == 1 ? jobs.get(0).homeStatus()
                    : "Download complete ✓ " + succeeded + " items saved to Downloads folder.";
            color = Color.rgb(22, 163, 74);
        }
        if (homeContent != null && homeContent.getVisibility() == View.VISIBLE && statusText != null) {
            statusText.setText(message);
            statusText.setTextColor(color);
        }
        if (active == 0) {
            homeWatchedJobIds.clear();
            lastHistorySignature = null;
            if (historyContent != null && historyContent.getVisibility() == View.VISIBLE) refreshHistory();
            return false;
        }
        return true;
    }

    private boolean enqueueDownloadInternal(String mediaUrl, String extension, String thumbnailUrl, String platform, String title) {
        try {
            String cleanMediaUrl = InstagramMetadata.cleanUrl(mediaUrl);
            if (cleanMediaUrl == null || cleanMediaUrl.isEmpty()) {
                statusText.setText("Invalid media URL.");
                return false;
            }
            // Downloads now run in JuhiTube's own fast downloader (DownloadService) instead of
            // Android's system DownloadManager, which queued jobs and paused them for minutes on errors.
            long id = DownloadJobStore.newId();
            String filename = "JuhiTube_" + System.currentTimeMillis() + "_" + DOWNLOAD_SEQ.incrementAndGet() + "." + extension;
            String cleanTitle = title != null && !title.trim().isEmpty() ? title.trim() : null;
            DownloadJob job = new DownloadJob(id, cleanMediaUrl, extension, filename, thumbnailUrl, platform, cleanTitle, System.currentTimeMillis());
            DownloadService.start(this, job);
            trackedDownloads.add(new TrackedDownload(id, cleanMediaUrl, extension, filename, thumbnailUrl, platform, cleanTitle));
            saveTrackedDownloads();
            homeWatchedJobIds.add(id);
            return true;
        } catch (Exception ex) {
            statusText.setText("Could not start download: " + (ex.getMessage() == null ? "Invalid download request." : ex.getMessage()));
            return false;
        }
    }

    private void loadTrackedDownloads() {
        trackedDownloads.clear();
        String raw = getAppPreferences().getString(HISTORY_PREF, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                trackedDownloads.add(new TrackedDownload(
                        item.getLong("id"),
                        item.getString("url"),
                        item.getString("extension"),
                        item.getString("filename"),
                        item.optString("thumbnailUrl", null),
                        item.optString("platform", null),
                        item.optString("title", null)
                ));
            }
        } catch (Exception ignored) { trackedDownloads.clear(); }
    }

    private void saveTrackedDownloads() {
        JSONArray array = new JSONArray();
        try {
            for (TrackedDownload item : trackedDownloads) {
                JSONObject object = new JSONObject();
                object.put("id", item.id);
                object.put("url", item.url);
                object.put("extension", item.extension);
                object.put("filename", item.filename);
                if (item.thumbnailUrl != null) object.put("thumbnailUrl", item.thumbnailUrl);
                if (item.platform != null) object.put("platform", item.platform);
                if (item.title != null) object.put("title", item.title);
                array.put(object);
            }
            getAppPreferences().edit().putString(HISTORY_PREF, array.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void refreshHistory() {
        if (historyList == null) return;
        // Old downloads (made by earlier app versions) live in Android's DownloadManager; query only those.
        android.util.LongSparseArray<DownloadQueryResult> statusMap = new android.util.LongSparseArray<>();
        List<Long> legacyIds = new ArrayList<>();
        for (TrackedDownload item : trackedDownloads) {
            if (!DownloadJobStore.isAppJobId(item.id)) legacyIds.add(item.id);
        }
        DownloadManager manager = legacyIds.isEmpty() ? null : (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager != null) {
            long[] ids = new long[legacyIds.size()];
            for (int i = 0; i < ids.length; i++) ids[i] = legacyIds.get(i);
            try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(ids))) {
                if (cursor != null) {
                    int idCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID);
                    int stateCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS);
                    int soFarCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                    int totalCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                    int reasonCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON);
                    while (cursor.moveToNext()) {
                        long rowId = cursor.getLong(idCol);
                        int state = cursor.getInt(stateCol);
                        long soFar = cursor.getLong(soFarCol);
                        long total = cursor.getLong(totalCol);
                        int reason = cursor.getInt(reasonCol);
                        statusMap.put(rowId, new DownloadQueryResult(state, soFar, total, reason));
                    }
                }
            } catch (Exception ignored) { }
        }

        int completed = 0, failed = 0, active = 0;
        int[] statuses = new int[trackedDownloads.size()];
        int[] percents = new int[trackedDownloads.size()];
        String[] details = new String[trackedDownloads.size()];
        StringBuilder signature = new StringBuilder();
        for (int i = trackedDownloads.size() - 1; i >= 0; i--) {
            TrackedDownload item = trackedDownloads.get(i);
            int status = DownloadRecord.STATUS_FAILED;
            int percent = -1;
            String detail = "Download record unavailable";
            if (DownloadJobStore.isAppJobId(item.id)) {
                DownloadJob job = jobStore.find(item.id);
                if (job != null) {
                    status = job.historyStatus();
                    percent = job.progressPercent();
                    detail = job.historyDetail();
                }
            } else {
                DownloadQueryResult row = statusMap.get(item.id);
                if (row != null) {
                    percent = DownloadRecord.progressPercent(row.soFar, row.total);
                    if (row.state == DownloadManager.STATUS_SUCCESSFUL) {
                        status = DownloadRecord.STATUS_SUCCESS;
                        detail = "Saved to Downloads";
                    } else if (row.state == DownloadManager.STATUS_RUNNING || row.state == DownloadManager.STATUS_PENDING) {
                        status = DownloadRecord.STATUS_RUNNING;
                        detail = percent >= 0 ? "Downloading · " + percent + "%" : "Downloading your media";
                    } else if (row.state == DownloadManager.STATUS_PAUSED) {
                        status = DownloadRecord.STATUS_PAUSED;
                        detail = "Paused by Android · You can retry this download";
                    } else {
                        detail = "Download failed · Code " + row.reason;
                    }
                }
            }
            if (status == DownloadRecord.STATUS_SUCCESS) completed++;
            else if (status == DownloadRecord.STATUS_FAILED || status == DownloadRecord.STATUS_PAUSED) failed++;
            else active++;
            statuses[i] = status;
            percents[i] = percent;
            details[i] = detail;
            signature.append(item.id).append(':').append(status).append(':').append(detail).append('|');
        }
        activeDownloadCount = active;
        // Rebuilding every card each poll was wasteful; only rebuild when something visible changed.
        String newSignature = signature.toString();
        if (newSignature.equals(lastHistorySignature) && historyList.getChildCount() > 0) return;
        lastHistorySignature = newSignature;
        historyList.removeAllViews();
        for (int i = trackedDownloads.size() - 1; i >= 0; i--) {
            addHistoryRow(trackedDownloads.get(i), statuses[i], percents[i], details[i]);
        }
        historySummary.setText(trackedDownloads.size() + " saved item" + (trackedDownloads.size() == 1 ? "" : "s") + " · Updated automatically");
        renderHistoryStats(trackedDownloads.size(), active, completed, failed);
        if (trackedDownloads.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(dp(24), dp(30), dp(24), dp(30));
            empty.setBackground(historyCardBackground());
            ImageView icon = new ImageView(this);
            icon.setImageResource(R.drawable.ic_history);
            icon.setColorFilter(resolveThemeColor(R.attr.downkitAccent));
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(42), dp(42));
            iconParams.bottomMargin = dp(12);
            empty.addView(icon, iconParams);
            TextView title = historyText("Nothing here yet", 16, true, resolveThemeColor(R.attr.downkitTextPrimary));
            empty.addView(title);
            TextView hint = historyText("Your downloads will appear here once you save your first post.", 12, false, resolveThemeColor(R.attr.downkitTextSecondary));
            hint.setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
            hintParams.topMargin = dp(7);
            empty.addView(hint, hintParams);
            historyList.addView(empty);
        }
    }

    private void renderHistoryStats(int total, int active, int completed, int failed) {
        if (historyStats == null) return;
        historyStats.removeAllViews();
        addHistoryStat("TOTAL", String.valueOf(total), resolveThemeColor(R.attr.downkitAccent), true);
        addHistoryStat("ACTIVE", String.valueOf(active), Color.parseColor("#F59E0B"), false);
        addHistoryStat("SAVED", String.valueOf(completed), Color.parseColor("#10B981"), false);
        addHistoryStat("FAILED", String.valueOf(failed), Color.parseColor("#EF4444"), false);
    }

    private void addHistoryStat(String label, String value, int accentColor, boolean first) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(android.view.Gravity.CENTER);
        tile.setPadding(dp(10), dp(12), dp(10), dp(12));

        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(resolveThemeColor(R.attr.downkitSurface));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), resolveThemeColor(R.attr.downkitStroke));
        tile.setBackground(bg);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (!first) params.leftMargin = dp(6);
        historyStats.addView(tile, params);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER);

        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(accentColor);
        View dotView = new View(this);
        dotView.setBackground(dot);
        header.addView(dotView, new LinearLayout.LayoutParams(dp(7), dp(7)));

        TextView caption = historyText(label, 9, true, resolveThemeColor(R.attr.downkitTextSecondary));
        caption.setLetterSpacing(0.05f);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-2, -2);
        captionParams.leftMargin = dp(4);
        header.addView(caption, captionParams);

        tile.addView(header);

        TextView number = historyText(value, 20, true, resolveThemeColor(R.attr.downkitTextPrimary));
        number.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams numParams = new LinearLayout.LayoutParams(-1, -2);
        numParams.topMargin = dp(5);
        tile.addView(number, numParams);
    }

    private void addHistoryRow(TrackedDownload item, int status, int percent, String detail) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(historyCardBackground());
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(14);
        historyList.addView(card, cardParams);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(top, new LinearLayout.LayoutParams(-1, -2));

        boolean isVideo = "mp4".equalsIgnoreCase(item.extension);
        boolean isYouTube = "YouTube".equalsIgnoreCase(item.platform) || YouTubeLink.isSupported(item.url)
                || (item.url != null && item.url.contains("googlevideo.com"));

        android.widget.FrameLayout thumbnailFrame = new android.widget.FrameLayout(this);
        LinearLayout.LayoutParams frameParams = new LinearLayout.LayoutParams(dp(54), dp(54));
        frameParams.rightMargin = dp(12);

        android.graphics.drawable.GradientDrawable thumbBg = new android.graphics.drawable.GradientDrawable();
        thumbBg.setColor(resolveThemeColor(R.attr.downkitSurfaceSoft));
        thumbBg.setCornerRadius(dp(12));
        thumbnailFrame.setBackground(thumbBg);

        ImageView thumbnailImg = new ImageView(this);
        thumbnailImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnailImg.setClipToOutline(true);
        thumbnailFrame.addView(thumbnailImg, new android.widget.FrameLayout.LayoutParams(-1, -1));

        ImageView mediaIcon = new ImageView(this);
        mediaIcon.setImageResource(isVideo ? R.drawable.ic_play : R.drawable.ic_image);
        int iconTint = isYouTube ? Color.parseColor("#FF0000") : resolveThemeColor(R.attr.downkitAccent);
        mediaIcon.setColorFilter(iconTint);

        android.widget.FrameLayout.LayoutParams iconOverlayParams = new android.widget.FrameLayout.LayoutParams(dp(22), dp(22));
        iconOverlayParams.gravity = android.view.Gravity.CENTER;
        thumbnailFrame.addView(mediaIcon, iconOverlayParams);

        top.addView(thumbnailFrame, frameParams);

        if (item.thumbnailUrl != null && !item.thumbnailUrl.isEmpty()) {
            loadHistoryThumbnail(thumbnailImg, item.thumbnailUrl, mediaIcon);
        }

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(info);

        String titleText = formatDisplayTitle(item);
        TextView name = historyText(titleText, 14, true, resolveThemeColor(R.attr.downkitTextPrimary));
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);

        String subText = item.filename + " · " + item.extension.toUpperCase(java.util.Locale.ROOT);
        TextView type = historyText(subText, 11, false, resolveThemeColor(R.attr.downkitTextSecondary));
        type.setMaxLines(1);
        type.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams typeParams = new LinearLayout.LayoutParams(-1, -2);
        typeParams.topMargin = dp(3);
        info.addView(type, typeParams);

        TextView badge = historyText(statusLabel(status), 9, true, statusColor(status));
        badge.setPadding(dp(10), dp(5), dp(10), dp(5));
        badge.setBackground(statusBadgeBackground(status));
        top.addView(badge);

        TextView state = historyText(detail, 12, false, resolveThemeColor(R.attr.downkitTextSecondary));
        LinearLayout.LayoutParams stateParams = new LinearLayout.LayoutParams(-1, -2);
        stateParams.topMargin = dp(12);
        card.addView(state, stateParams);

        if (status == DownloadRecord.STATUS_RUNNING) {
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            if (percent >= 0) bar.setProgress(percent);
            bar.setProgressTintList(ColorStateList.valueOf(resolveThemeColor(R.attr.downkitAccent)));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(resolveThemeColor(R.attr.downkitStroke)));
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(6));
            barParams.topMargin = dp(12);
            card.addView(bar, barParams);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, -2);
        actionsParams.topMargin = dp(14);

        if (status == DownloadRecord.STATUS_SUCCESS) {
            LinearLayout openBtn = createActionButton("Open file", R.drawable.ic_play, v -> openDownloadedItem(item));
            actions.addView(openBtn, new LinearLayout.LayoutParams(0, dp(40), 1f));
        } else if (DownloadRecord.canRetry(status)) {
            LinearLayout retryBtn = createActionButton("Try again", R.drawable.ic_download, v -> enqueueDownload(item.url, item.extension, item.thumbnailUrl, item.platform, item.title));
            actions.addView(retryBtn, new LinearLayout.LayoutParams(0, dp(40), 1f));
        }

        LinearLayout copyBtn = createActionButton("Copy link", R.drawable.ic_link, v -> copyToClipboard(item.url));
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        if (actions.getChildCount() > 0) copyParams.leftMargin = dp(8);
        actions.addView(copyBtn, copyParams);

        card.addView(actions, actionsParams);
    }

    private String formatDisplayTitle(TrackedDownload item) {
        if (item.title != null && !item.title.trim().isEmpty()) {
            return item.title.trim();
        }
        boolean isVideo = "mp4".equalsIgnoreCase(item.extension);
        if (item.platform != null && !item.platform.trim().isEmpty()) {
            return item.platform + (isVideo ? " Video" : " Photo");
        }
        if (YouTubeLink.isSupported(item.url) || (item.url != null && item.url.contains("googlevideo.com"))) {
            return item.url.contains("/shorts/") ? "YouTube Shorts Video" : "YouTube Video";
        }
        if (SnapchatLink.isSupported(item.url)) {
            return "Snapchat Video";
        }
        if (PinterestLink.isSupported(item.url) || (item.url != null && item.url.contains("pinimg.com"))) {
            return isVideo ? "Pinterest Video" : "Pinterest Photo";
        }
        if (FacebookLink.isSupported(item.url) || (item.url != null && item.url.contains("fbcdn.net"))) {
            return isVideo ? "Facebook Video" : "Facebook Photo";
        }
        if (MojLink.isSupported(item.url)) {
            return "Moj App Video";
        }
        if (ShareChatLink.isSupported(item.url)) {
            return "ShareChat Video";
        }
        return isVideo ? "Instagram Reel Video" : "Instagram Photo";
    }

    private LinearLayout createActionButton(String label, int iconRes, View.OnClickListener click) {
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(android.view.Gravity.CENTER);
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        btn.setBackgroundResource(R.drawable.bg_secondary_button);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(click);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(resolveThemeColor(R.attr.downkitAccent));
        btn.addView(icon, new LinearLayout.LayoutParams(dp(18), dp(18)));

        TextView text = historyText(label, 12, true, resolveThemeColor(R.attr.downkitTextPrimary));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(-2, -2);
        textParams.leftMargin = dp(6);
        btn.addView(text, textParams);

        return btn;
    }

    private void openDownloadedItem(TrackedDownload item) {
        if (DownloadJobStore.isAppJobId(item.id)) {
            DownloadJob job = jobStore.find(item.id);
            String saved = job == null ? null : job.savedUri;
            try {
                if (saved != null && saved.startsWith("content://")) {
                    String mime = DownloadJob.resolveType(job.savedName != null
                            ? job.savedName.substring(job.savedName.lastIndexOf('.') + 1) : item.extension, null)[1];
                    Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                    viewIntent.setDataAndType(Uri.parse(saved), mime);
                    viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(viewIntent);
                    return;
                }
                startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            } catch (Exception ex) {
                Toast.makeText(this, "File saved in your Downloads folder", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager != null) {
                Uri fileUri = manager.getUriForDownloadedFile(item.id);
                if (fileUri != null) {
                    String mime = "mp4".equalsIgnoreCase(item.extension) ? "video/mp4" : "image/jpeg";
                    Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                    viewIntent.setDataAndType(fileUri, mime);
                    viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(viewIntent);
                    return;
                }
            }
            startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
        } catch (Exception ex) {
            try {
                startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            } catch (Exception fallbackEx) {
                Toast.makeText(this, "Files saved in Downloads folder", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void copyToClipboard(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null && text != null && !text.isEmpty()) {
            ClipData clip = ClipData.newPlainText("Media URL", text);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Link copied to clipboard", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView historyText(String text, int size, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD));
        } else {
            view.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
        }
        return view;
    }

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private android.graphics.drawable.GradientDrawable historyCardBackground() {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(resolveThemeColor(R.attr.downkitSurface));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), resolveThemeColor(R.attr.downkitStroke));
        return bg;
    }

    private int statusColor(int status) {
        if (status == DownloadRecord.STATUS_SUCCESS) return Color.rgb(22, 163, 74);
        if (status == DownloadRecord.STATUS_FAILED || status == DownloadRecord.STATUS_PAUSED) return Color.rgb(220, 75, 75);
        return resolveThemeColor(R.attr.downkitAccent);
    }

    private String statusLabel(int status) {
        if (status == DownloadRecord.STATUS_SUCCESS) return "SAVED";
        if (status == DownloadRecord.STATUS_FAILED) return "FAILED";
        if (status == DownloadRecord.STATUS_PAUSED) return "PAUSED";
        return "IN PROGRESS";
    }

    private android.graphics.drawable.GradientDrawable statusBadgeBackground(int status) {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        int color = statusColor(status);
        bg.setColor(Color.argb(24, Color.red(color), Color.green(color), Color.blue(color)));
        bg.setCornerRadius(dp(30));
        return bg;
    }


    private void setupEdgeToEdgeAndInsets() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        View root = findViewById(android.R.id.content);
        if (root != null) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                int statusBarInset;
                int navBarInset;
                int imeInset = 0;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Insets statusBar = insets.getInsets(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.displayCutout());
                    android.graphics.Insets navBar = insets.getInsets(android.view.WindowInsets.Type.navigationBars());
                    android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
                    statusBarInset = statusBar.top;
                    navBarInset = navBar.bottom;
                    imeInset = ime.bottom;
                } else {
                    statusBarInset = insets.getSystemWindowInsetTop();
                    navBarInset = insets.getSystemWindowInsetBottom();
                }

                View topHeaderBar = findViewById(R.id.topHeaderBar);
                if (topHeaderBar != null) {
                    topHeaderBar.setPadding(dp(18), statusBarInset + dp(8), dp(16), dp(8));
                }

                View bottomNavigation = findViewById(R.id.bottomNavigation);
                if (bottomNavigation != null) {
                    int bottomPad = Math.max(navBarInset, imeInset);
                    bottomNavigation.setPadding(dp(12), dp(4), dp(12), bottomPad + dp(4));
                }
                return insets;
            });
        }
    }

    private int resolveThemeColor(int attribute) {
        TypedValue value = new TypedValue();
        getTheme().resolveAttribute(attribute, value, true);
        return value.data;
    }

    private void loadHistoryThumbnail(ImageView imageView, String thumbnailUrl, ImageView iconOverlay) {
        if (thumbnailUrl == null || thumbnailUrl.trim().isEmpty()) return;
        Bitmap cached = THUMBNAIL_CACHE.get(thumbnailUrl);
        if (cached != null) {
            imageView.setImageBitmap(cached);
            if (iconOverlay != null) {
                iconOverlay.setColorFilter(Color.WHITE);
                iconOverlay.setBackgroundResource(R.drawable.bg_nav_selected);
                iconOverlay.setPadding(dp(3), dp(3), dp(3), dp(3));
            }
            return;
        }
        // Expired Instagram thumbnail links fail forever; without this check every history refresh
        // (once per second) started new network requests that slowed down the real download.
        if (FAILED_THUMBNAILS.contains(thumbnailUrl) || !loadingThumbnails.add(thumbnailUrl)) return;
        thumbnailExecutor.execute(() -> {
            Bitmap bitmap = decodeSampledBitmapFromUrl(thumbnailUrl, dp(108), dp(108), 8000);
            runOnUiThread(() -> loadingThumbnails.remove(thumbnailUrl));
            if (bitmap == null) {
                FAILED_THUMBNAILS.add(thumbnailUrl);
                return;
            }
            THUMBNAIL_CACHE.put(thumbnailUrl, bitmap);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                imageView.setImageBitmap(bitmap);
                if (iconOverlay != null) {
                    iconOverlay.setColorFilter(Color.WHITE);
                    iconOverlay.setBackgroundResource(R.drawable.bg_nav_selected);
                    iconOverlay.setPadding(dp(3), dp(3), dp(3), dp(3));
                }
            });
        });
    }

    private static final class TrackedDownload {
        final long id;
        final String url, extension, filename, thumbnailUrl, platform, title;
        TrackedDownload(long id, String url, String extension, String filename, String thumbnailUrl, String platform, String title) {
            this.id = id;
            this.url = url;
            this.extension = extension;
            this.filename = filename;
            this.thumbnailUrl = thumbnailUrl;
            this.platform = platform;
            this.title = title;
        }
    }

    private static final class PendingDownload {
        final String url, extension, thumbnailUrl, platform, title;
        PendingDownload(String url, String extension, String thumbnailUrl, String platform, String title) {
            this.url = url;
            this.extension = extension;
            this.thumbnailUrl = thumbnailUrl;
            this.platform = platform;
            this.title = title;
        }
    }

    private static final class DownloadQueryResult {
        final int state, reason;
        final long soFar, total;
        DownloadQueryResult(int state, long soFar, long total, int reason) {
            this.state = state;
            this.soFar = soFar;
            this.total = total;
            this.reason = reason;
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        historyHandler.removeCallbacks(historyRefresh);
        historyHandler.removeCallbacks(homeDownloadProgressRefresh);
        executor.shutdownNow();
        lookupExecutor.shutdownNow();
        thumbnailExecutor.shutdownNow();
    }
}
