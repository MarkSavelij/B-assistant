/*
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;

/**
 * Entry point for the launcher icon (and fallback {@code ACTION_ASSIST}). Guides the user to any
 * missing setting or triggers the active {@link AssistantInteractionService} session directly.
 */
public final class LaunchActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AssistantInteractionService.isReady()) {
            SetupNavigator.showToast(this, R.string.setup_assistant_required);
            SetupNavigator.openAssistantSettings(this);
            finishWithoutAnimation();
            return;
        }

        if (!SetupNavigator.ensureGoogleAppReady(this)) {
            finishWithoutAnimation();
            return;
        }

        if (!SetupNavigator.isAssistScreenshotEnabled(this)) {
            SetupNavigator.showToast(this, R.string.setup_assist_screenshot_required);
            SetupNavigator.openAssistantSettings(this);
            finishWithoutAnimation();
            return;
        }

        if (!AssistantInteractionService.triggerAssist()) {
            SetupNavigator.showToast(this, R.string.setup_assistant_required);
            SetupNavigator.openAssistantSettings(this);
        }

        finishWithoutAnimation();
    }

    @SuppressWarnings("deprecation")
    private void finishWithoutAnimation() {
        finish();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
        } else {
            overridePendingTransition(0, 0);
        }
    }
}
