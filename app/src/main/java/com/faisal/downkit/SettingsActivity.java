package com.faisal.downkit;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

public class SettingsActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        boolean dark = getSharedPreferences("downkit_settings", MODE_PRIVATE).getBoolean("dark_mode", false);
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        setupEdgeToEdgeAndInsets();

        Button toggle = findViewById(R.id.settingsThemeToggle);
        toggle.setText(dark ? "Switch to light mode" : "Switch to dark mode");
        toggle.setOnClickListener(v -> {
            getSharedPreferences("downkit_settings", MODE_PRIVATE).edit().putBoolean("dark_mode", !dark).apply();
            recreate();
        });
        findViewById(R.id.navHome).setOnClickListener(v -> finish());
        findViewById(R.id.navDownloads).setOnClickListener(v -> {
            Intent intent = new Intent(this, DownloadsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finish();
        });
        findViewById(R.id.navSettings).setOnClickListener(v -> { });

        android.view.View cardAboutDev = findViewById(R.id.settingsCardAboutDev);
        if (cardAboutDev != null) {
            cardAboutDev.setOnClickListener(v -> startActivity(new Intent(this, AboutDeveloperActivity.class)));
        }

        android.view.View cardFaq = findViewById(R.id.settingsCardFaq);
        if (cardFaq != null) {
            cardFaq.setOnClickListener(v -> startActivity(new Intent(this, FaqActivity.class)));
        }

        updateNavigation(R.id.navSettings);
    }

    private void updateNavigation(int selectedId) {
        int accent = getColorForAttr(R.attr.downkitAccent);
        int secondary = getColorForAttr(R.attr.downkitTextSecondary);
        android.widget.TextView[] items = {findViewById(R.id.navHome), findViewById(R.id.navDownloads), findViewById(R.id.navSettings)};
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

    private int getColorForAttr(int attr) {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private void setupEdgeToEdgeAndInsets() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        android.view.View root = findViewById(android.R.id.content);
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
                android.view.View contentContainer = findViewById(R.id.settingsContentContainer);
                if (contentContainer != null) {
                    contentContainer.setPadding(dp(22), statusBarInset + dp(22), dp(22), dp(22));
                }
                android.view.View bottomNavigation = findViewById(R.id.bottomNavigation);
                if (bottomNavigation != null) {
                    bottomNavigation.setPadding(dp(12), dp(4), dp(12), navBarInset + dp(4));
                }
                return insets;
            });
        }
    }
}
