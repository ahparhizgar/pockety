package com.base.feature.sms

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.base.sms.BankSms
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import com.base.sms.ReceivedSms
import com.base.sms.SmsImportHistory
import com.base.sms.SmsInboxReader
import com.base.sms.SmsInboxResult
import kotlin.time.Instant

class FakeSmsInboxReader : SmsInboxReader {
  var latest: BankSms? = null

  var available = true

  override suspend fun latestExpense(): SmsInboxResult =
      if (available) SmsInboxResult.Available(latest) else SmsInboxResult.Unavailable
}

/** An in-memory [DataStore] of preferences, so store tests need no files. */
class FakePreferencesDataStore : DataStore<Preferences> {
  private val state = MutableStateFlow<Preferences>(emptyPreferences())

  override val data: Flow<Preferences> = state

  override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
  ): Preferences {
    val updated = transform(state.value)
    state.value = updated
    return updated
  }
}

class FakeSmsImportHistory : SmsImportHistory {
  var complete = false

  override suspend fun isComplete(): Boolean = complete

  override suspend fun markComplete() {
    complete = true
  }
}

object FakeBankSmsFactory {
  fun create(amount: Long = 500000L): BankSms =
      BankSms(
          sender = "Test Bank",
          body = "برداشت: $amount ریال",
          amount = amount,
          receivedAt = Instant.fromEpochMilliseconds(1000),
      )
}

object FakeReceivedSmsFactory {
  fun create(body: String = "برداشت: 500000 ریال"): ReceivedSms =
      ReceivedSms(
          sender = "Test Bank",
          body = body,
          receivedAt = Instant.fromEpochMilliseconds(1000),
      )
}
