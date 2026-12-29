/*
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.voice.VoiceInteractionSession;
import android.util.Log;

/**
 * Receives the system-captured screenshot directly from Android in
 * {@link #onHandleScreenshot(Bitmap)} and hands it immediately to Google Lens via
 * {@link LensLauncher}.
 */
public final class AssistantSession extends VoiceInteractionSession {
    private static final String TAG = AssistantSession.class.getSimpleName();

    private static final long SCREENSHOT_WAIT_TIMEOUT_MS = 1500L;
    private static final long NULL_SCREENSHOT_GRACE_MS = 150L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long sessionStartMs;
    private boolean showing;
    private boolean handledForCurrentSession;

    private final Runnable hideRunnable = this::hide;
    private final Runnable nullScreenshotRunnable = this::handleMissingScreenshot;

    public AssistantSession(Context context) {
        super(context);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // Zero UI window overhead: Lens opens directly with no overlay blocking its first frame.
        setUiEnabled(false);
    }

    @Override
    public void onShow(Bundle args, int showFlags) {
        super.onShow(args, showFlags);

        showing = true;
        mainHandler.removeCallbacks(hideRunnable);
        mainHandler.removeCallbacks(nullScreenshotRunnable);

        // Android can occasionally deliver a valid onHandleScreenshot() slightly before onShow()
        // on a reused session instance. If it was already handled, just close cleanly.
        if (handledForCurrentSession) {
            hide();
            return;
        }

        sessionStartMs = SystemClock.elapsedRealtime();

        if (!SetupNavigator.ensureGoogleAppReady(getContext())) {
            hide();
            return;
        }

        if (!SetupNavigator.isAssistScreenshotEnabled(getContext())) {
            SetupNavigator.showToast(getContext(), R.string.setup_assist_screenshot_required);
            SetupNavigator.openAssistantSettings(getContext());
            hide();
            return;
        }

        mainHandler.postDelayed(hideRunnable, SCREENSHOT_WAIT_TIMEOUT_MS);
    }

    @Override
    public void onHandleScreenshot(Bitmap screenshot) {
        super.onHandleScreenshot(screenshot);

        if (handledForCurrentSession) {
            return;
        }

        if (screenshot == null) {
            // VoiceInteractionSessionConnection can deliver a stale null callback from a cancelled
            // prior request right before onShow(); ignore it until the session is actually showing.
            if (!showing) {
                Log.d(TAG, "Ignoring null screenshot received while session is hidden");
                return;
            }

            mainHandler.removeCallbacks(nullScreenshotRunnable);
            mainHandler.postDelayed(nullScreenshotRunnable, NULL_SCREENSHOT_GRACE_MS);
            return;
        }

        handledForCurrentSession = true;
        mainHandler.removeCallbacks(hideRunnable);
        mainHandler.removeCallbacks(nullScreenshotRunnable);

        final long now = SystemClock.elapsedRealtime();
        final long t0 = sessionStartMs > 0 ? sessionStartMs : now;
        final long arrivalMs = now - t0;

        Log.i(TAG, "Received system screenshot "
                + screenshot.getWidth() + "x" + screenshot.getHeight()
                + " config=" + screenshot.getConfig()
                + " in " + arrivalMs + "ms");

        if (!SetupNavigator.ensureGoogleAppReady(getContext())) {
            if (showing) {
                hide();
            }
            return;
        }

        LensLauncher.launchWithBitmap(getContext().getApplicationContext(), screenshot, t0);
        if (showing) {
            hide();
        }
    }

    private void handleMissingScreenshot() {
        if (handledForCurrentSession || !showing) {
            return;
        }
        handledForCurrentSession = true;
        mainHandler.removeCallbacks(hideRunnable);

        Log.w(TAG, "System returned null screenshot");
        if (!SetupNavigator.isAssistScreenshotEnabled(getContext())) {
            SetupNavigator.showToast(getContext(), R.string.setup_assist_screenshot_required);
            SetupNavigator.openAssistantSettings(getContext());
        } else {
            SetupNavigator.showToast(getContext(), R.string.capture_secure_window);
        }
        hide();
    }

    @Override
    public void onHide() {
        mainHandler.removeCallbacks(hideRunnable);
        mainHandler.removeCallbacks(nullScreenshotRunnable);
        showing = false;
        handledForCurrentSession = false;
        sessionStartMs = 0L;
        super.onHide();
    }
}
