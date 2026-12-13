package com.maks3592.sprint;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import android.webkit.JavascriptInterface;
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
    private final Activity activity;
    private volatile boolean busy;

    Updates(Activity activity) { this.activity = activity; }

    @JavascriptInterface public void manualCheck() { activity.runOnUiThread(() -> check(true)); }

    void check(boolean manual) {
        if (busy) return;
        busy = true;
        new Thread(() -> {
            try (InputStream input = open("update.json?t=" + System.currentTimeMillis())) {
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                copy(input, data, 16384);
                JSONObject release = new JSONObject(data.toString("UTF-8"));
                int version = release.getInt("versionCode");
                if (!activity.getPackageName().equals(release.getString("packageName"))) return;
                if (version <= installedVersion()) {
                    if (manual) message("Установлена актуальная версия");
                    return;
                }
                String hash = release.getString("sha256");
                if (!hash.matches("[a-fA-F0-9]{64}")) throw new IOException("Checksum");
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    new AlertDialog.Builder(activity).setTitle("Доступно обновление")
                        .setMessage("Версия " + release.optString("versionName", String.valueOf(version)))
                        .setNegativeButton("Позже", null)
                        .setPositiveButton("Скачать", (d, which) -> download(version, hash)).show();
                });
            } catch (Exception failure) {
                if (manual) message("Не удалось проверить обновление");
            } finally { busy = false; }
        }, "sprint-update-check").start();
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
        message("Скачиваю обновление");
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
            } catch (Exception failure) {
                Log.w("SprintUpdates", stage, failure);
                message(stage);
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
