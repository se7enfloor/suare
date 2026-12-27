package com.suare.launcher.system

import com.suare.launcher.data.say
import com.suare.launcher.data.Lang
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.suare.launcher.MainActivity
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

object Sys {
    fun isWeakDevice(c: Context): Boolean {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.isLowRamDevice || memory(c).second < 1_600L shl 20
    }

    /** (kullanılan, toplam) bayt */
    fun memory(c: Context): Pair<Long, Long> {
        val info = ActivityManager.MemoryInfo()
        (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return (info.totalMem - info.availMem) to info.totalMem
    }

    fun freeStorage(): Long = StatFs(Environment.getDataDirectory().path).availableBytes

    fun gb(bytes: Long) = String.format(Lang.locale, "%.1f GB", bytes / 1073741824.0)

    fun online(c: Context): Boolean {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun localAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.name.startsWith("tun") && !it.name.startsWith("rmnet") }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    /** Sırayla dener; kutu üreticileri bazı ayar ekranlarını kaldırıyor. */
    fun open(c: Context, vararg intents: Intent): Boolean {
        for (i in intents) {
            try {
                c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        Toast.makeText(c, say("Bu kutuda böyle bir ekran yok", "This box doesn't have that screen"), Toast.LENGTH_SHORT).show()
        return false
    }

    private val all get() = Intent(Settings.ACTION_SETTINGS)
    fun settings(c: Context) = open(c, all)
    fun network(c: Context) = open(c, Intent(Settings.ACTION_WIFI_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS), all)
    fun bluetooth(c: Context) = open(c, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), all)
    fun display(c: Context) = open(c, Intent(Settings.ACTION_DISPLAY_SETTINGS), all)
    fun dream(c: Context) = open(c, Intent(Settings.ACTION_DREAM_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS), all)
    fun accessibility(c: Context) = open(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), all)
    fun notificationAccess(c: Context) = open(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), all)
    fun homeSettings(c: Context) = open(c, Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), all)
    fun appInfo(c: Context, pkg: String) = open(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    fun uninstall(c: Context, pkg: String) = open(c, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))

    fun install(c: Context, apk: File) = open(
        c,
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(c, "${c.packageName}.files", apk), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )

    fun defaultHome(c: Context): String? = c.packageManager
        .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName

    fun isDefaultHome(c: Context) = defaultHome(c) == c.packageName

    fun homeServiceEnabled(c: Context) =
        Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }

    fun homeIntent(c: Context): Intent = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
