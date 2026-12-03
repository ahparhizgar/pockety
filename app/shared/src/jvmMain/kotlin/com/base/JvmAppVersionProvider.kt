package com.base

private const val JVM_VERSION_CODE = 1

class JvmAppVersionProvider : AppVersionProvider {
  override fun currentVersionCode(): Int = JVM_VERSION_CODE
}
