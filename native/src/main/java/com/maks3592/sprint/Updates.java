package com.maks3592.sprint;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import android.util.Log;
import org.json.JSONObject;

final class Updates {
    private static final String ROOT = "https://github.com/Xbow3ry/realistic-sprint-simulator/releases/download/android-preview/";
    private static final String APK = "RealisticSprintSimulator-Preview.apk";
    private static final long REMINDER_INTERVAL = 300_000;
    private final Activity activity;
    private final WebView game;
    private final LinearLayout gate;
    private final TextView statusText;
    private final Button action;
    private final Button offline;
    private final Handler reminders = new Handler(Looper.getMainLooper());
    private final Runnable reminder = this::remind;
    private boolean foreground;
    private long nextReminder;
    private boolean loaded;
    private volatile boolean busy;

    Updates(Activity activity, FrameLayout viewport, WebView game) {
        this.activity = activity;
        this.game = game;
        gate = new LinearLayout(activity);
        gate.setOrientation(LinearLayout.VERTICAL);
        gate.setGravity(Gravity.CENTER);
        int padding = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        gate.setPadding(padding, padding, padding, padding);
        gate.setBackgroundColor(0xff0b1120);
        statusText = new TextView(activity);
        statusText.setTextColor(0xfff4f1ea);
        statusText.setTextSize(20);
        statusText.setGravity(Gravity.CENTER);
        gate.addView(statusText);
        action = new Button(activity);
        action.setAllCaps(false);
        gate.addView(action);
        offline = new Button(activity);
        offline.setAllCaps(false);
        offline.setText("Играть офлайн");
        offline.setOnClickListener(view -> openGame());
        gate.addView(offline);
        viewport.addView(gate, new FrameLayout.LayoutParams(-1, -1));
        game.setVisibility(View.GONE);
    }

    boolean isBlocked() { return gate.getVisibility() == View.VISIBLE; }

    void resumeReminders() {
        foreground = true;
        scheduleReminder();
    }

    void pauseReminders() {
        foreground = false;
        reminders.removeCallbacks(reminder);
    }

    private void scheduleReminder() {
        reminders.removeCallbacks(reminder);
        if (foreground && !isBlocked()) {
            reminders.postDelayed(reminder, Math.max(0L, nextReminder - SystemClock.elapsedRealtime()));
        }
    }

    private void remind() {
        if (!foreground || isBlocked()) return;
        nextReminder = SystemClock.elapsedRealtime() + REMINDER_INTERVAL;
        scheduleReminder();
        check(false);
    }

    private void showGate(String text, String label, Runnable handler) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!isBlocked() && loaded) game.onPause();
        game.setVisibility(View.GONE);
        statusText.setText(text);
        action.setVisibility(handler == null ? View.GONE : View.VISIBLE);
        action.setText(label);
        action.setOnClickListener(handler == null ? null : view -> handler.run());
        offline.setVisibility(handler == null ? View.GONE : View.VISIBLE);
        gate.setVisibility(View.VISIBLE);
        scheduleReminder();
    }

    private void openGame() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        gate.setVisibility(View.GONE);
        game.setVisibility(View.VISIBLE);
        if (loaded) game.onResume();
        else {
            loaded = true;
            game.loadUrl("file:///android_asset/index.html");
        }
        nextReminder = SystemClock.elapsedRealtime() + REMINDER_INTERVAL;
        scheduleReminder();
    }

    private void offerUpdate(String text, String label, Runnable action, boolean manual) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (isBlocked() || manual) {
            showGate(text, label, action);
            return;
        }
        if (!foreground) return;
        game.evaluateJavascript("!!document.querySelector('#s-race:not([hidden]),#s-jump:not([hidden]),#s-rope:not([hidden])')", active -> {
            if (!foreground || activity.isFinishing() || activity.isDestroyed()) return;
            if ("true".equals(active)) message("Доступно обновление. Проверь его в меню «Клуб».");
            else showGate(text, label, action);
        });
    }

    private SharedPreferences updateState() {
        return activity.getSharedPreferences("app_updates", Context.MODE_PRIVATE);
    }

    private boolean hasKnownUpdate() {
        try {
            return updateState().getInt("required_version", 0) > installedVersion();
        } catch (PackageManager.NameNotFoundException error) {
            return false;
        }
    }

    @JavascriptInterface public void manualCheck() { activity.runOnUiThread(() -> check(true)); }

    void check(boolean manual) {
        if (busy) return;
        ConnectivityManager network = activity.getSystemService(ConnectivityManager.class);
        if (network != null && network.getActiveNetwork() == null) {
            handleCheckFailure(manual);
            return;
        }
        busy = true;
        if (isBlocked()) showGate("Проверяю обновления…", "", null);
        new Thread(() -> {
            try (InputStream input = open("update.json?t=" + System.currentTimeMillis())) {
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                copy(input, data, 16384);
                JSONObject release = new JSONObject(data.toString("UTF-8"));
                int version = release.getInt("versionCode");
                if (version <= 0 || !activity.getPackageName().equals(release.getString("packageName"))) {
                    throw new IOException("Update metadata");
                }
                if (version <= installedVersion()) {
                    if (hasKnownUpdate()) throw new IOException("Outdated update metadata");
                    activity.runOnUiThread(() -> {
                        if (isBlocked()) openGame();
                        else if (manual) message("Установлена актуальная версия");
                    });
                    return;
                }
                String hash = release.getString("sha256");
                if (!hash.matches("[a-fA-F0-9]{64}")) throw new IOException("Checksum");
                SharedPreferences state = updateState();
                int knownVersion = state.getInt("required_version", 0);
                if (version < knownVersion) throw new IOException("Outdated update metadata");
                if (version > knownVersion) state.edit().putInt("required_version", version).commit();
                String name = release.optString("versionName", String.valueOf(version));
                activity.runOnUiThread(() -> offerUpdate("Доступно обновление\nВерсия " + name,
                    "Скачать и установить", () -> download(version, hash), manual));
            } catch (Exception failure) {
                activity.runOnUiThread(() -> handleCheckFailure(manual));
            } finally { busy = false; }
        }, "sprint-update-check").start();
    }

    private void handleCheckFailure(boolean manual) {
        if (hasKnownUpdate()) {
            offerUpdate("Доступно обновление. Подключись к интернету, чтобы скачать его.",
                "Повторить проверку", () -> check(false), manual);
        } else {
            if (isBlocked()) openGame();
            if (manual) message("Не удалось проверить обновление");
        }
    }

    private long installedVersion() throws PackageManager.NameNotFoundException {
        PackageInfo info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    private void download(int version, String hash) {
        if (busy) return;
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity).setMessage("Разреши установку APK для игры, затем повтори проверку обновления.")
                .setNegativeButton("Позже", null).setPositiveButton("Настройки", (d, which) ->
                    activity.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + activity.getPackageName())))).show();
            return;
        }
        busy = true;
        showGate("Скачиваю обновление…", "", null);
        new Thread(() -> {
            File file = new File(activity.getCacheDir(), "next.apk");
            String stage = "Не удалось скачать APK";
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                try (InputStream input = open(APK + "?version=" + version + "&sha=" + hash);
                     java.security.DigestOutputStream output = new java.security.DigestOutputStream(new FileOutputStream(file), digest)) {
                    copy(input, output, 100000000);
                }
                stage = "Контрольная сумма APK не совпала. Проверь обновление ещё раз.";
                StringBuilder actual = new StringBuilder();
                for (byte value : digest.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
                if (!hash.equalsIgnoreCase(actual.toString())) throw new IOException("Checksum");
                stage = "APK не подходит для установленной версии игры";
                PackageManager pm = activity.getPackageManager();
                int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
                PackageInfo next = pm.getPackageArchiveInfo(file.getPath(), flags);
                PackageInfo current = pm.getPackageInfo(activity.getPackageName(), flags);
                Signature[] installedSigners = signers(current);
                if (next == null || !current.packageName.equals(next.packageName) || next.versionCode != version
                    || version <= installedVersion() || installedSigners == null || !Arrays.equals(installedSigners, signers(next)))
                    throw new IOException("APK identity");
                stage = "Android не смог открыть установщик обновления";
                install(pm.getPackageInstaller(), file);
                activity.runOnUiThread(() -> showGate("Подтверди установку в Android.",
                    "Повторить проверку", () -> check(false)));
            } catch (Exception failure) {
                Log.w("SprintUpdates", stage, failure);
                String error = stage;
                activity.runOnUiThread(() -> showGate(error, "Повторить проверку", () -> check(false)));
            } finally { file.delete(); busy = false; }
        }, "sprint-update-download").start();
    }

    private static Signature[] signers(PackageInfo info) {
        if (Build.VERSION.SDK_INT >= 28) {
            return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
        }
        return info.signatures;
    }

    private void install(PackageInstaller installer, File file) throws Exception {
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(activity.getPackageName());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream input = new FileInputStream(file);
                 OutputStream output = session.openWrite("base.apk", 0, file.length())) {
                copy(input, output, 100000000);
                session.fsync(output);
            }
            Intent status = new Intent(activity, UpdateStatus.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            session.commit(PendingIntent.getBroadcast(activity, id, status, flags).getIntentSender());
        } catch (Exception failure) {
            installer.abandonSession(id);
            throw failure;
        }
    }

    private static InputStream open(String asset) throws IOException {
        java.net.URLConnection connection = new URL(ROOT + asset).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Cache-Control", "no-cache");
        return connection.getInputStream();
    }

    private static void copy(InputStream input, OutputStream output, int limit) throws IOException {
        byte[] buffer = new byte[16384];
        int count, total = 0;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new IOException("File too large");
            output.write(buffer, 0, count);
        }
    }

    private void message(String text) {
        activity.runOnUiThread(() -> Toast.makeText(activity, text, Toast.LENGTH_LONG).show());
    }
}
