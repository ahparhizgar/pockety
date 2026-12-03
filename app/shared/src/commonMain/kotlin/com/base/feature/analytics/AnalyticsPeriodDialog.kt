package com.base.feature.analytics

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.base.LocalAppLanguage
import com.base.feature.settings.AnalyticsPeriodMode
import com.base.feature.settings.AppLanguage
import com.base.feature.settings.DEFAULT_ANALYTICS_LAST_DAYS_WINDOW
import com.base.ui.ComponentPreviews
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pockety.app.shared.generated.resources.Res
import pockety.app.shared.generated.resources.analytics_period_days_count_label
import pockety.app.shared.generated.resources.analytics_period_days_count_label_fa
import pockety.app.shared.generated.resources.analytics_period_dialog_title
import pockety.app.shared.generated.resources.analytics_period_dialog_title_fa
import pockety.app.shared.generated.resources.analytics_period_monthly
import pockety.app.shared.generated.resources.analytics_period_monthly_fa
import pockety.app.shared.generated.resources.analytics_period_recent_days
import pockety.app.shared.generated.resources.analytics_period_recent_days_fa
import pockety.app.shared.generated.resources.analytics_period_weekly
import pockety.app.shared.generated.resources.analytics_period_weekly_fa
import pockety.app.shared.generated.resources.analytics_period_yearly
import pockety.app.shared.generated.resources.analytics_period_yearly_fa
import pockety.app.shared.generated.resources.cancel_action
import pockety.app.shared.generated.resources.save_action

private const val MAX_DAYS_DIGITS = 4

@Composable
fun AnalyticsPeriodDialog(
    selectedMode: AnalyticsPeriodMode,
    lastDaysWindow: Int,
    onConfirm: (AnalyticsPeriodMode, Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var mode by remember { mutableStateOf(selectedMode) }
  var daysText by remember { mutableStateOf(lastDaysWindow.toString()) }
  val parsedDays = daysText.toIntOrNull()
  val confirmEnabled =
      mode != AnalyticsPeriodMode.LAST_DAYS || (parsedDays != null && parsedDays >= 1)

  fun confirm() {
    if (confirmEnabled) onConfirm(mode, parsedDays ?: lastDaysWindow)
  }

  AlertDialog(
      modifier = modifier.testTag("period-selection-dialog"),
      onDismissRequest = onDismissRequest,
      title = {
        Text(
            text =
                periodDialogText(
                    Res.string.analytics_period_dialog_title,
                    Res.string.analytics_period_dialog_title_fa,
                )
        )
      },
      text = {
        PeriodOptionsColumn(
            mode = mode,
            daysText = daysText,
            onModeChange = { mode = it },
            onDaysChange = { daysText = it },
            onDone = { confirm() },
        )
      },
      confirmButton = {
        TextButton(
            onClick = { confirm() },
            enabled = confirmEnabled,
            modifier = Modifier.testTag("period-confirm-button"),
        ) {
          Text(text = stringResource(Res.string.save_action))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismissRequest,
            modifier = Modifier.testTag("period-cancel-button"),
        ) {
          Text(text = stringResource(Res.string.cancel_action))
        }
      },
  )
}

@Composable
private fun PeriodOptionsColumn(
    mode: AnalyticsPeriodMode,
    daysText: String,
    onModeChange: (AnalyticsPeriodMode) -> Unit,
    onDaysChange: (String) -> Unit,
    onDone: () -> Unit,
) {
  Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PeriodOptionItem(
        title =
            periodDialogText(
                Res.string.analytics_period_monthly,
                Res.string.analytics_period_monthly_fa,
            ),
        selected = mode == AnalyticsPeriodMode.MONTHLY,
        onClick = { onModeChange(AnalyticsPeriodMode.MONTHLY) },
        testTag = "period-option-MONTHLY",
    )
    PeriodOptionItem(
        title =
            periodDialogText(
                Res.string.analytics_period_weekly,
                Res.string.analytics_period_weekly_fa,
            ),
        selected = mode == AnalyticsPeriodMode.WEEKLY,
        onClick = { onModeChange(AnalyticsPeriodMode.WEEKLY) },
        testTag = "period-option-WEEKLY",
    )
    PeriodOptionItem(
        title =
            periodDialogText(
                Res.string.analytics_period_yearly,
                Res.string.analytics_period_yearly_fa,
            ),
        selected = mode == AnalyticsPeriodMode.YEARLY,
        onClick = { onModeChange(AnalyticsPeriodMode.YEARLY) },
        testTag = "period-option-YEARLY",
    )
    LastDaysOptionGroup(
        mode = mode,
        daysText = daysText,
        onModeChange = onModeChange,
        onDaysChange = onDaysChange,
        onDone = onDone,
    )
  }
}

@Composable
private fun LastDaysOptionGroup(
    mode: AnalyticsPeriodMode,
    daysText: String,
    onModeChange: (AnalyticsPeriodMode) -> Unit,
    onDaysChange: (String) -> Unit,
    onDone: () -> Unit,
) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .border(
                  width = 1.dp,
                  color =
                      if (mode == AnalyticsPeriodMode.LAST_DAYS) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.outlineVariant
                      },
                  shape = RoundedCornerShape(12.dp),
              )
              .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    PeriodOptionItem(
        title =
            periodDialogText(
                Res.string.analytics_period_recent_days,
                Res.string.analytics_period_recent_days_fa,
            ),
        selected = mode == AnalyticsPeriodMode.LAST_DAYS,
        onClick = { onModeChange(AnalyticsPeriodMode.LAST_DAYS) },
        testTag = "period-option-LAST_DAYS",
    )
    PeriodDaysField(
        daysText = daysText,
        onDaysChange = { input ->
          onDaysChange(input.filter { it.isDigit() }.take(MAX_DAYS_DIGITS))
          onModeChange(AnalyticsPeriodMode.LAST_DAYS)
        },
        onDone = onDone,
    )
  }
}

@Composable
private fun PeriodDaysField(
    daysText: String,
    onDaysChange: (String) -> Unit,
    onDone: () -> Unit,
) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    OutlinedTextField(
        value = daysText,
        onValueChange = onDaysChange,
        label = {
          Text(
              text =
                  periodDialogText(
                      Res.string.analytics_period_days_count_label,
                      Res.string.analytics_period_days_count_label_fa,
                  )
          )
        },
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().testTag("period-days-field"),
    )
  }
}

@Composable
private fun PeriodOptionItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .testTag(testTag)
              .clickable(role = Role.RadioButton, onClick = onClick)
              .padding(vertical = 8.dp, horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    RadioButton(
        selected = selected,
        onClick = null,
    )
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun periodDialogText(
    english: StringResource,
    persian: StringResource,
): String =
    stringResource(if (LocalAppLanguage.current == AppLanguage.PERSIAN) persian else english)

@ComponentPreviews
@Composable
private fun AnalyticsPeriodDialogPreview() {
  AnalyticsPeriodDialog(
      selectedMode = AnalyticsPeriodMode.LAST_DAYS,
      lastDaysWindow = DEFAULT_ANALYTICS_LAST_DAYS_WINDOW,
      onConfirm = { _, _ -> },
      onDismissRequest = {},
  )
}

@ComponentPreviews
@Composable
private fun AnalyticsPeriodDialogMonthlyPreview() {
  AnalyticsPeriodDialog(
      selectedMode = AnalyticsPeriodMode.MONTHLY,
      lastDaysWindow = DEFAULT_ANALYTICS_LAST_DAYS_WINDOW,
      onConfirm = { _, _ -> },
      onDismissRequest = {},
  )
}
