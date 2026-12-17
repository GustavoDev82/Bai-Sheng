package com.grx.exclusive.data

import android.content.Context
import android.content.SharedPreferences
import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.domain.DisplaySnapshot

class ProfileRepository(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(
            "bai_sheng_profiles",
            Context.MODE_PRIVATE
        )
    )

    fun saveProfiles(low: DisplayProfile, high: DisplayProfile) {
        prefs.edit()
            .putInt("low_width", low.width).putInt("low_height", low.height)
            .putInt("low_dpi", low.densityDpi ?: -1)
            .putInt("high_width", high.width).putInt("high_height", high.height)
            .putInt("high_dpi", high.densityDpi ?: -1)
            .apply()
    }

    fun saveLowProfile(profile: DisplayProfile) {
        prefs.edit().putInt("low_width", profile.width).putInt("low_height", profile.height)
            .putInt("low_dpi", profile.densityDpi ?: -1).apply()
    }

    fun saveHighProfile(profile: DisplayProfile) {
        prefs.edit().putInt("high_width", profile.width).putInt("high_height", profile.height)
            .putInt("high_dpi", profile.densityDpi ?: -1).apply()
    }

    fun lowProfile(): DisplayProfile = DisplayProfile(
        prefs.getInt("low_width", 720),
        prefs.getInt("low_height", 1600),
        prefs.getInt("low_dpi", -1).takeIf { it > 0 }
    )

    fun highProfile(): DisplayProfile = DisplayProfile(
        prefs.getInt("high_width", 1080),
        prefs.getInt("high_height", 2400),
        prefs.getInt("high_dpi", -1).takeIf { it > 0 }
    )

    fun saveOriginal(snapshot: DisplaySnapshot) {
        prefs.edit()
            .putString("original_physical_size", snapshot.physicalSize)
            .putString("original_override_size", snapshot.overrideSize)
            .putInt("original_physical_density", snapshot.physicalDensity)
            .putInt("original_override_density", snapshot.overrideDensity ?: -1)
            .putBoolean("original_captured", true)
            .apply()
    }

    fun originalSnapshot(): DisplaySnapshot? {
        if (!prefs.getBoolean("original_captured", false)) return null
        val physicalSize = prefs.getString("original_physical_size", null) ?: return null
        val physicalDensity = prefs.getInt("original_physical_density", -1)
        if (physicalDensity <= 0) return null
        return DisplaySnapshot(
            physicalSize = physicalSize,
            overrideSize = prefs.getString("original_override_size", null),
            physicalDensity = physicalDensity,
            overrideDensity = prefs.getInt("original_override_density", -1).takeIf { it > 0 }
        )
    }


    fun setBubbleEnabled(enabled: Boolean) { prefs.edit().putBoolean("bubble_enabled", enabled).apply() }
    fun isBubbleEnabled(): Boolean = prefs.getBoolean("bubble_enabled", false)

    fun clearOriginal() {
        prefs.edit()
            .remove("original_physical_size")
            .remove("original_override_size")
            .remove("original_physical_density")
            .remove("original_override_density")
            .putBoolean("original_captured", false)
            .apply()
    }
}
