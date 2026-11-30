package com.base

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.lifecycle.lifecycleScope
import com.arkivanov.decompose.retainedComponent
import com.base.component.defaultCContext
import com.base.feature.root.FakeRootComponent
import com.base.feature.root.RootComponentFactory
import com.base.feature.settings.AppLanguage
import com.base.feature.settings.UserSettingsRepository
import com.base.navigation.NavigationAction
import com.base.navigation.NavigationActionBus
import com.base.permission.AndroidPermissionController
import com.base.permission.PermissionController
import com.base.ui.ScreenPreviews
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
  private val permissionController: PermissionController by inject()
  private val navigationActionBus: NavigationActionBus by inject()
  private val userSettingsRepository: UserSettingsRepository by inject()

  private val permissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        (permissionController as? AndroidPermissionController)?.onPermissionResult()
      }

  private val notificationPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        (permissionController as? AndroidPermissionController)?.onNotificationPermissionResult(
            granted
        )
      }

  private var attachedLanguage: AppLanguage? = null

  override fun attachBaseContext(newBase: Context) {
    // Wrap the activity context with the app language, so string resources
    // resolve in it from the first frame on every Android version.
    val language = runBlocking { userSettingsRepository.appLanguage.first() }
    attachedLanguage = language
    super.attachBaseContext(newBase.withAppLanguage(language))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    reconcileSystemLocale()

    (permissionController as? AndroidPermissionController)?.attach(
        this,
        permissionLauncher,
        notificationPermissionLauncher,
    )

    val factory: RootComponentFactory by inject()
    val root = retainedComponent { factory.create(defaultCContext(it, permissionController)) }

    // An intent redelivered from Recents (launched from history) was already
    // consumed when it first opened the app; handling it again would repeat
    // its navigation on every reopen.
    if (savedInstanceState == null && !isLaunchedFromHistory(intent)) handleIntent(intent)

    setContent { RootScreen(root) }

    lifecycleScope.launch {
      userSettingsRepository.appLanguage.collect { language ->
        pushLanguageToSystem(language)
        restartIfLanguageChanged(language)
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIntent(intent)
  }

  private fun isLaunchedFromHistory(intent: Intent?): Boolean =
      intent != null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0

  private fun handleIntent(intent: Intent?) {
    when (intent?.action) {
      ACTION_NEW_EXPENSE -> navigationActionBus.emit(NavigationAction.OpenNewExpense)
      ACTION_OPEN_ADD_EXPENSE -> {
        val candidateId = intent.getLongExtra(EXTRA_NAV_CANDIDATE_ID, -1L)
        val amount = intent.getStringExtra(EXTRA_NAV_AMOUNT)
        if (candidateId != -1L && !amount.isNullOrBlank()) {
          navigationActionBus.emit(
              NavigationAction.OpenAddExpense(
                  candidateExpenseId = candidateId,
                  initialAmount = amount,
              )
          )
        }
      }
    }
    consumeIntent(intent)
  }

  /**
   * Consumes the intent by replacing the activity's intent with a copy that carries no action and
   * no navigation extras, so any later redelivery of the activity's intent is inert.
   */
  private fun consumeIntent(intent: Intent?) {
    if (intent != null) {
      setIntent(
          Intent(intent).apply {
            action = null
            removeExtra(EXTRA_NAV_CANDIDATE_ID)
            removeExtra(EXTRA_NAV_AMOUNT)
          }
      )
    }
  }

  override fun onResume() {
    super.onResume()
    (permissionController as? AndroidPermissionController)?.attach(
        this,
        permissionLauncher,
        notificationPermissionLauncher,
    )
  }

  override fun onDestroy() {
    super.onDestroy()
    (permissionController as? AndroidPermissionController)?.detach()
  }

  /**
   * Runs before the root component reads the settings, on Android 13+, once per process. When the
   * user picked a per-app language in the system settings, it is folded into the app settings; when
   * none was picked (system default), the system per-app locale is initialized from the app
   * language, so the system and the app agree from the first launch on. Running it only once per
   * process keeps a system locale that has not caught up yet from reverting an in-app change when
   * the activity is recreated for the new locale.
   */
  private fun reconcileSystemLocale() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reconciledInThisProcess) {
      reconciledInThisProcess = true
      val localeManager = getSystemService(LocaleManager::class.java)
      if (localeManager != null) {
        val systemLocales = localeManager.applicationLocales
        if (systemLocales.isEmpty) {
          val language = runBlocking { userSettingsRepository.appLanguage.first() }
          localeManager.setApplicationLocales(LocaleList.forLanguageTags(language.code))
        } else {
          val languageCode = systemLocales.get(0)?.language
          if (languageCode != null) {
            runBlocking {
              userSettingsRepository.setAppLanguage(AppLanguage.fromCode(languageCode))
            }
          }
        }
      }
    }
  }

  /** Mirrors an in-app language change into the system per-app locale, on Android 13+. */
  private fun pushLanguageToSystem(language: AppLanguage) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val localeManager = getSystemService(LocaleManager::class.java) ?: return
    if (localeManager.applicationLocales.get(0)?.language != language.code) {
      localeManager.setApplicationLocales(LocaleList.forLanguageTags(language.code))
    }
  }

  /**
   * On Android 13+, an in-app language change updates the state-driven parts (layout direction,
   * formatted numbers) immediately, but the string resources keep resolving in the language the
   * process started with until the next launch. Restarting the process applies the new language to
   * the resources too, exactly like that next launch. After the restart the attached language
   * matches the stored one, so this does not loop.
   */
  private fun restartIfLanguageChanged(language: AppLanguage) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && language != attachedLanguage) {
      packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        finish()
        Process.killProcess(Process.myPid())
      }
    }
  }

  companion object {
    private var reconciledInThisProcess = false
    const val ACTION_NEW_EXPENSE = "com.base.action.NEW_EXPENSE"
    const val ACTION_OPEN_ADD_EXPENSE = "com.base.action.OPEN_ADD_EXPENSE"
    const val EXTRA_NAV_CANDIDATE_ID = "extra_nav_candidate_id"
    const val EXTRA_NAV_AMOUNT = "extra_nav_amount"
  }
}

@ScreenPreviews
@Composable
private fun RootScreenAndroidPreview() {
  RootScreen(FakeRootComponent())
}
