package com.base

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.base.datastore.createDataStore
import com.base.di.appModule
import com.base.feature.settings.AndroidLanguageSettingsHandler
import com.base.feature.settings.DataStoreUserSettingsRepository
import com.base.feature.settings.LanguageSettingsHandler
import com.base.notification.AndroidExpenseNotificationManager
import com.base.notification.ExpenseNotificationManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.bind
import org.koin.dsl.module

class Application : Application() {
  /** The one DataStore instance for the whole process, created before Koin starts. */
  lateinit var dataStore: DataStore<Preferences>
    private set

  override fun attachBaseContext(base: Context) {
    dataStore = createDataStore(DataDir("${base.filesDir.path}/A"))
    // Wrap the application context with the app language, so resources resolved
    // outside an activity (notifications, widgets) use it instead of the system
    // locale.
    val language = runBlocking { DataStoreUserSettingsRepository(dataStore).appLanguage.first() }
    super.attachBaseContext(base.withAppLanguage(language))
  }

  override fun onCreate() {
    super.onCreate()

    startKoin {
      androidContext(this@Application)
      modules(appModule())
      modules(
          module {
            single { DataDir("${applicationContext.filesDir.path}/A") }
            single<DataStore<Preferences>> { dataStore }
            single<ExpenseNotificationManager> {
              AndroidExpenseNotificationManager(androidContext())
            }
            single { AndroidLanguageSettingsHandler(androidContext()) }
                .bind<LanguageSettingsHandler>()
          }
      )
    }
  }
}
