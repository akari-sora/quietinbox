package dev.quietinbox.core.designsystem.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Picks a first and a last day; one day alone counts as both. */
@Composable
fun DateRangeDialog(onDismiss: () -> Unit, onConfirm: (from: LocalDate, to: LocalDate) -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = state.selectedStartDateMillis ?: return@TextButton
                    onConfirm(utcDate(start), utcDate(state.selectedEndDateMillis ?: start))
                },
            ) { Text(stringResource(R.string.analytics_dialog_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.analytics_dialog_cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.weight(1f),
            title = { Text(stringResource(R.string.analytics_period_pick), modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) },
        )
    }
}

/** The picker hands back UTC midnights; the calendar day is the one in UTC, not the phone's. */
private fun utcDate(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(ZoneOffset.UTC).toLocalDate()
