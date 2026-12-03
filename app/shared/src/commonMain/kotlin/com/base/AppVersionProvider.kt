package com.base

interface AppVersionProvider {
  fun currentVersionCode(): Int
}

class FakeAppVersionProvider(private val versionCode: Int = 1) : AppVersionProvider {
  override fun currentVersionCode(): Int = versionCode
}
