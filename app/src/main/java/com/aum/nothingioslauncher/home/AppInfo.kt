package com.aum.nothingioslauncher

import android.graphics.drawable.Drawable

data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable,
    val categoryName: String
)

data class AppCategoryFolder(
    val name: String,
    val apps: List<AppInfo>
)
