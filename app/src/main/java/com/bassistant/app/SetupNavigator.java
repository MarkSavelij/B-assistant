/*
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

/**
 * Checks required system settings and opens the exact settings screen when a step is missing.
 */
public final class SetupNavigator {
    private static final String TAG = SetupNavigator.class.getSimpleName();

    public static final String GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox";

    private static final String SECURE_ASSISTANT = "assistant";
    private static final String SECURE_ASSIST_SCREENSHOT_ENABLED = "assist_screenshot_enabled";

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private SetupNavigator() {}

    /** Shows a toast safely from any thread. */
    public static void showToast(Context context, int stringResId) {
        final var appContext = context.getApplicationContext();
        final Runnable task = () -> Toast.makeText(appContext, stringResId, Toast.LENGTH_LONG).show();

        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            MAIN_HANDLER.post(task);
        }
    }

    /**
     * Checks whether the Google app is installed and enabled. If not, shows an explanation and
     * opens either its App Info screen (when disabled) or the Play Store page (when missing).
     */
    public static boolean ensureGoogleAppReady(Context context) {
        try {
            final var info = context.getPackageManager().getApplicationInfo(GOOGLE_APP_PACKAGE, 0);
            if (!info.enabled) {
                Log.w(TAG, "Google app is disabled, opening app details");
                showToast(context, R.string.setup_google_app_disabled);
                openAppDetails(context, GOOGLE_APP_PACKAGE);
                return false;
            }
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Google app is not installed, opening Play Store");
            showToast(context, R.string.setup_google_app_missing);
            openPlayStore(context, GOOGLE_APP_PACKAGE);
            return false;
        }
    }

    /**
     * @return {@code true} if B-assistant is currently selected as the default digital assistant.
     */
    public static boolean isDefaultAssistant(Context context) {
        if (AssistantInteractionService.isReady()) {
            return true;
        }

        final var roleManager = context.getSystemService(RoleManager.class);
        if (roleManager != null && roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            return true;
        }

        try {
            final var current = Settings.Secure.getString(
                    context.getContentResolver(), SECURE_ASSISTANT);
            if (current != null && !current.isEmpty()) {
                final var component = ComponentName.unflattenFromString(current);
                if (component != null && context.getPackageName().equals(component.getPackageName())) {
                    return true;
                }
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Could not read default assistant setting", e);
        }

        return false;
    }

    /**
     * @return {@code true} if system "Use screenshot" is enabled for the digital assistant
     *         (defaults to {@code true} when unset).
     */
    public static boolean isAssistScreenshotEnabled(Context context) {
        try {
            return Settings.Secure.getInt(
                    context.getContentResolver(), SECURE_ASSIST_SCREENSHOT_ENABLED, 1) != 0;
        } catch (SecurityException e) {
            Log.w(TAG, "Could not read assist_screenshot_enabled", e);
            return true;
        }
    }

    /** Opens the Default Digital Assistant settings screen. */
    public static void openAssistantSettings(Context context) {
        final var intent = new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (tryStartActivity(context, intent)) {
            return;
        }

        final var fallback = new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startSettingsWithFallback(context, fallback, Settings.ACTION_SETTINGS);
    }

    /** Opens the App Info page for a given package. */
    public static void openAppDetails(Context context, String packageName) {
        final var intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        startSettingsWithFallback(context, intent, Settings.ACTION_APPLICATION_SETTINGS);
    }

    private static void openPlayStore(Context context, String packageName) {
        final var marketIntent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("market://details?id=" + packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (tryStartActivity(context, marketIntent)) {
            return;
        }

        final var webIntent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=" + packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (!tryStartActivity(context, webIntent)) {
            showToast(context, R.string.settings_open_failed);
        }
    }

    private static void startSettingsWithFallback(Context context, Intent primary,
            String fallbackAction) {
        if (tryStartActivity(context, primary)) {
            return;
        }

        final var fallback = new Intent(fallbackAction)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (!tryStartActivity(context, fallback)) {
            showToast(context, R.string.settings_open_failed);
        }
    }

    private static boolean tryStartActivity(Context context, Intent intent) {
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Failed to start settings intent " + intent.getAction(), e);
            return false;
        }
    }
}
