package com.base

import android.content.Context
import android.os.Build

class AndroidAppVersionProvider(private val context: Context) : AppVersionProvider {
  override fun currentVersionCode(): Int {
    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      packageInfo.longVersionCode.toInt()
    } else {
      @Suppress("DEPRECATION") packageInfo.versionCode
    }
  }
}
