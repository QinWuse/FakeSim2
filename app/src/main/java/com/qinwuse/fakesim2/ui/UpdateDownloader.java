package com.qinwuse.fakesim2.ui;

import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 下载新版 APK 到应用缓存目录，供应用内直接调起系统安装器。
 */
public final class UpdateDownloader {

    private static final String TAG = "FakeSim2Update";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "FS2-UpdateDownload");
        thread.setDaemon(true);
        return thread;
    });

    public interface ProgressCallback {
        void onProgress(long downloaded, long total);
    }

    public interface Callback {
        void onResult(File file, String error);
    }

    private UpdateDownloader() {
    }

    public static void downloadAsync(String url, File destination,
                                     ProgressCallback progress, Callback callback) {
        IO.execute(() -> {
            HttpURLConnection connection = null;
            File part = null;
            try {
                connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setInstanceFollowRedirects(true);
                connection.setConnectTimeout(15_000);
                connection.setReadTimeout(30_000);
                connection.setRequestProperty("User-Agent", "FakeSim2-Update");
                connection.setRequestProperty("Accept", "application/octet-stream");
                int code = connection.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new IllegalStateException("下载接口 HTTP " + code);
                }
                long total = connection.getContentLengthLong();
                File parent = destination.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
                    throw new IOException("无法创建下载目录");
                }
                part = new File(destination.getAbsolutePath() + ".part");
                if (part.exists()) part.delete();

                long downloaded = 0L;
                long lastReported = 0L;
                try (InputStream in = connection.getInputStream();
                     FileOutputStream out = new FileOutputStream(part)) {
                    byte[] buffer = new byte[16 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        downloaded += read;
                        if (downloaded - lastReported >= 256 * 1024
                                || (total > 0 && downloaded >= total)) {
                            lastReported = downloaded;
                            if (progress != null) progress.onProgress(downloaded, total);
                        }
                    }
                    out.flush();
                }

                if (part.length() < 1024) {
                    throw new IOException("下载文件过小，可能不是有效的安装包");
                }
                try (FileInputStream check = new FileInputStream(part)) {
                    int b1 = check.read();
                    int b2 = check.read();
                    if (b1 != 'P' || b2 != 'K') {
                        throw new IOException("下载文件不是有效的APK安装包");
                    }
                }
                if (destination.exists()) destination.delete();
                if (!part.renameTo(destination)) {
                    throw new IOException("保存安装包失败");
                }
                if (progress != null) progress.onProgress(destination.length(), destination.length());
                if (callback != null) callback.onResult(destination, null);
            } catch (Throwable error) {
                if (part != null && part.exists()) part.delete();
                Log.w(TAG, "update download failed: " + error);
                if (callback != null) callback.onResult(null, friendlyError(error));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static String friendlyError(Throwable error) {
        if (error == null) return "未知错误";
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return error.getClass().getSimpleName();
        }
        return message;
    }
}