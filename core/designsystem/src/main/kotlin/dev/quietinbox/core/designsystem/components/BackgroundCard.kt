package dev.quietinbox.core.designsystem.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.theme.QualityColors
import dev.quietinbox.core.model.BackgroundUse
import dev.quietinbox.core.model.DeviceMaker

/**
 * How to stop the device from closing QuietInbox. The state is what Android reports; the steps are
 * for the maker's own limits, which no app can see — so they stay one tap away even when Android
 * says all is well.
 */
@Composable
fun BackgroundCard(
    maker: DeviceMaker,
    deviceName: String,
    use: BackgroundUse,
    onAppInfo: () -> Unit,
    onBattery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(use) { mutableStateOf(use != BackgroundUse.UNRESTRICTED) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.background_title), style = MaterialTheme.typography.titleMedium)
            when (use) {
                BackgroundUse.UNRESTRICTED -> QualityTag(stringResource(R.string.background_state_ok), Icons.Outlined.BatteryFull, QualityColors.verified)
                BackgroundUse.OPTIMIZED -> QualityTag(stringResource(R.string.background_state_optimized), Icons.Outlined.BatteryAlert, QualityColors.uncertain)
                BackgroundUse.RESTRICTED -> QualityTag(stringResource(R.string.background_state_restricted), Icons.Outlined.BatteryAlert, QualityColors.failed)
            }
            Text(stringResource(R.string.background_body), style = MaterialTheme.typography.bodyMedium)
            if (expanded) {
                if (maker != DeviceMaker.OTHER) {
                    Text(stringResource(R.string.background_steps_title, deviceName), style = MaterialTheme.typography.titleSmall)
                }
                Text(stringResource(maker.stepsRes()), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.background_names_vary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onAppInfo) { Text(stringResource(R.string.health_app_info)) }
                    TextButton(onClick = onBattery) { Text(stringResource(R.string.background_open_battery)) }
                }
            } else {
                TextButton(onClick = { expanded = true }) { Text(stringResource(R.string.action_show)) }
            }
        }
    }
}

@StringRes
private fun DeviceMaker.stepsRes(): Int = when (this) {
    DeviceMaker.SAMSUNG -> R.string.background_steps_samsung
    DeviceMaker.XIAOMI -> R.string.background_steps_xiaomi
    DeviceMaker.OPPO -> R.string.background_steps_oppo
    DeviceMaker.VIVO -> R.string.background_steps_vivo
    DeviceMaker.HUAWEI -> R.string.background_steps_huawei
    DeviceMaker.TRANSSION -> R.string.background_steps_transsion
    DeviceMaker.OTHER -> R.string.background_steps_other
}
