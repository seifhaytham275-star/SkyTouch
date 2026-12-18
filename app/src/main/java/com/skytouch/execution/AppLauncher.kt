package com.skytouch.execution

import android.content.Context
import android.content.Intent

class AppLauncher(private val context: Context) {
    fun launch(query: String): Boolean {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = pm.queryIntentActivities(intent, 0)
        val match = matches.firstOrNull { info ->
            val label = info.loadLabel(pm).toString()
            label.equals(query, true) ||
                info.activityInfo.packageName.equals(query, true) ||
                label.contains(query, true)
        } ?: return false
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(match.activityInfo.packageName, match.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(launch); true }.getOrDefault(false)
    }
}
