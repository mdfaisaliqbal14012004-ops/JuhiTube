package com.faisal.downkit;

import android.app.Activity;
import android.os.Bundle;
import android.transition.TransitionManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class FaqActivity extends Activity {

    private static class FaqItem {
        final String question;
        final String answer;

        FaqItem(String question, String answer) {
            this.question = question;
            this.answer = answer;
        }
    }

    private int currentlyExpandedIndex = -1;
    private final List<View> answerViews = new ArrayList<>();
    private final List<TextView> iconViews = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        boolean dark = getSharedPreferences("downkit_settings", MODE_PRIVATE).getBoolean("dark_mode", false);
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_faq);
        setupEdgeToEdgeAndInsets();

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        buildFaqList();
    }

    private void buildFaqList() {
        LinearLayout container = findViewById(R.id.faqContainer);
        if (container == null) return;
        container.removeAllViews();
        answerViews.clear();
        iconViews.clear();
        currentlyExpandedIndex = -1;

        List<FaqItem> items = getFaqItems();
        int accentColor = resolveThemeColor(R.attr.downkitAccent);
        int primaryColor = resolveThemeColor(R.attr.downkitTextPrimary);
        int secondaryColor = resolveThemeColor(R.attr.downkitTextSecondary);

        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            FaqItem item = items.get(i);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(18), dp(16), dp(18), dp(16));
            card.setBackgroundResource(R.drawable.bg_surface_card);

            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            cardParams.bottomMargin = dp(12);

            // Question Header Row
            LinearLayout headerRow = new LinearLayout(this);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            headerRow.setClickable(true);
            headerRow.setFocusable(true);

            TypedValue outValue = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
            headerRow.setBackgroundResource(outValue.resourceId);

            TextView questionText = new TextView(this);
            questionText.setText(item.question);
            questionText.setTextColor(primaryColor);
            questionText.setTextSize(15);
            questionText.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            LinearLayout.LayoutParams qParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            headerRow.addView(questionText, qParams);

            TextView toggleIcon = new TextView(this);
            toggleIcon.setText("＋");
            toggleIcon.setTextColor(accentColor);
            toggleIcon.setTextSize(18);
            toggleIcon.setTypeface(null, android.graphics.Typeface.BOLD);
            toggleIcon.setPadding(dp(8), 0, 0, 0);
            headerRow.addView(toggleIcon);

            card.addView(headerRow);

            // Answer Layout (collapsed by default)
            LinearLayout answerLayout = new LinearLayout(this);
            answerLayout.setOrientation(LinearLayout.VERTICAL);
            answerLayout.setVisibility(View.GONE);

            View divider = new View(this);
            divider.setBackgroundColor(resolveThemeColor(R.attr.downkitStroke));
            LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            divParams.setMargins(0, dp(12), 0, dp(12));
            answerLayout.addView(divider, divParams);

            TextView answerText = new TextView(this);
            answerText.setText(item.answer);
            answerText.setTextColor(secondaryColor);
            answerText.setTextSize(13);
            answerText.setLineSpacing(dp(3), 1f);
            answerText.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
            answerLayout.addView(answerText);

            card.addView(answerLayout);

            answerViews.add(answerLayout);
            iconViews.add(toggleIcon);

            headerRow.setOnClickListener(v -> toggleAccordion(container, index));

            container.addView(card, cardParams);
        }
    }

    private void toggleAccordion(LinearLayout container, int index) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
            TransitionManager.beginDelayedTransition(container);
        }

        if (currentlyExpandedIndex == index) {
            // Collapse current
            answerViews.get(index).setVisibility(View.GONE);
            iconViews.get(index).setText("＋");
            currentlyExpandedIndex = -1;
        } else {
            // Collapse previous
            if (currentlyExpandedIndex != -1 && currentlyExpandedIndex < answerViews.size()) {
                answerViews.get(currentlyExpandedIndex).setVisibility(View.GONE);
                iconViews.get(currentlyExpandedIndex).setText("＋");
            }
            // Expand newly selected
            answerViews.get(index).setVisibility(View.VISIBLE);
            iconViews.get(index).setText("−");
            currentlyExpandedIndex = index;
        }
    }

    private List<FaqItem> getFaqItems() {
        List<FaqItem> list = new ArrayList<>();
        list.add(new FaqItem(
                "Q1. What is JuhiTube?",
                "JuhiTube is an Android application designed to provide supported video download features through a simple and user-friendly interface."
        ));
        list.add(new FaqItem(
                "Q2. Is JuhiTube free?",
                "JuhiTube is intended to provide its available features without requiring payment. Only publicly accessible media is supported."
        ));
        list.add(new FaqItem(
                "Q3. How can I download a video?",
                "Copy a supported public video link, paste it into JuhiTube and follow the available download instructions."
        ));
        list.add(new FaqItem(
                "Q4. Why is my video not downloading?",
                "Check your internet connection, verify the link and make sure the content is publicly accessible and supported."
        ));
        list.add(new FaqItem(
                "Q5. Can I download private Instagram videos?",
                "JuhiTube must respect account privacy and platform restrictions. It must not bypass private account protections."
        ));
        list.add(new FaqItem(
                "Q6. Why is video information not loading?",
                "The link may be unsupported, the internet connection may be unstable, or the source platform may have changed."
        ));
        list.add(new FaqItem(
                "Q7. Where are downloaded videos saved?",
                "Downloaded media files are saved to your device's standard Downloads folder (/storage/emulated/0/Download/)."
        ));
        list.add(new FaqItem(
                "Q8. Does JuhiTube require internet access?",
                "An internet connection is required to fetch supported online video information and download content."
        ));
        list.add(new FaqItem(
                "Q9. Does JuhiTube store personal information?",
                "JuhiTube does not collect, store, or transmit your personal data. All download requests are processed locally on your device."
        ));
        list.add(new FaqItem(
                "Q10. How can I report an issue?",
                "Use the FAQ and feedback section or contact the developer via the About Developer screen options in the app."
        ));
        return list;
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
                } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
                    statusBarInset = insets.getSystemWindowInsetTop();
                    navBarInset = insets.getSystemWindowInsetBottom();
                }

                View topHeaderBar = findViewById(R.id.topHeaderBar);
                if (topHeaderBar != null) {
                    topHeaderBar.setPadding(dp(16), statusBarInset + dp(8), dp(16), dp(8));
                }

                View faqContainer = findViewById(R.id.faqContainer);
                if (faqContainer != null) {
                    faqContainer.setPadding(dp(18), dp(18), dp(18), navBarInset + dp(28));
                }
                return insets;
            });
        }
    }

    private int resolveThemeColor(int attr) {
        TypedValue value = new TypedValue();
        getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
