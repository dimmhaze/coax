package app.daze.night

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat

object AppVariant {
    var isTv = false
        private set
    var versionCode = 0L
        private set

    fun init(context: Context) {
        isTv = "tv" in context.packageName.split('.')
        versionCode = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
    }

    val updateApkPrefix get() = if (isTv) "CoaxTV-" else "Coax-"
    val addonAuthUrl get() = if (isTv) "" else BuildConfig.ADDON_AUTH_URL
}
