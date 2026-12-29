/*
 * SPDX-FileCopyrightText: 2025 Andrew Gunnerson
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.util.Log;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.HashMap;
import java.util.Map;

/**
 * Minimal zero-dependency read-only {@link ContentProvider} that exposes captured screenshots to
 * the Google app and parks reads until the atomic file publish completes.
 */
public final class CaptureFileProvider extends ContentProvider {
    private static final String TAG = CaptureFileProvider.class.getSimpleName();
    private static final String AUTHORITY_SUFFIX = ".fileprovider";
    private static final long READ_TIMEOUT_MS = 5000L;

    private static final String[] DEFAULT_PROJECTION = {
            OpenableColumns.DISPLAY_NAME,
            OpenableColumns.SIZE
    };

    private enum State { PENDING, READY, FAILED }

    private static final Object LOCK = new Object();
    private static final Map<String, State> STATES = new HashMap<>();

    /** Marks {@code file} as pending. Must be called before the intent carrying its URI is sent. */
    public static void markPending(File file) {
        synchronized (LOCK) {
            STATES.put(file.getName(), State.PENDING);
        }
    }

    /** Publishes {@code file}, releasing any reader parked on it. */
    public static void markReady(File file) {
        synchronized (LOCK) {
            STATES.put(file.getName(), State.READY);
            LOCK.notifyAll();
        }
    }

    /** Records that {@code file} failed so any parked reader fails immediately. */
    public static void markFailed(File file) {
        synchronized (LOCK) {
            STATES.put(file.getName(), State.FAILED);
            LOCK.notifyAll();
        }
    }

    /** Removes tracking state for a deleted stale file. */
    public static void forget(String fileName) {
        synchronized (LOCK) {
            STATES.remove(fileName);
        }
    }

    /** Returns the content URI for {@code file}. */
    public static Uri uriFor(Context context, File file) {
        final var authority = context.getPackageName() + AUTHORITY_SUFFIX;
        return new Uri.Builder()
                .scheme("content")
                .authority(authority)
                .appendPath(file.getName())
                .build();
    }

    private static boolean awaitCapture(File file) {
        final var name = file.getName();

        synchronized (LOCK) {
            final var deadline = SystemClock.uptimeMillis() + READ_TIMEOUT_MS;

            while (true) {
                final var state = STATES.get(name);

                if (state == State.READY) {
                    return true;
                }

                if (state == State.FAILED) {
                    Log.w(TAG, "Capture failed for " + name);
                    return false;
                }

                if (state == null) {
                    if (file.exists() && file.length() > 0) {
                        return true;
                    }
                    Log.w(TAG, "No pending capture registered for " + name);
                    return false;
                }

                final var remaining = deadline - SystemClock.uptimeMillis();
                if (remaining <= 0) {
                    Log.w(TAG, "Timed out waiting for " + name);
                    return false;
                }

                try {
                    LOCK.wait(remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
            String sortOrder) {
        final var file = resolve(uri);
        if (file == null || !awaitCapture(file) || !file.exists()) {
            return null;
        }

        final var requested = (projection != null && projection.length > 0)
                ? projection : DEFAULT_PROJECTION;

        final var columns = new String[requested.length];
        final var values = new Object[requested.length];
        int count = 0;

        for (final var col : requested) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) {
                columns[count] = OpenableColumns.DISPLAY_NAME;
                values[count] = file.getName();
                count++;
            } else if (OpenableColumns.SIZE.equals(col)) {
                columns[count] = OpenableColumns.SIZE;
                values[count] = file.length();
                count++;
            }
        }

        final var finalColumns = new String[count];
        final var finalValues = new Object[count];
        System.arraycopy(columns, 0, finalColumns, 0, count);
        System.arraycopy(values, 0, finalValues, 0, count);

        final var cursor = new MatrixCursor(finalColumns, 1);
        cursor.addRow(finalValues);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "image/png";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        final var file = resolve(uri);

        if (file == null || mode == null || !mode.startsWith("r") || mode.contains("w")) {
            throw new FileNotFoundException("Unsupported mode: " + mode);
        }

        if (!awaitCapture(file) || !file.exists()) {
            throw new FileNotFoundException("Screenshot is not available: " + file.getName());
        }

        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private File resolve(Uri uri) {
        final var path = uri.getLastPathSegment();
        if (path == null || path.contains("/") || path.contains("\\") || path.equals("..")) {
            return null;
        }

        final var context = getContext();
        if (context == null) {
            return null;
        }

        return new File(context.getCacheDir(), path);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only provider");
    }
}
