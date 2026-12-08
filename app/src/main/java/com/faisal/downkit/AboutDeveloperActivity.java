package com.faisal.downkit;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

public class AboutDeveloperActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        boolean dark = getSharedPreferences("downkit_settings", MODE_PRIVATE).getBoolean("dark_mode", false);
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about_developer);
        setupEdgeToEdgeAndInsets();

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        ImageView profileImage = findViewById(R.id.profileImage);
        if (profileImage != null) {
            try {
                int targetPx = dp(128);
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeResource(getResources(), R.drawable.developer_photo, bounds);

                int sampleSize = 1;
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    int halfW = bounds.outWidth / 2;
                    int halfH = bounds.outHeight / 2;
                    while ((halfW / sampleSize) >= targetPx && (halfH / sampleSize) >= targetPx) {
                        sampleSize *= 2;
                    }
                }

                BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
                decodeOpts.inSampleSize = sampleSize;
                Bitmap original = BitmapFactory.decodeResource(getResources(), R.drawable.developer_photo, decodeOpts);
                if (original != null) {
                    Bitmap circular = getCircularBitmap(original);
                    if (circular != original) {
                        original.recycle();
                    }
                    profileImage.setImageBitmap(circular);
                }
            } catch (Exception ignored) {}
        }

        View cardFaq = findViewById(R.id.cardFaq);
        if (cardFaq != null) {
            cardFaq.setOnClickListener(v -> startActivity(new Intent(this, FaqActivity.class)));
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
                } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
                    statusBarInset = insets.getSystemWindowInsetTop();
                    navBarInset = insets.getSystemWindowInsetBottom();
                }

                View topHeaderBar = findViewById(R.id.topHeaderBar);
                if (topHeaderBar != null) {
                    topHeaderBar.setPadding(dp(16), statusBarInset + dp(8), dp(16), dp(8));
                }

                View contentContainer = findViewById(R.id.contentContainer);
                if (contentContainer != null) {
                    contentContainer.setPadding(dp(20), dp(16), dp(20), navBarInset + dp(28));
                }
                return insets;
            });
        }
    }

    public static Bitmap getCircularBitmap(Bitmap bitmap) {
        int size = Math.min(bitmap.getWidth(), bitmap.getHeight());
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);

        final Paint paint = new Paint();
        final Rect rect = new Rect(0, 0, size, size);
        final RectF rectF = new RectF(rect);

        paint.setAntiAlias(true);
        canvas.drawARGB(0, 0, 0, 0);
        canvas.drawRoundRect(rectF, size / 2f, size / 2f, paint);

        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        int srcX = (bitmap.getWidth() - size) / 2;
        int srcY = (bitmap.getHeight() - size) / 2;
        canvas.drawBitmap(bitmap, new Rect(srcX, srcY, srcX + size, srcY + size), rect, paint);
        return output;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
