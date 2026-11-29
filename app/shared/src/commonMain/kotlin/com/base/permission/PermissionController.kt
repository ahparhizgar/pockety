package com.base.permission

import com.base.Fake
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PermissionController {
  val isSmsPermissionGranted: StateFlow<Boolean>

  suspend fun requestNotificationPermission(): Boolean

  suspend fun requestReceiveSmsPermission(): Boolean

  /**
   * Requests the SMS permission first and the notification permission right after it, so the user
   * confirms them back to back in one flow. Returns whether the SMS permission is granted.
   */
  suspend fun requestSmsAndNotificationPermissions(): Boolean
}

@Fake
class FakePermissionController(
    initialSmsPermissionGranted: Boolean = false,
) : PermissionController {
  private val _isSmsPermissionGranted = MutableStateFlow(initialSmsPermissionGranted)
  override val isSmsPermissionGranted: StateFlow<Boolean> = _isSmsPermissionGranted.asStateFlow()

  var requestReceiveSmsPermissionCallCount: Int = 0
    private set

  var requestSmsAndNotificationPermissionsCallCount: Int = 0
    private set

  var onRequestReceiveSmsPermission: (suspend () -> Boolean)? = null

  var onRequestNotificationPermission: (suspend () -> Boolean)? = null

  var onRequestSmsAndNotificationPermissions: (suspend () -> Boolean)? = null

  override suspend fun requestNotificationPermission(): Boolean =
      onRequestNotificationPermission?.invoke() ?: true

  fun setSmsPermissionGranted(granted: Boolean) {
    _isSmsPermissionGranted.value = granted
  }

  override suspend fun requestReceiveSmsPermission(): Boolean {
    requestReceiveSmsPermissionCallCount++
    val customResult = onRequestReceiveSmsPermission?.invoke()
    return if (customResult != null) {
      _isSmsPermissionGranted.value = customResult
      customResult
    } else {
      _isSmsPermissionGranted.value
    }
  }

  override suspend fun requestSmsAndNotificationPermissions(): Boolean {
    requestSmsAndNotificationPermissionsCallCount++
    val customResult = onRequestSmsAndNotificationPermissions?.invoke()
    return if (customResult != null) {
      _isSmsPermissionGranted.value = customResult
      customResult
    } else {
      _isSmsPermissionGranted.value
    }
  }
}
