/*
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.os.Bundle;
import android.service.voice.VoiceInteractionService;
import android.service.voice.VoiceInteractionSession;
import android.util.Log;

/**
 * Active system digital assistant service. When selected as the default digital assistant, Android
 * binds this service and routes assistant gestures directly to {@link AssistantSession}.
 */
public final class AssistantInteractionService extends VoiceInteractionService {
    private static final String TAG = AssistantInteractionService.class.getSimpleName();

    private static volatile AssistantInteractionService instance;

    public static boolean isReady() {
        return instance != null;
    }

    /**
     * Triggers an assistant session with screenshot capture (used when launched from the app icon).
     *
     * @return {@code true} if the service is active and the session request was dispatched.
     */
    public static boolean triggerAssist() {
        final var service = instance;
        if (service == null) {
            return false;
        }
        try {
            service.showSession(new Bundle(),
                    VoiceInteractionSession.SHOW_WITH_ASSIST
                            | VoiceInteractionSession.SHOW_WITH_SCREENSHOT);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to request assistant session", e);
            return false;
        }
    }

    @Override
    public void onReady() {
        super.onReady();
        instance = this;
        Log.i(TAG, "VoiceInteractionService ready");
    }

    @Override
    public void onShutdown() {
        instance = null;
        Log.i(TAG, "VoiceInteractionService shutdown");
        super.onShutdown();
    }
}
