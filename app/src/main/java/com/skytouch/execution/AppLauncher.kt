package com.skytouch.execution

import android.content.Context
import android.content.Intent
import android.net.Uri

class AppLauncher(private val context: Context) {
    fun isInstalled(packageName: String): Boolean =
        runCatching { context.packageManager.getApplicationInfo(packageName, 0); true }.getOrDefault(false)

    fun isLaunchable(query: String): Boolean {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0).any { info ->
            info.loadLabel(pm).toString().contains(query, true)
        }
    }

    fun openStoreListing(appName: String, packageName: String? = null): Boolean {
        val safePackage = packageName?.takeIf { it.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) }
        val marketUri = if (safePackage != null) Uri.parse("market://details?id=" + safePackage)
            else Uri.parse("market://search?q=" + Uri.encode(appName))
        val webUri = if (safePackage != null) Uri.parse("https://play.google.com/store/apps/details?id=" + safePackage)
            else Uri.parse("https://play.google.com/store/search?q=" + Uri.encode(appName) + "&c=apps")
        return runCatching {
            val marketIntent = Intent(Intent.ACTION_VIEW, marketUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (marketIntent.resolveActivity(context.packageManager) != null) context.startActivity(marketIntent)
            else context.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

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
