package com.llsl.viper4android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.llsl.viper4android.R

/** The two audio engines, each with its own screen, on/off switch and presets. */
enum class Engine { VIPER, JAMES }

/** Two chips that switch between the ViPER screen and the JamesDSP screen. */
@Composable
fun EngineSwitcher(
    selected: Engine,
    onSelect: (Engine) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors =
        FilterChipDefaults.filterChipColors(
            labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        )
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(UiDimens.Medium)) {
        FilterChip(
            selected = selected == Engine.VIPER,
            onClick = { onSelect(Engine.VIPER) },
            label = { Text(stringResource(R.string.status_engine_viper)) },
            colors = colors,
        )
        FilterChip(
            selected = selected == Engine.JAMES,
            onClick = { onSelect(Engine.JAMES) },
            label = { Text(stringResource(R.string.status_engine_james)) },
            colors = colors,
        )
    }
}
