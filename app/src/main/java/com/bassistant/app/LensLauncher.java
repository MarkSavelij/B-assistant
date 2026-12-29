/*
 * SPDX-FileCopyrightText: 2025 Andrew Gunnerson
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.app.ActivityOptions;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Encodes a system-captured screenshot on a high-priority background worker while launching Google
 * Lens in parallel behind {@link CaptureFileProvider}.
 */
public final class LensLauncher {
    private static final String TAG = LensLauncher.class.getSimpleName();

    private static final String GOOGLE_APP = SetupNavigator.GOOGLE_APP_PACKAGE;
    private static final String LENS_SHARE_ACTIVITY =
            "com.google.android.apps.search.lens.LensShareEntryPointActivity";

    private static final String FILE_PREFIX = "capture_";
    private static final String FILE_EXTENSION = "png";
    private static final String MIME_TYPE = "image/png";
    private static final String TEMP_SUFFIX = ".part";
    private static final long STALE_CAPTURE_MS = 60_000L;

    private static final Executor WORKER = Executors.newSingleThreadExecutor(runnable -> new Thread(() -> {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY);
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Could not raise encoder thread priority", e);
        }
        runnable.run();
    }, "ScreenshotEncoder"));

    private LensLauncher() {}

    /**
     * Launches Google Lens immediately and encodes {@code screenshot} as a lossless PNG in the
     * background. Does not recycle {@code screenshot} directly if it is shared with the session
     * UI; copies hardware bitmaps to software {@code ARGB_8888} on the worker thread.
     */
    public static void launchWithBitmap(Context context, Bitmap screenshot, long t0) {
        final var appContext = context.getApplicationContext();
        final var file = new File(appContext.getCacheDir(), nextFileName());
        final var uri = CaptureFileProvider.uriFor(appContext, file);

        // Register BEFORE sending the intent so the provider parks Google Lens until publish.
        CaptureFileProvider.markPending(file);

        if (!sendToLens(appContext, uri)) {
            CaptureFileProvider.markFailed(file);
            SetupNavigator.ensureGoogleAppReady(appContext);
            return;
        }

        final long tSent = SystemClock.elapsedRealtime();

        WORKER.execute(() -> encodeAndPublish(appContext, screenshot, file, t0, tSent));
    }

    private static void encodeAndPublish(Context appContext, Bitmap screenshot, File file,
            long t0, long tSent) {
        final var temp = new File(file.getParentFile(), file.getName() + TEMP_SUFFIX);
        Bitmap softwareBitmap = null;
        boolean ownsSoftwareBitmap = false;

        try {
            if (screenshot.getConfig() == Bitmap.Config.ARGB_8888) {
                softwareBitmap = screenshot;
            } else {
                softwareBitmap = screenshot.copy(Bitmap.Config.ARGB_8888, false);
                ownsSoftwareBitmap = true;
            }

            if (softwareBitmap != null && FastPngEncoder.encode(softwareBitmap, temp)) {
                if (!temp.renameTo(file) && !copyFile(temp, file)) {
                    throw new IOException("Could not publish " + file.getName());
                }
                CaptureFileProvider.markReady(file);
            } else {
                CaptureFileProvider.markFailed(file);
                SetupNavigator.showToast(appContext, R.string.capture_failed);
            }
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Failed to encode/publish screenshot", e);
            CaptureFileProvider.markFailed(file);
            SetupNavigator.showToast(appContext, R.string.capture_failed);
        } finally {
            if (ownsSoftwareBitmap && softwareBitmap != null) {
                softwareBitmap.recycle();
            }
            if (temp.exists() && !temp.delete()) {
                Log.w(TAG, "Could not delete temp file " + temp.getName());
            }

            final long tDone = SystemClock.elapsedRealtime();
            Log.i(TAG, "Published " + file.getName()
                    + " encode=" + (tDone - tSent) + "ms"
                    + " total=" + (tDone - t0) + "ms"
                    + " size=" + file.length() + "B");
        }

        deleteStaleCaptures(appContext);
    }

    private static boolean sendToLens(Context context, Uri uri) {
        context.grantUriPermission(GOOGLE_APP, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        final var noAnim = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle();

        final var directIntent = buildSendIntent(uri)
                .setComponent(new ComponentName(GOOGLE_APP, LENS_SHARE_ACTIVITY));

        try {
            context.startActivity(directIntent, noAnim);
            Log.i(TAG, "Sent screenshot to Lens");
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Direct Lens component failed, falling back to package intent: " + e);
        }

        final var fallbackIntent = buildSendIntent(uri)
                .setPackage(GOOGLE_APP);

        try {
            context.startActivity(fallbackIntent, noAnim);
            Log.i(TAG, "Sent screenshot to " + GOOGLE_APP);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Google app rejected screenshot: " + e);
            return false;
        }
    }

    private static Intent buildSendIntent(Uri uri) {
        final var intent = new Intent(Intent.ACTION_SEND)
                .setType(MIME_TYPE)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        intent.setClipData(ClipData.newRawUri(null, uri));
        return intent;
    }

    private static String nextFileName() {
        return FILE_PREFIX + Process.myPid() + "_" + System.nanoTime() + "." + FILE_EXTENSION;
    }

    private static void deleteStaleCaptures(Context context) {
        final var files = context.getCacheDir().listFiles();
        if (files == null) {
            return;
        }

        final long deadline = System.currentTimeMillis() - STALE_CAPTURE_MS;

        for (final var entry : files) {
            final var name = entry.getName();
            if (entry.isFile() && name.startsWith(FILE_PREFIX) && entry.lastModified() < deadline) {
                if (entry.delete()) {
                    CaptureFileProvider.forget(name);
                } else {
                    Log.w(TAG, "Could not delete stale capture " + name);
                }
            }
        }
    }

    private static boolean copyFile(File from, File to) {
        try (var in = new FileInputStream(from); var out = new FileOutputStream(to)) {
            final var buffer = new byte[32 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Failed to copy capture into place", e);
            return false;
        }
    }
}
