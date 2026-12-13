package com.maks3592.sprint;

import android.app.Activity;
import android.os.Bundle;
import android.view.Display;
import android.view.WindowManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class Sprint extends Activity {
    private WebView game;
    private Updates updates;
    private byte[] pendingPhoto;

    private final class Photos {
        @android.webkit.JavascriptInterface public void save(String url) {
            if (url == null || !url.startsWith("data:image/png;base64,") || url.length() > 24000000) return;
            byte[] bytes;
            try { bytes = android.util.Base64.decode(url.substring(22), android.util.Base64.DEFAULT); }
            catch (IllegalArgumentException error) { return; }
            runOnUiThread(() -> {
                if (pendingPhoto != null) return;
                pendingPhoto = bytes;
                android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("image/png")
                    .putExtra(android.content.Intent.EXTRA_TITLE, "Sprint-finish.png");
                startActivityForResult(intent, 21);
            });
        }
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent intent) {
        super.onActivityResult(request, result, intent);
        if (request != 21) return;
        byte[] bytes = pendingPhoto;
        pendingPhoto = null;
        if (result != RESULT_OK || bytes == null || intent == null || intent.getData() == null) return;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(intent.getData(), "wt")) {
            if (out != null) out.write(bytes);
        } catch (java.io.IOException error) {
            android.widget.Toast.makeText(this, "Не удалось сохранить снимок", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Display display = getWindowManager().getDefaultDisplay();
        Display.Mode best = display.getMode();
        for (Display.Mode mode : display.getSupportedModes()) {
            if (mode.getPhysicalWidth() == best.getPhysicalWidth() && mode.getPhysicalHeight() == best.getPhysicalHeight() && mode.getRefreshRate() > best.getRefreshRate()) best = mode;
        }
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.preferredDisplayModeId = best.getModeId();
        getWindow().setAttributes(params);
        game = new WebView(this);
        game.setBackgroundColor(0xff0b1120);
        game.getSettings().setJavaScriptEnabled(true);
        game.getSettings().setDomStorageEnabled(true);
        game.getSettings().setAllowContentAccess(false);
        game.getSettings().setBlockNetworkLoads(true);
        game.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) { return true; }
        });
        game.addJavascriptInterface(new Photos(), "SprintPhotos");
        android.widget.FrameLayout viewport = new android.widget.FrameLayout(this);
        viewport.setBackgroundColor(0xff0b1120);
        viewport.addView(game, new android.widget.FrameLayout.LayoutParams(-1, -1));
        updates = new Updates(this, viewport, game);
        game.addJavascriptInterface(updates, "SprintUpdates");
        viewport.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return android.view.WindowInsets.CONSUMED;
            }
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(viewport);
        viewport.requestApplyInsets();
        updates.check(false);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::gameBack);
        }
    }

    @Override public void onBackPressed() { gameBack(); }

    private void gameBack() {
        if (updates.isBlocked()) {
            finish();
            return;
        }
        game.evaluateJavascript("typeof window.sprintBack === 'function' && window.sprintBack()", result -> {
            if ("true".equals(result) && !isFinishing()) finish();
        });
    }

    @Override protected void onPause() {
        updates.pauseReminders();
        game.onPause();
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        if (!updates.isBlocked()) game.onResume();
        updates.resumeReminders();
    }
    @Override protected void onDestroy() { game.destroy(); super.onDestroy(); }
}
