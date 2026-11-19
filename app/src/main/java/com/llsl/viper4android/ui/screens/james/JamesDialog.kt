package com.llsl.viper4android.ui.screens.james

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.llsl.viper4android.R
import com.llsl.viper4android.rootless.james.ChainOrder
import com.llsl.viper4android.rootless.james.JamesSettings
import com.llsl.viper4android.rootless.james.JamesStore
import com.llsl.viper4android.rootless.james.LocalJamesEngine
import com.llsl.viper4android.ui.components.LabeledDropdown
import com.llsl.viper4android.ui.components.LabeledSlider
import com.llsl.viper4android.ui.components.LabeledSwitch
import com.llsl.viper4android.ui.components.SliderEdit
import com.llsl.viper4android.ui.components.UiDimens
import com.llsl.viper4android.ui.screens.main.EffectSection
import kotlinx.coroutines.delay
import java.util.Locale

/** Reverb presets libjamesdsp exposes (value passed to the engine, label shown). */
private val REVERB_PRESETS =
    listOf(
        0 to "Default",
        1 to "Small hall 1",
        2 to "Small hall 2",
        4 to "Medium hall",
        5 to "Large hall",
        7 to "Small room 1",
        8 to "Small room 2",
        9 to "Medium room",
        11 to "Large room",
        15 to "Plate high",
        16 to "Plate low",
        17 to "Long reverb 1",
        18 to "Long reverb 2",
    )

/** Full-screen JamesDSP configuration: every effect RootlessJamesDSP offers, running next to ViPER. */
@Composable
fun JamesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val s by JamesStore.settings.collectAsState()
    val message by JamesStore.message.collectAsState()

    val irOk = stringResource(R.string.james_msg_ir_loaded)
    val irBad = stringResource(R.string.james_msg_ir_invalid)
    val ddcBad = stringResource(R.string.james_msg_ddc_invalid)
    val unreadable = stringResource(R.string.james_msg_file_unreadable)
    LaunchedEffect(message) {
        val m =
            when (message) {
                "ir_loaded" -> irOk
                "ir_invalid" -> irBad
                "ddc_invalid" -> ddcBad
                "file_unreadable" -> unreadable
                else -> null
            }
        if (m != null) Toast.makeText(context, m, Toast.LENGTH_SHORT).show()
        if (message != null) JamesStore.consumeMessage()
    }

    val pickIr =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importConvolver(uri, displayName(context, uri))
        }
    val pickDdc =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importDdc(uri, displayName(context, uri))
        }
    val pickArb =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importGraphicEq(uri, displayName(context, uri))
        }
    val pickScript =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importLiveprog(uri, displayName(context, uri))
        }
    val exported = stringResource(R.string.james_export_ok)
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                val ok =
                    runCatching {
                        context.contentResolver.openOutputStream(uri)!!.use { it.write(JamesStore.exportJson().toByteArray()) }
                    }.isSuccess
                if (ok) Toast.makeText(context, exported, Toast.LENGTH_SHORT).show()
            }
        }
    val importedOk = stringResource(R.string.james_import_ok)
    val importedBad = stringResource(R.string.james_import_failed)
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val text =
                    runCatching {
                        context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                    }.getOrNull()
                val ok = text != null && JamesStore.importJson(text)
                Toast.makeText(context, if (ok) importedOk else importedBad, Toast.LENGTH_SHORT).show()
            }
        }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.statusBarsPadding().navigationBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = UiDimens.Standard, end = UiDimens.Medium),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.james_title), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    MasterCard(s)
                    OutputSection(s)
                    BassSection(s)
                    EqSection(s)
                    CompanderSection(s)
                    StereoSection(s)
                    CrossfeedSection(s)
                    ReverbSection(s)
                    TubeSection(s)
                    ConvolverSection(s, onPick = { pickIr.launch(arrayOf("audio/*", "application/octet-stream", "*/*")) })
                    FileTextSection(
                        title = R.string.james_section_ddc,
                        desc = R.string.james_desc_ddc,
                        fileLabel = R.string.james_ddc_file,
                        icon = Icons.Default.Headphones,
                        enabled = s.ddcEnabled,
                        name = s.ddcName,
                        onEnabled = { on -> JamesStore.update { it.copy(ddcEnabled = on) } },
                        onPick = { pickDdc.launch(arrayOf("*/*")) },
                        onClear = { JamesStore.update { it.copy(ddcEnabled = false, ddcName = "", ddcText = "") } },
                    )
                    FileTextSection(
                        title = R.string.james_section_arb,
                        desc = R.string.james_desc_arb,
                        fileLabel = R.string.james_arb_file,
                        icon = Icons.Default.GraphicEq,
                        enabled = s.arbEnabled,
                        name = s.arbName,
                        onEnabled = { on -> JamesStore.update { it.copy(arbEnabled = on) } },
                        onPick = { pickArb.launch(arrayOf("text/*", "*/*")) },
                        onClear = { JamesStore.update { it.copy(arbEnabled = false, arbName = "", arbText = "") } },
                    )
                    LiveprogSection(s, onPick = { pickScript.launch(arrayOf("*/*")) })
                    BackupCard(
                        onExport = { exportLauncher.launch("jamesdsp-settings.json") },
                        onImport = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                    Row(modifier = Modifier.padding(UiDimens.Standard)) {}
                }
            }
        }
    }
}

// ---- shared helpers ---------------------------------------------------------------------------

@Composable
private fun ValueSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    decimals: Int = 1,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) {
    LabeledSlider(
        label = label,
        value = value.coerceIn(range),
        onValueChange = onChange,
        valueRange = range,
        steps = steps,
        valueLabel = String.format(Locale.US, "%.${decimals}f", value) + if (unit.isEmpty()) "" else " $unit",
        edit =
            SliderEdit(
                displayValue = value.toDouble(),
                displayRange = range.start.toDouble()..range.endInclusive.toDouble(),
                decimals = decimals,
                unit = unit,
                onCommit = { onChange(it.toFloat().coerceIn(range)) },
            ),
    )
}

private fun displayName(
    context: Context,
    uri: Uri,
): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "file"

private fun formatFreq(hz: Float): String = if (hz >= 1000f) String.format(Locale.US, "%.1f kHz", hz / 1000f).replace(".0 ", " ") else "${hz.toInt()} Hz"

// ---- sections -----------------------------------------------------------------------------------

@Composable
private fun MasterCard(s: JamesSettings) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(UiDimens.Standard)) {
            LabeledSwitch(
                label = stringResource(R.string.james_master),
                subtitle = stringResource(R.string.james_master_desc),
                checked = s.enabled,
                onCheckedChange = { on -> JamesStore.update { it.copy(enabled = on) } },
                enabled = LocalJamesEngine.available,
            )
            if (!LocalJamesEngine.available) {
                Text(
                    stringResource(R.string.james_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            val labels =
                listOf(stringResource(R.string.status_order_james_first), stringResource(R.string.status_order_viper_first))
            LabeledDropdown(
                label = stringResource(R.string.james_chain_order),
                selectedValue = labels[if (s.order == ChainOrder.JAMES_FIRST) 0 else 1],
                options = labels,
                onOptionSelected = { i, _ ->
                    JamesStore.update { it.copy(order = if (i == 0) ChainOrder.JAMES_FIRST else ChainOrder.VIPER_FIRST) }
                },
            )
        }
    }
}

@Composable
private fun OutputSection(s: JamesSettings) {
    EffectSection(
        title = stringResource(R.string.james_section_output),
        enabled = true,
        onEnabledChange = {},
        descriptionRes = R.string.james_desc_output,
        icon = Icons.Default.Tune,
        hasEnableSwitch = false,
    ) {
        ValueSlider(stringResource(R.string.james_post_gain), s.postGain, -15f..15f, "dB") { v ->
            JamesStore.update { it.copy(postGain = v) }
        }
        ValueSlider(stringResource(R.string.james_limiter_threshold), s.limiterThreshold, -60f..-0.1f, "dB") { v ->
            JamesStore.update { it.copy(limiterThreshold = v) }
        }
        ValueSlider(stringResource(R.string.james_limiter_release), s.limiterRelease, 1.5f..500f, "ms") { v ->
            JamesStore.update { it.copy(limiterRelease = v) }
        }
    }
}

@Composable
private fun BassSection(s: JamesSettings) {
    EffectSection(
        title = stringResource(R.string.james_section_bass),
        enabled = s.bassEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(bassEnabled = on) } },
        descriptionRes = R.string.james_desc_bass,
        icon = Icons.Default.Waves,
    ) {
        ValueSlider(stringResource(R.string.james_bass_gain), s.bassMaxGain, 3f..15f, "dB", decimals = 0) { v ->
            JamesStore.update { it.copy(bassMaxGain = v) }
        }
    }
}

@Composable
private fun EqSection(s: JamesSettings) {
    val filters =
        listOf(
            stringResource(R.string.james_filter_fir),
            stringResource(R.string.james_filter_iir4),
            stringResource(R.string.james_filter_iir6),
            stringResource(R.string.james_filter_iir8),
            stringResource(R.string.james_filter_iir10),
            stringResource(R.string.james_filter_iir12),
        )
    val interps = listOf(stringResource(R.string.james_interp_pchip), stringResource(R.string.james_interp_akima))
    EffectSection(
        title = stringResource(R.string.james_section_eq),
        enabled = s.eqEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(eqEnabled = on) } },
        descriptionRes = R.string.james_desc_eq,
        icon = Icons.Default.Equalizer,
    ) {
        LabeledDropdown(
            label = stringResource(R.string.james_eq_filter),
            selectedValue = filters.getOrElse(s.eqFilterType) { filters.first() },
            options = filters,
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(eqFilterType = i) } },
        )
        LabeledDropdown(
            label = stringResource(R.string.james_eq_interp),
            selectedValue = interps.getOrElse(s.eqInterpolation) { interps.first() },
            options = interps,
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(eqInterpolation = i) } },
        )
        for (i in 0 until 15) {
            ValueSlider(formatFreq(s.eqBands[i]), s.eqBands[15 + i], -15f..15f, "dB") { v ->
                JamesStore.update { st -> st.copy(eqBands = st.eqBands.toMutableList().also { it[15 + i] = v }) }
            }
        }
        TextButton(onClick = {
            JamesStore.update { st -> st.copy(eqBands = st.eqBands.mapIndexed { idx, f -> if (idx >= 15) 0f else f }) }
        }) { Text(stringResource(R.string.james_eq_reset)) }
    }
}

@Composable
private fun CompanderSection(s: JamesSettings) {
    val transforms =
        listOf(
            stringResource(R.string.james_tf_stft),
            stringResource(R.string.james_tf_wavelet),
            stringResource(R.string.james_tf_undersampling),
            stringResource(R.string.james_tf_time),
        )
    EffectSection(
        title = stringResource(R.string.james_section_comp),
        enabled = s.compEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(compEnabled = on) } },
        descriptionRes = R.string.james_desc_comp,
        icon = Icons.Default.Compress,
    ) {
        ValueSlider(stringResource(R.string.james_comp_time), s.compTimeConstant, 0.06f..0.3f, "s", decimals = 2) { v ->
            JamesStore.update { it.copy(compTimeConstant = v) }
        }
        ValueSlider(
            stringResource(R.string.james_comp_granularity),
            s.compGranularity.toFloat(),
            0f..4f,
            "",
            decimals = 0,
            steps = 3,
        ) { v -> JamesStore.update { it.copy(compGranularity = v.toInt()) } }
        LabeledDropdown(
            label = stringResource(R.string.james_comp_transform),
            selectedValue = transforms.getOrElse(s.compTfTransform) { transforms.first() },
            options = transforms,
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(compTfTransform = i) } },
        )
        for (i in 0 until 7) {
            ValueSlider(
                stringResource(R.string.james_comp_band_gain, s.compBands[i].toInt().toString()),
                s.compBands[7 + i],
                -30f..30f,
                "dB",
            ) { v ->
                JamesStore.update { st -> st.copy(compBands = st.compBands.toMutableList().also { it[7 + i] = v }) }
            }
        }
    }
}

@Composable
private fun StereoSection(s: JamesSettings) {
    EffectSection(
        title = stringResource(R.string.james_section_stereo),
        enabled = s.stereoEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(stereoEnabled = on) } },
        descriptionRes = R.string.james_desc_stereo,
        icon = Icons.Default.SurroundSound,
    ) {
        ValueSlider(stringResource(R.string.james_stereo_level), s.stereoLevel, 30f..75f, "%", decimals = 0) { v ->
            JamesStore.update { it.copy(stereoLevel = v) }
        }
    }
}

@Composable
private fun CrossfeedSection(s: JamesSettings) {
    val modes =
        listOf(
            stringResource(R.string.james_cf_bs2b_weak),
            stringResource(R.string.james_cf_bs2b_strong),
            stringResource(R.string.james_cf_out_of_head),
            stringResource(R.string.james_cf_surround1),
            stringResource(R.string.james_cf_surround2),
            stringResource(R.string.james_cf_realistic),
        )
    EffectSection(
        title = stringResource(R.string.james_section_crossfeed),
        enabled = s.crossfeedEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(crossfeedEnabled = on) } },
        descriptionRes = R.string.james_desc_crossfeed,
        icon = Icons.Default.Headphones,
    ) {
        LabeledDropdown(
            label = stringResource(R.string.james_crossfeed_mode),
            selectedValue = modes.getOrElse(s.crossfeedMode) { modes.last() },
            options = modes,
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(crossfeedMode = i) } },
        )
    }
}

@Composable
private fun ReverbSection(s: JamesSettings) {
    EffectSection(
        title = stringResource(R.string.james_section_reverb),
        enabled = s.reverbEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(reverbEnabled = on) } },
        descriptionRes = R.string.james_desc_reverb,
        icon = Icons.Default.GraphicEq,
    ) {
        LabeledDropdown(
            label = stringResource(R.string.james_reverb_preset),
            selectedValue = REVERB_PRESETS.firstOrNull { it.first == s.reverbPreset }?.second ?: REVERB_PRESETS.first().second,
            options = REVERB_PRESETS.map { it.second },
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(reverbPreset = REVERB_PRESETS[i].first) } },
        )
    }
}

@Composable
private fun TubeSection(s: JamesSettings) {
    EffectSection(
        title = stringResource(R.string.james_section_tube),
        enabled = s.tubeEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(tubeEnabled = on) } },
        descriptionRes = R.string.james_desc_tube,
        icon = Icons.Default.LocalFireDepartment,
    ) {
        ValueSlider(stringResource(R.string.james_tube_drive), s.tubeDrive, -3f..12f, "dB", decimals = 1) { v ->
            JamesStore.update { it.copy(tubeDrive = v) }
        }
    }
}

@Composable
private fun ConvolverSection(
    s: JamesSettings,
    onPick: () -> Unit,
) {
    EffectSection(
        title = stringResource(R.string.james_section_conv),
        enabled = s.convEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(convEnabled = on && JamesStore.hasConvolverFile()) } },
        descriptionRes = R.string.james_desc_conv,
        icon = Icons.Default.Memory,
    ) {
        FileRow(
            label = stringResource(R.string.james_conv_file),
            name = s.convName.ifBlank { stringResource(R.string.james_conv_none) },
            onPick = onPick,
            onClear = { JamesStore.clearConvolver() },
            canClear = s.convName.isNotBlank(),
        )
    }
}

@Composable
private fun FileTextSection(
    title: Int,
    desc: Int,
    fileLabel: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    name: String,
    onEnabled: (Boolean) -> Unit,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    EffectSection(
        title = stringResource(title),
        enabled = enabled,
        onEnabledChange = onEnabled,
        descriptionRes = desc,
        icon = icon,
    ) {
        FileRow(
            label = stringResource(fileLabel),
            name = name.ifBlank { stringResource(R.string.james_none) },
            onPick = onPick,
            onClear = onClear,
            canClear = name.isNotBlank(),
        )
    }
}

@Composable
private fun FileRow(
    label: String,
    name: String,
    onPick: () -> Unit,
    onClear: () -> Unit,
    canClear: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = UiDimens.XSmall)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(UiDimens.Medium), modifier = Modifier.padding(top = UiDimens.Medium)) {
            FilledTonalButton(onClick = onPick) { Text(stringResource(R.string.james_choose_file)) }
            if (canClear) OutlinedButton(onClick = onClear) { Text(stringResource(R.string.james_conv_clear)) }
        }
    }
}

@Composable
private fun LiveprogSection(
    s: JamesSettings,
    onPick: () -> Unit,
) {
    val status by JamesStore.liveprog.collectAsState()
    var editing by remember { mutableStateOf(false) }
    // The script can print while it runs: keep the output box fresh while the section is composed.
    LaunchedEffect(Unit) {
        while (true) {
            JamesStore.pollLiveprogOutput()
            delay(700)
        }
    }
    EffectSection(
        title = stringResource(R.string.james_section_liveprog),
        enabled = s.liveprogEnabled,
        onEnabledChange = { on -> JamesStore.update { it.copy(liveprogEnabled = on && it.liveprogCode.isNotBlank()) } },
        descriptionRes = R.string.james_desc_liveprog,
        icon = Icons.Default.Code,
    ) {
        FileRow(
            label = stringResource(R.string.james_liveprog_script),
            name = s.liveprogName.ifBlank { stringResource(R.string.james_none) },
            onPick = onPick,
            onClear = { JamesStore.update { it.copy(liveprogEnabled = false, liveprogName = "", liveprogCode = "") } },
            canClear = s.liveprogCode.isNotBlank(),
        )
        TextButton(onClick = { editing = true }) { Text(stringResource(R.string.james_liveprog_edit)) }
        if (s.liveprogCode.isNotBlank()) {
            Text(
                text =
                    if (status.ok) {
                        stringResource(R.string.james_liveprog_status_ok)
                    } else {
                        stringResource(R.string.james_liveprog_status_error) + ": " + status.message
                    },
                style = MaterialTheme.typography.bodySmall,
                color = if (status.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
        if (status.output.isNotBlank()) {
            Text(
                stringResource(R.string.james_liveprog_output),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = UiDimens.Medium),
            )
            Text(
                status.output.takeLast(1500),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(s.liveprogCode) }
        AlertDialog(
            modifier = Modifier.fillMaxWidth(0.95f),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.james_liveprog_edit)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 10,
                    maxLines = 18,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    placeholder = { Text(stringResource(R.string.james_liveprog_hint)) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    JamesStore.update { it.copy(liveprogCode = text, liveprogName = it.liveprogName.ifBlank { "script.eel" }) }
                    editing = false
                }) { Text(stringResource(R.string.james_liveprog_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_close)) }
            },
        )
    }
}

@Composable
private fun BackupCard(
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(UiDimens.Standard)) {
            Text(stringResource(R.string.james_extras_section), style = MaterialTheme.typography.titleSmall)
            Row(
                horizontalArrangement = Arrangement.spacedBy(UiDimens.Medium),
                modifier = Modifier.padding(top = UiDimens.Medium),
            ) {
                FilledTonalButton(onClick = onExport) { Text(stringResource(R.string.james_export)) }
                FilledTonalButton(onClick = onImport) { Text(stringResource(R.string.james_import)) }
            }
            OutlinedButton(
                onClick = { JamesStore.update { JamesSettings(enabled = it.enabled, order = it.order) } },
                modifier = Modifier.padding(top = UiDimens.Medium),
            ) { Text(stringResource(R.string.james_reset)) }
        }
    }
}
