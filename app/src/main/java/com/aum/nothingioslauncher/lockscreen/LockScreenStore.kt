package com.aum.nothingioslauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LockScreenProfile(
    val id: String,
    val name: String,
    val wallpaperType: String,   // "preset", "file", "gradient", "emoji", "shuffle"
    val wallpaperValue: String,
    val clockFontIdx: Int,       // 0=Bold, 1=Regular, 2=Light, 3=Serif, 4=Condensed, 5=Mono
    val clockSizeSp: Int,        // 68..112 (iOS 26/27 Adaptive Time)
    val clockColorHex: String,
    val clockGlassMode: Boolean, // Frosted translucent Liquid Glass numerals
    val depthEffect: Boolean,    // Spatial 3D + depth scrim layering
    val linkedFocusOrdinal: Int, // 0=Off, 1=Personal, 2=Work, 3=Sleep, 4=DND
    val widget1: String,         // "battery", "storage", "steps", "focus", "calendar"
    val widget2: String,
    val bottomLeftAction: String,  // "torch", "camera", "standby", "wallpapers", "focus"
    val bottomRightAction: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("wallpaperType", wallpaperType)
        put("wallpaperValue", wallpaperValue)
        put("clockFontIdx", clockFontIdx)
        put("clockSizeSp", clockSizeSp)
        put("clockColorHex", clockColorHex)
        put("clockGlassMode", clockGlassMode)
        put("depthEffect", depthEffect)
        put("linkedFocusOrdinal", linkedFocusOrdinal)
        put("widget1", widget1)
        put("widget2", widget2)
        put("bottomLeftAction", bottomLeftAction)
        put("bottomRightAction", bottomRightAction)
    }

    companion object {
        fun fromJson(o: JSONObject): LockScreenProfile = LockScreenProfile(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name", "Liquid Glass"),
            wallpaperType = o.optString("wallpaperType", "preset"),
            wallpaperValue = o.optString("wallpaperValue", "liquid_glass"),
            clockFontIdx = o.optInt("clockFontIdx", 0),
            clockSizeSp = o.optInt("clockSizeSp", 86),
            clockColorHex = o.optString("clockColorHex", "#FFFFFF"),
            clockGlassMode = o.optBoolean("clockGlassMode", true),
            depthEffect = o.optBoolean("depthEffect", true),
            linkedFocusOrdinal = o.optInt("linkedFocusOrdinal", 0),
            widget1 = o.optString("widget1", "battery"),
            widget2 = o.optString("widget2", "storage"),
            bottomLeftAction = o.optString("bottomLeftAction", "torch"),
            bottomRightAction = o.optString("bottomRightAction", "camera")
        )
    }
}

object LockScreenStore {

    private const val PREF_NAME = "ios_lockscreen_profiles_v6"

    private fun defaultProfiles(): List<LockScreenProfile> = listOf(
        LockScreenProfile(
            id = "default_liquid",
            name = "Liquid Glass",
            wallpaperType = "preset",
            wallpaperValue = "liquid_glass",
            clockFontIdx = 0,
            clockSizeSp = 88,
            clockColorHex = "#FFFFFF",
            clockGlassMode = true,
            depthEffect = true,
            linkedFocusOrdinal = 0,
            widget1 = "battery",
            widget2 = "steps",
            bottomLeftAction = "torch",
            bottomRightAction = "camera"
        ),
        LockScreenProfile(
            id = "default_titanium",
            name = "Titanium Work",
            wallpaperType = "preset",
            wallpaperValue = "titanium_gold",
            clockFontIdx = 3,
            clockSizeSp = 82,
            clockColorHex = "#FFE6B8",
            clockGlassMode = false,
            depthEffect = true,
            linkedFocusOrdinal = 2,
            widget1 = "calendar",
            widget2 = "storage",
            bottomLeftAction = "torch",
            bottomRightAction = "camera"
        ),
        LockScreenProfile(
            id = "default_astronomy",
            name = "Astronomy Sleep",
            wallpaperType = "preset",
            wallpaperValue = "astronomy_earth",
            clockFontIdx = 2,
            clockSizeSp = 92,
            clockColorHex = "#A8D8FF",
            clockGlassMode = true,
            depthEffect = true,
            linkedFocusOrdinal = 3,
            widget1 = "battery",
            widget2 = "focus",
            bottomLeftAction = "standby",
            bottomRightAction = "camera"
        )
    )

    fun getProfiles(ctx: Context): MutableList<LockScreenProfile> {
        val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("profiles_json", null)
        if (raw.isNullOrBlank()) {
            val defs = defaultProfiles().toMutableList()
            saveProfiles(ctx, defs)
            return defs
        }
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<LockScreenProfile>()
            for (i in 0 until arr.length()) {
                list.add(LockScreenProfile.fromJson(arr.getJSONObject(i)))
            }
            if (list.isEmpty()) defaultProfiles().toMutableList() else list
        } catch (_: Exception) {
            defaultProfiles().toMutableList()
        }
    }

    fun saveProfiles(ctx: Context, profiles: List<LockScreenProfile>) {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("profiles_json", arr.toString()).apply()
    }

    fun getActiveProfileId(ctx: Context): String {
        val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString("active_id", "default_liquid") ?: "default_liquid"
    }

    fun setActiveProfileId(ctx: Context, id: String) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("active_id", id).apply()
    }

    fun getActiveProfile(ctx: Context): LockScreenProfile {
        val list = getProfiles(ctx)
        val activeId = getActiveProfileId(ctx)
        return list.find { it.id == activeId } ?: list.first()
    }

    fun upsertProfile(ctx: Context, profile: LockScreenProfile) {
        val list = getProfiles(ctx)
        val idx = list.indexOfFirst { it.id == profile.id }
        if (idx >= 0) list[idx] = profile else list.add(profile)
        saveProfiles(ctx, list)
    }

    fun createNewProfile(ctx: Context): LockScreenProfile {
        val list = getProfiles(ctx)
        val preset = WallpaperEngine.PRESETS[list.size % WallpaperEngine.PRESETS.size]
        val created = LockScreenProfile(
            id = UUID.randomUUID().toString(),
            name = "${preset.title} ${list.size + 1}",
            wallpaperType = "preset",
            wallpaperValue = preset.id,
            clockFontIdx = list.size % 6,
            clockSizeSp = 86,
            clockColorHex = "#FFFFFF",
            clockGlassMode = true,
            depthEffect = true,
            linkedFocusOrdinal = 0,
            widget1 = "battery",
            widget2 = "storage",
            bottomLeftAction = "torch",
            bottomRightAction = "camera"
        )
        list.add(created)
        saveProfiles(ctx, list)
        setActiveProfileId(ctx, created.id)
        return created
    }

    fun deleteProfile(ctx: Context, id: String) {
        val list = getProfiles(ctx)
        if (list.size <= 1) return
        list.removeAll { it.id == id }
        saveProfiles(ctx, list)
        if (getActiveProfileId(ctx) == id) {
            setActiveProfileId(ctx, list.first().id)
        }
    }
}
