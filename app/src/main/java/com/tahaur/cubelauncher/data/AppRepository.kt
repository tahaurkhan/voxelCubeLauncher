package com.tahaur.cubelauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log

data class InstalledApp(
    val label: String,
    val packageName: String,
    val componentName: ComponentName,
    val userHandle: UserHandle,
    val icon: Drawable
)

/**
 * Queries across all [UserManager.getUserProfiles], observes package changes,
 * and launches installed applications using [LauncherApps].
 */
class AppRepository(private val context: Context) {

    private val launcherApps =
        context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager =
        context.getSystemService(Context.USER_SERVICE) as UserManager
    private val primaryUserHandle = Process.myUserHandle()
    private val selfPackage = context.packageName
    private var activeCallback: LauncherApps.Callback? = null

    fun loadInstalledApps(): List<InstalledApp> {
        val density = context.resources.displayMetrics.densityDpi
        return userManager.userProfiles
            .flatMap { profile ->
                launcherApps.getActivityList(null, profile).map { info ->
                    InstalledApp(
                        label = info.label?.toString().orEmpty().ifBlank {
                            info.applicationInfo.packageName
                        },
                        packageName = info.applicationInfo.packageName,
                        componentName = info.componentName,
                        userHandle = profile,
                        icon = info.getBadgedIcon(density)
                    )
                }
            }
            .filter { it.packageName != selfPackage }
            .distinctBy { it.componentName }
            .sortedBy { it.label.lowercase() }
    }

    fun registerPackageCallback(
        onPackagesChanged: () -> Unit,
        onPackageRemoved: (String) -> Unit
    ) {
        unregisterPackageCallback()
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                Log.i(TAG, "Package removed: $packageName")
                onPackageRemoved(packageName)
                onPackagesChanged()
            }

            override fun onPackageAdded(packageName: String, user: UserHandle) {
                Log.i(TAG, "Package added: $packageName")
                onPackagesChanged()
            }

            override fun onPackageChanged(packageName: String, user: UserHandle) {
                Log.i(TAG, "Package changed: $packageName")
                onPackagesChanged()
            }

            override fun onPackagesAvailable(
                packageNames: Array<out String>,
                user: UserHandle,
                replacing: Boolean
            ) {
                onPackagesChanged()
            }

            override fun onPackagesUnavailable(
                packageNames: Array<out String>,
                user: UserHandle,
                replacing: Boolean
            ) {
                if (!replacing) {
                    packageNames.forEach(onPackageRemoved)
                }
                onPackagesChanged()
            }
        }
        activeCallback = callback
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
    }

    fun unregisterPackageCallback() {
        activeCallback?.let { cb ->
            launcherApps.unregisterCallback(cb)
        }
        activeCallback = null
    }

    fun findFirstInstalled(candidatePackages: List<String>): String? {
        for (packageName in candidatePackages) {
            if (launcherApps.getActivityList(packageName, primaryUserHandle).isNotEmpty()) {
                return packageName
            }
        }
        return null
    }

    fun launchPackage(packageName: String, userHandle: UserHandle = primaryUserHandle): Boolean {
        val profilesToTry = listOf(userHandle) + userManager.userProfiles.filter { it != userHandle }
        for (profile in profilesToTry) {
            val target = launcherApps.getActivityList(packageName, profile).firstOrNull()
            if (target != null) {
                return try {
                    launcherApps.startMainActivity(target.componentName, profile, null, null)
                    Log.i(TAG, "Launched ${target.componentName.flattenToShortString()}")
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to launch $packageName", e)
                    false
                }
            }
        }
        return false
    }

    private companion object {
        const val TAG = "AppRepository"
    }
}
