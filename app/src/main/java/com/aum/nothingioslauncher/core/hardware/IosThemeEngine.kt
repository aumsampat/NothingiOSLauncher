package com.aum.nothingioslauncher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.provider.Settings
import android.widget.ImageView
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object IosThemeEngine {

    private const val PREFS = "ios27_system_prefs"

    enum class IconAppearance(val label: String) {
        DEFAULT("Light"),
        DARK("Dark"),
        CLEAR_GLASS("Clear Glass"),
        TINTED("Tinted")
    }

    enum class FocusMode(val label: String, val icon: String, val dnd: Boolean) {
        OFF("Off", "", false),
        DO_NOT_DISTURB("Do Not Disturb", "🌙", true),
        WORK("Work", "💼", false),
        SLEEP("Sleep", "🛏️", true),
        PERSONAL("Personal", "🧘", false)
    }

    enum class ActionButtonMode(val label: String) {
        CAMERA("Open iOS Camera"),
        FLASHLIGHT("Toggle Flashlight"),
        STANDBY("Launch StandBy"),
        FOCUS("Cycle Focus Mode"),
        AMBIENT("Toggle Ambient Sound"),
        LOCK_SCREEN("Open Lock Screen")
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Liquid Glass Slider (iOS 27: 0.0 ultra-clear .. 1.0 frosted/tinted) ---
    fun getGlassLevel(ctx: Context): Float = prefs(ctx).getFloat("glass_level", 0.55f).coerceIn(0.15f, 1.0f)
    fun setGlassLevel(ctx: Context, level: Float) {
        prefs(ctx).edit().putFloat("glass_level", level.coerceIn(0.15f, 1.0f)).apply()
    }

    // --- Icon Appearance (Light / Dark / Clear Glass / Tinted) ---
    fun getIconAppearance(ctx: Context): IconAppearance {
        val ord = prefs(ctx).getInt("icon_appearance", 0)
        return IconAppearance.values().getOrElse(ord) { IconAppearance.DEFAULT }
    }
    fun setIconAppearance(ctx: Context, app: IconAppearance) {
        prefs(ctx).edit().putInt("icon_appearance", app.ordinal).apply()
    }

    fun getTintColor(ctx: Context): Int = prefs(ctx).getInt("icon_tint_color", Color.parseColor("#0A84FF"))
    fun setTintColor(ctx: Context, color: Int) {
        prefs(ctx).edit().putInt("icon_tint_color", color).apply()
    }

    fun applyIconAppearance(ctx: Context, imageView: ImageView) {
        val mode = getIconAppearance(ctx)
        val glass = getGlassLevel(ctx)
        when (mode) {
            IconAppearance.DEFAULT -> {
                imageView.colorFilter = null
                imageView.alpha = 1.0f
            }
            IconAppearance.DARK -> {
                val cm = ColorMatrix(floatArrayOf(
                    0.82f, 0f, 0f, 0f, -14f,
                    0f, 0.82f, 0f, 0f, -14f,
                    0f, 0f, 0.82f, 0f, -14f,
                    0f, 0f, 0f, 1f, 0f
                ))
                imageView.colorFilter = ColorMatrixColorFilter(cm)
                imageView.alpha = 0.96f
            }
            IconAppearance.CLEAR_GLASS -> {
                val desat = ColorMatrix().apply { setSaturation(0.18f) }
                val bright = ColorMatrix(floatArrayOf(
                    1.15f, 0f, 0f, 0f, 22f,
                    0f, 1.15f, 0f, 0f, 22f,
                    0f, 0f, 1.22f, 0f, 28f,
                    0f, 0f, 0f, 1f, 0f
                ))
                desat.postConcat(bright)
                imageView.colorFilter = ColorMatrixColorFilter(desat)
                imageView.alpha = (0.62f + glass * 0.30f).coerceIn(0.62f, 0.95f)
            }
            IconAppearance.TINTED -> {
                val tint = getTintColor(ctx)
                imageView.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_ATOP)
                imageView.alpha = (0.78f + glass * 0.22f).coerceIn(0.78f, 1.0f)
            }
        }
    }

    // --- Focus Modes (Real Android DND Policy Integration) ---
    fun getFocusMode(ctx: Context): FocusMode {
        val ord = prefs(ctx).getInt("focus_mode", 0)
        return FocusMode.values().getOrElse(ord) { FocusMode.OFF }
    }

    fun setFocusMode(ctx: Context, mode: FocusMode) {
        prefs(ctx).edit().putInt("focus_mode", mode.ordinal).apply()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.isNotificationPolicyAccessGranted) {
            try {
                val filter = if (mode.dnd) {
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY
                } else {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                }
                nm.setInterruptionFilter(filter)
            } catch (_: Exception) {
            }
        } else if (mode.dnd) {
            Toast.makeText(ctx, "Grant Do Not Disturb access for full Focus silencing", Toast.LENGTH_SHORT).show()
            try {
                val i = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            } catch (_: Exception) {
            }
        }
    }

    // --- Action Button Assignment ---
    fun getActionButtonMode(ctx: Context): ActionButtonMode {
        val ord = prefs(ctx).getInt("action_btn_mode", 0)
        return ActionButtonMode.values().getOrElse(ord) { ActionButtonMode.CAMERA }
    }
    fun setActionButtonMode(ctx: Context, mode: ActionButtonMode) {
        prefs(ctx).edit().putInt("action_btn_mode", mode.ordinal).apply()
    }

    // --- iOS 26.2 Lock Screen Camera Toggle ---
    fun isLockCameraEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("lock_cam_enabled", true)

    fun isLargeIconsEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("large_icons_enabled", false)
    fun setLargeIconsEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("large_icons_enabled", enabled).apply()
    }

    fun isBackTapEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("back_tap_enabled", true)
    fun setBackTapEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("back_tap_enabled", enabled).apply()
    }
    fun setLockCameraEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("lock_cam_enabled", enabled).apply()
    }

    // --- App Lock & Hidden Apps (Biometric / Device Credential) ---
    fun getLockedApps(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("locked_apps", emptySet())?.toSet() ?: emptySet()

    fun isAppLocked(ctx: Context, pkg: String): Boolean = getLockedApps(ctx).contains(pkg)

    fun toggleAppLocked(ctx: Context, pkg: String): Boolean {
        val cur = getLockedApps(ctx).toMutableSet()
        val nowLocked = if (cur.contains(pkg)) { cur.remove(pkg); false } else { cur.add(pkg); true }
        prefs(ctx).edit().putStringSet("locked_apps", cur).apply()
        return nowLocked
    }

    fun getHiddenApps(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("hidden_apps", emptySet())?.toSet() ?: emptySet()

    fun isAppHidden(ctx: Context, pkg: String): Boolean = getHiddenApps(ctx).contains(pkg)

    fun toggleAppHidden(ctx: Context, pkg: String): Boolean {
        val cur = getHiddenApps(ctx).toMutableSet()
        val nowHidden = if (cur.contains(pkg)) { cur.remove(pkg); false } else { cur.add(pkg); true }
        prefs(ctx).edit().putStringSet("hidden_apps", cur).apply()
        return nowHidden
    }

    fun authenticateBiometric(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit
    ) {
        val bm = BiometricManager.from(activity)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (bm.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    Toast.makeText(activity, errString, Toast.LENGTH_SHORT).show()
                }
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}
