package com.example.data.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/**
 * Controls true system-level Android monochrome / grayscale display mode using
 * [Settings.Secure] daltonizer keys, which requires the user to grant
 * `android.permission.WRITE_SECURE_SETTINGS` via ADB:
 *
 * `adb shell pm grant <packageName> android.permission.WRITE_SECURE_SETTINGS`
 *
 * Before enabling grayscale, Still Point snapshots the user's prior color-correction
 * settings to SharedPreferences so turning grayscale off (or recovering after a process
 * restart / service stop) faithfully restores the device's original display state.
 */
object GrayscaleController {
    private const val PREFS_NAME = "stillpoint_grayscale_state"
    private const val KEY_APPLIED_BY_STILLPOINT = "applied_by_stillpoint"
    private const val KEY_PREV_ENABLED = "prev_daltonizer_enabled"
    private const val KEY_PREV_MODE = "prev_daltonizer_mode"

    // Standard Android Settings.Secure keys for Display Color Correction (Daltonizer)
    const val SETTING_DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
    const val SETTING_DALTONIZER_MODE = "accessibility_display_daltonizer"

    // AccessibilityManager.DALTONIZER_SIMULATE_MONOCHROMACY == 0
    const val DALTONIZER_SIMULATE_MONOCHROMACY = 0

    @Volatile
    private var lastAppliedState: Boolean? = null

    fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return try {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_SECURE_SETTINGS
            ) == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    fun adbGrantCommand(context: Context): String {
        return adbGrantCommandForPackage(context.packageName)
    }

    fun adbGrantCommandForPackage(packageName: String): String {
        return "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
    }

    fun isSystemGrayscaleCurrentlyOn(context: Context): Boolean {
        return try {
            val resolver = context.contentResolver
            val enabled = Settings.Secure.getInt(resolver, SETTING_DALTONIZER_ENABLED, 0)
            val mode = Settings.Secure.getInt(resolver, SETTING_DALTONIZER_MODE, -1)
            enabled == 1 && mode == DALTONIZER_SIMULATE_MONOCHROMACY
        } catch (_: Exception) {
            false
        }
    }

    fun isGrayscaleAppliedByStillpoint(context: Context): Boolean {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_APPLIED_BY_STILLPOINT, false)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Enables or disables true system grayscale via [Settings.Secure].
     * Returns `true` if the desired state is active (or successfully restored), `false` if
     * `WRITE_SECURE_SETTINGS` has not been granted or the write failed.
     */
    @Synchronized
    fun setGrayscaleEnabled(context: Context, enabled: Boolean): Boolean {
        val appContext = context.applicationContext
        if (!hasWriteSecureSettingsPermission(appContext)) {
            if (!enabled) {
                lastAppliedState = false
            }
            return false
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentlyApplied = prefs.getBoolean(KEY_APPLIED_BY_STILLPOINT, false)

        if (enabled) {
            if (currentlyApplied && lastAppliedState == true && isSystemGrayscaleCurrentlyOn(appContext)) {
                return true
            }
            return try {
                val resolver = appContext.contentResolver
                if (!currentlyApplied) {
                    val prevEnabled = Settings.Secure.getInt(resolver, SETTING_DALTONIZER_ENABLED, 0)
                    val prevMode = Settings.Secure.getInt(resolver, SETTING_DALTONIZER_MODE, -1)
                    prefs.edit {
                        putBoolean(KEY_APPLIED_BY_STILLPOINT, true)
                        putInt(KEY_PREV_ENABLED, prevEnabled)
                        putInt(KEY_PREV_MODE, prevMode)
                    }
                }
                Settings.Secure.putInt(
                    resolver,
                    SETTING_DALTONIZER_MODE,
                    DALTONIZER_SIMULATE_MONOCHROMACY
                )
                Settings.Secure.putInt(resolver, SETTING_DALTONIZER_ENABLED, 1)
                lastAppliedState = true
                true
            } catch (_: SecurityException) {
                false
            } catch (_: Exception) {
                false
            }
        } else {
            if (!currentlyApplied) {
                lastAppliedState = false
                return true
            }
            return try {
                val resolver = appContext.contentResolver
                val prevEnabled = prefs.getInt(KEY_PREV_ENABLED, 0)
                val prevMode = prefs.getInt(KEY_PREV_MODE, -1)
                Settings.Secure.putInt(resolver, SETTING_DALTONIZER_ENABLED, prevEnabled)
                if (prevMode >= 0) {
                    Settings.Secure.putInt(resolver, SETTING_DALTONIZER_MODE, prevMode)
                }
                prefs.edit {
                    putBoolean(KEY_APPLIED_BY_STILLPOINT, false)
                }
                lastAppliedState = false
                true
            } catch (_: SecurityException) {
                false
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Restores the device's original display color settings if Still Point previously
     * turned grayscale on. Safe to call even when permission is not granted.
     */
    fun restoreIfAppliedByStillpoint(context: Context) {
        if (isGrayscaleAppliedByStillpoint(context) || lastAppliedState == true) {
            setGrayscaleEnabled(context, false)
        }
    }
}
