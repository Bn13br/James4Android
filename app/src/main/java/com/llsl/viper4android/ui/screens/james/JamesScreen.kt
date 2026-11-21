package com.llsl.viper4android.ui.screens.james

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.llsl.viper4android.R
import com.llsl.viper4android.effect.BuiltinPresets
import com.llsl.viper4android.rootless.PipelineState
import com.llsl.viper4android.rootless.RootlessPrefs
import com.llsl.viper4android.rootless.SharedFiles
import com.llsl.viper4android.rootless.james.AutoEqClient
import com.llsl.viper4android.rootless.james.ChainOrder
import com.llsl.viper4android.rootless.james.JamesPresets
import com.llsl.viper4android.rootless.james.JamesSettings
import com.llsl.viper4android.rootless.james.JamesStore
import com.llsl.viper4android.rootless.james.LocalJamesEngine
import com.llsl.viper4android.ui.components.Engine
import com.llsl.viper4android.ui.components.EngineSwitcher
import com.llsl.viper4android.ui.components.LabeledDropdown
import com.llsl.viper4android.ui.components.LabeledSlider
import com.llsl.viper4android.ui.components.SliderEdit
import com.llsl.viper4android.ui.components.UiDimens
import com.llsl.viper4android.ui.screens.status.RootlessStatusDialog
import com.llsl.viper4android.ui.theme.master_on_container_dark
import com.llsl.viper4android.ui.theme.master_on_container_light
import com.llsl.viper4android.ui.theme.master_on_onContainer_dark
import com.llsl.viper4android.ui.theme.master_on_onContainer_light
import com.llsl.viper4android.ui.theme.status_active_green
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/**
 * JamesDSP as an app of its own: power button, presets, status and every effect. It can run alone or
 * chained with ViPER (the order is chosen in the processing-order setting).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamesScreen(onSelectEngine: (Engine) -> Unit = {}) {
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
            if (uri != null) JamesStore.importConvolver(uri)
        }
    val pickDdc =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importDdc(uri)
        }
    val pickArb =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importGraphicEq(uri)
        }
    val pickScript =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) JamesStore.importLiveprog(uri)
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

    var showPresets by remember { mutableStateOf(false) }
    var showStatus by remember { mutableStateOf(false) }
    var openFx by remember { mutableStateOf<Fx?>(null) }

    LaunchedEffect(Unit) { JamesPresets.refresh(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        EngineSwitcher(selected = Engine.JAMES, onSelect = onSelectEngine)
                        val dotColor = if (s.enabled) status_active_green else MaterialTheme.colorScheme.onSurfaceVariant
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Canvas(modifier = Modifier.size(UiDimens.Small)) { drawCircle(dotColor) }
                            Spacer(modifier = Modifier.width(UiDimens.Small))
                            Text(
                                text = stringResource(if (s.enabled) R.string.status_on else R.string.status_off),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                actions = {
                    IconButton(onClick = { showStatus = true }) {
                        Icon(Icons.Default.Info, contentDescription = stringResource(R.string.menu_status))
                    }
                    IconButton(onClick = { showPresets = true }) {
                        Icon(Icons.Default.LibraryMusic, contentDescription = stringResource(R.string.menu_presets))
                    }
                },
            )
        },
        floatingActionButton = {
            val on = s.enabled
            val darkTheme = isSystemInDarkTheme()
            val containerColor =
                when {
                    !on -> MaterialTheme.colorScheme.errorContainer
                    darkTheme -> master_on_container_dark
                    else -> master_on_container_light
                }
            val onContainerColor =
                when {
                    !on -> MaterialTheme.colorScheme.onErrorContainer
                    darkTheme -> master_on_onContainer_dark
                    else -> master_on_onContainer_light
                }
            FloatingActionButton(
                onClick = { if (LocalJamesEngine.available) JamesStore.update { it.copy(enabled = !it.enabled) } },
                shape = MaterialTheme.shapes.large,
                containerColor = containerColor,
                contentColor = onContainerColor,
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = stringResource(R.string.james_master),
                )
            }
        },
        floatingActionButtonPosition = FabPosition.End,
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues).fillMaxSize().verticalScroll(rememberScrollState())) {
            StatusCard(s, onOpenStatus = { showStatus = true })
            Text(
                stringResource(R.string.james_effects_section),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium),
            )
            Fx.entries.forEach { fx -> EffectCard(fx, s, onClick = { openFx = fx }) }
            BackupCard(
                onExport = { exportLauncher.launch("james4android-settings.json") },
                onImport = { importLauncher.launch(arrayOf("application/json", "*/*")) },
            )
            // Keeps the last card clear of the power button.
            Spacer(modifier = Modifier.height(UiDimens.FabListPadding))
        }
    }

    openFx?.let { fx ->
        EffectDetailDialog(
            fx = fx,
            s = s,
            pickers =
                Pickers(
                    kernel = { pickIr.launch(arrayOf("audio/*", "application/octet-stream", "*/*")) },
                    ddc = { pickDdc.launch(arrayOf("*/*")) },
                    graphicEq = { pickArb.launch(arrayOf("text/*", "*/*")) },
                    script = { pickScript.launch(arrayOf("*/*")) },
                ),
            onDismiss = { openFx = null },
        )
    }

    if (showStatus) {
        RootlessStatusDialog(viperOn = PipelineState.viperActive, onDismiss = { showStatus = false })
    }
    if (showPresets) {
        JamesPresetsDialog(onDismiss = { showPresets = false })
    }
}

/** Save the current JamesDSP configuration under a name, load a saved one, or delete it. */
@Composable
private fun JamesPresetsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val names by JamesPresets.names.collectAsState()
    val current by JamesStore.settings.collectAsState()
    var newName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_presets)) },
        text = {
            Column {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.preset_name_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            JamesPresets.save(context, newName, current)
                            newName = ""
                        },
                    ) { Text(stringResource(R.string.action_save)) }
                }
                if (names.isEmpty()) {
                    Text(
                        stringResource(R.string.preset_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = UiDimens.Medium),
                    )
                } else {
                    Column(
                        modifier =
                            Modifier
                                .heightIn(max = UiDimens.DialogListMaxHeight)
                                .verticalScroll(rememberScrollState()),
                    ) {
                        names.forEach { name ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = {
                                        JamesPresets.apply(context, name)
                                        onDismiss()
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(name, modifier = Modifier.fillMaxWidth(), maxLines = 1)
                                }
                                IconButton(onClick = { confirmDelete = name }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )

    confirmDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.preset_delete_title)) },
            text = { Text(name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        JamesPresets.delete(context, name)
                        confirmDelete = null
                    },
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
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

private fun formatFreq(hz: Float): String = if (hz >= 1000f) String.format(Locale.US, "%.1f kHz", hz / 1000f).replace(".0 ", " ") else "${hz.toInt()} Hz"

// ---- sections -----------------------------------------------------------------------------------

@Composable
private fun StatusCard(
    s: JamesSettings,
    onOpenStatus: () -> Unit,
) {
    val capture by PipelineState.capture.collectAsState()
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)
                .clickable(onClick = onOpenStatus),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(UiDimens.Standard)) {
            Text(
                stringResource(if (capture.running) R.string.status_active else R.string.status_inactive),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (capture.running) {
                Text(
                    stringResource(R.string.james_status_line, capture.sampleRate, capture.bufferFrames),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Text(
                    stringResource(R.string.james_master_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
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
private fun OutputContent(s: JamesSettings) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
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
private fun BassContent(s: JamesSettings) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        ValueSlider(stringResource(R.string.james_bass_gain), s.bassMaxGain, 3f..15f, "dB", decimals = 0) { v ->
            JamesStore.update { it.copy(bassMaxGain = v) }
        }
    }
}

@Composable
private fun EqContent(s: JamesSettings) {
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
    // Same genre presets as the ViPER equalizer (its 15-band layout matches this one).
    val presets = BuiltinPresets.BUILTIN_EQ_PRESETS
    val presetNames = presets.map { stringResource(it.nameRes) }
    val gains = s.eqBands.drop(15)
    val current =
        presets.indexOfFirst { p ->
            val g = p.bands15.split(';').filter { it.isNotBlank() }.map { it.toFloat() }
            g.size == 15 && g.indices.all { i -> kotlin.math.abs(g[i] - gains[i]) < 0.01f }
        }
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        LabeledDropdown(
            label = stringResource(R.string.james_eq_preset),
            selectedValue = if (current >= 0) presetNames[current] else stringResource(R.string.james_eq_custom),
            options = presetNames,
            onOptionSelected = { i, _ ->
                val g = presets[i].bands15.split(';').filter { it.isNotBlank() }.map { it.toFloat() }
                JamesStore.update { st -> st.copy(eqEnabled = true, eqBands = st.eqBands.take(15) + g) }
            },
        )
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
private fun CompanderContent(s: JamesSettings) {
    val transforms =
        listOf(
            stringResource(R.string.james_tf_stft),
            stringResource(R.string.james_tf_wavelet),
            stringResource(R.string.james_tf_undersampling),
            stringResource(R.string.james_tf_time),
        )
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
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
private fun StereoContent(s: JamesSettings) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        ValueSlider(stringResource(R.string.james_stereo_level), s.stereoLevel, 30f..75f, "%", decimals = 0) { v ->
            JamesStore.update { it.copy(stereoLevel = v) }
        }
    }
}

@Composable
private fun CrossfeedContent(s: JamesSettings) {
    val modes =
        listOf(
            stringResource(R.string.james_cf_bs2b_weak),
            stringResource(R.string.james_cf_bs2b_strong),
            stringResource(R.string.james_cf_out_of_head),
            stringResource(R.string.james_cf_surround1),
            stringResource(R.string.james_cf_surround2),
            stringResource(R.string.james_cf_realistic),
        )
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        LabeledDropdown(
            label = stringResource(R.string.james_crossfeed_mode),
            selectedValue = modes.getOrElse(s.crossfeedMode) { modes.last() },
            options = modes,
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(crossfeedMode = i) } },
        )
    }
}

@Composable
private fun ReverbContent(s: JamesSettings) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        LabeledDropdown(
            label = stringResource(R.string.james_reverb_preset),
            selectedValue = REVERB_PRESETS.firstOrNull { it.first == s.reverbPreset }?.second ?: REVERB_PRESETS.first().second,
            options = REVERB_PRESETS.map { it.second },
            onOptionSelected = { i, _ -> JamesStore.update { it.copy(reverbPreset = REVERB_PRESETS[i].first) } },
        )
    }
}

@Composable
private fun TubeContent(s: JamesSettings) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        ValueSlider(stringResource(R.string.james_tube_drive), s.tubeDrive, -3f..12f, "dB", decimals = 1) { v ->
            JamesStore.update { it.copy(tubeDrive = v) }
        }
    }
}

@Composable
private fun ConvolverContent(
    s: JamesSettings,
    onImport: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        SharedFilePicker(
            kind = SharedFiles.Kind.KERNEL,
            current = s.convName,
            onSelect = { JamesStore.selectConvolver(it) },
            onClear = { JamesStore.clearConvolver() },
            onImport = onImport,
        )
    }
}

@Composable
private fun DdcContent(
    s: JamesSettings,
    onImport: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        SharedFilePicker(
            kind = SharedFiles.Kind.DDC,
            current = s.ddcName,
            onSelect = { JamesStore.selectDdc(it) },
            onClear = { JamesStore.clearDdc() },
            onImport = onImport,
        )
    }
}

@Composable
private fun GraphicEqContent(
    s: JamesSettings,
    onImport: () -> Unit,
) {
    var showOnline by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        FilledTonalButton(onClick = { showOnline = true }, modifier = Modifier.padding(bottom = UiDimens.Medium)) {
            Text(stringResource(R.string.autoeq_search_online))
        }
        SharedFilePicker(
            kind = SharedFiles.Kind.GRAPHIC_EQ,
            current = s.arbName,
            onSelect = { JamesStore.selectGraphicEq(it) },
            onClear = { JamesStore.clearGraphicEq() },
            onImport = onImport,
        )
    }
    if (showOnline) {
        AutoEqDialog(onDismiss = { showOnline = false })
    }
}

/** Searches the AutoEQ web service (the same one RootlessJamesDSP uses) and loads a headphone's GraphicEQ. */
@Composable
private fun AutoEqDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(RootlessPrefs.autoEqUrl(context)) }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<AutoEqClient.Entry>?>(null) }
    var partial by remember { mutableStateOf(false) }

    fun search() {
        if (query.isBlank() || busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { AutoEqClient.search(url, query) }
                results = r.entries
                partial = r.partial
            } catch (e: Exception) {
                results = null
                error = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun pick(entry: AutoEqClient.Entry) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) { AutoEqClient.fetch(url, entry.id) }
                val label = if (entry.source.isBlank()) entry.name else "${entry.name} (${entry.source})"
                JamesStore.saveGraphicEq(label, text)
                onDismiss()
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.autoeq_search_online)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.autoeq_query_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    trailingIcon = {
                        IconButton(onClick = { search() }, enabled = query.isNotBlank() && !busy) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.autoeq_search))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = UiDimens.Medium))
                }
                error?.let {
                    Text(
                        stringResource(R.string.autoeq_error, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = UiDimens.Medium),
                    )
                }
                results?.let { list ->
                    if (list.isEmpty()) {
                        Text(
                            stringResource(R.string.autoeq_no_results),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = UiDimens.Medium),
                        )
                    } else {
                        Column(
                            modifier =
                                Modifier
                                    .padding(top = UiDimens.Medium)
                                    .heightIn(max = UiDimens.DialogListMaxHeight)
                                    .verticalScroll(rememberScrollState()),
                        ) {
                            list.forEach { entry ->
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { pick(entry) }
                                            .padding(vertical = UiDimens.Medium),
                                ) {
                                    Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        entry.source,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (partial) {
                                Text(
                                    stringResource(R.string.autoeq_partial),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = UiDimens.Medium),
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        RootlessPrefs.setAutoEqUrl(context, it)
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.autoeq_url)) },
                    modifier = Modifier.fillMaxWidth().padding(top = UiDimens.Standard),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/** Lists the files of one shared folder (the DDC and Kernel folders are the same ones ViPER uses). */
@Composable
private fun SharedFilePicker(
    kind: SharedFiles.Kind,
    current: String,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
    onImport: () -> Unit,
) {
    val context = LocalContext.current
    var files by remember(kind) { mutableStateOf(SharedFiles.list(context, kind)) }
    // Files can be copied into the folder with a file manager while this screen is open.
    LaunchedEffect(kind) {
        while (true) {
            files = SharedFiles.list(context, kind)
            delay(2000)
        }
    }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val path = SharedFiles.dir(context, kind).absolutePath
    val shortPath = if (path.contains("/Android/")) "Android/" + path.substringAfter("/Android/") else path

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.james_folder_hint, shortPath),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(UiDimens.Medium),
            modifier = Modifier.padding(vertical = UiDimens.Medium),
        ) {
            FilledTonalButton(onClick = onImport) { Text(stringResource(R.string.james_import_from_storage)) }
            if (current.isNotBlank()) {
                OutlinedButton(onClick = onClear) { Text(stringResource(R.string.james_conv_clear)) }
            }
        }
        if (files.isEmpty()) {
            Text(
                stringResource(R.string.james_folder_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            files.forEach { name ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(name) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = name == current, onClick = { onSelect(name) })
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { confirmDelete = name }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            }
        }
    }

    confirmDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.james_file_delete_title)) },
            text = { Text(stringResource(R.string.james_file_delete_desc, name)) },
            confirmButton = {
                TextButton(onClick = {
                    SharedFiles.delete(context, kind, name)
                    if (name == current) onClear()
                    files = SharedFiles.list(context, kind)
                    confirmDelete = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun LiveprogContent(
    s: JamesSettings,
    onImport: () -> Unit,
) {
    val status by JamesStore.liveprog.collectAsState()
    var editing by remember { mutableStateOf(false) }
    // The script can print while it runs: keep the output box fresh while the screen is shown.
    LaunchedEffect(Unit) {
        while (true) {
            JamesStore.pollLiveprogOutput()
            delay(700)
        }
    }
    Column(modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Medium)) {
        SharedFilePicker(
            kind = SharedFiles.Kind.LIVEPROG,
            current = s.liveprogName,
            onSelect = { JamesStore.selectLiveprog(it) },
            onClear = { JamesStore.update { it.copy(liveprogEnabled = false, liveprogName = "", liveprogCode = "") } },
            onImport = onImport,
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
                    // saved into the Liveprog folder, so it also shows in the file list
                    JamesStore.saveLiveprog(s.liveprogName.ifBlank { "script.eel" }, text)
                    editing = false
                }) { Text(stringResource(R.string.james_liveprog_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_close)) }
            },
        )
    }
}

// ---- effect list (cards that open a detail screen, like RootlessJamesDSP) ------------------------

private enum class Fx(
    val title: Int,
    val desc: Int,
    val icon: ImageVector,
    val hasSwitch: Boolean = true,
) {
    OUTPUT(R.string.james_section_output, R.string.james_desc_output, Icons.Default.Tune, hasSwitch = false),
    BASS(R.string.james_section_bass, R.string.james_desc_bass, Icons.Default.Waves),
    EQ(R.string.james_section_eq, R.string.james_desc_eq, Icons.Default.Equalizer),
    COMPANDER(R.string.james_section_comp, R.string.james_desc_comp, Icons.Default.Compress),
    REVERB(R.string.james_section_reverb, R.string.james_desc_reverb, Icons.Default.GraphicEq),
    STEREO(R.string.james_section_stereo, R.string.james_desc_stereo, Icons.Default.SurroundSound),
    CROSSFEED(R.string.james_section_crossfeed, R.string.james_desc_crossfeed, Icons.Default.Headphones),
    TUBE(R.string.james_section_tube, R.string.james_desc_tube, Icons.Default.LocalFireDepartment),
    CONVOLVER(R.string.james_section_conv, R.string.james_desc_conv, Icons.Default.Memory),
    DDC(R.string.james_section_ddc, R.string.james_desc_ddc, Icons.Default.Headphones),
    GRAPHIC_EQ(R.string.james_section_arb, R.string.james_desc_arb, Icons.Default.GraphicEq),
    LIVEPROG(R.string.james_section_liveprog, R.string.james_desc_liveprog, Icons.Default.Code),
}

private class Pickers(
    val kernel: () -> Unit,
    val ddc: () -> Unit,
    val graphicEq: () -> Unit,
    val script: () -> Unit,
)

private fun isOn(
    fx: Fx,
    s: JamesSettings,
): Boolean =
    when (fx) {
        Fx.OUTPUT -> true
        Fx.BASS -> s.bassEnabled
        Fx.EQ -> s.eqEnabled
        Fx.COMPANDER -> s.compEnabled
        Fx.REVERB -> s.reverbEnabled
        Fx.STEREO -> s.stereoEnabled
        Fx.CROSSFEED -> s.crossfeedEnabled
        Fx.TUBE -> s.tubeEnabled
        Fx.CONVOLVER -> s.convEnabled
        Fx.DDC -> s.ddcEnabled
        Fx.GRAPHIC_EQ -> s.arbEnabled
        Fx.LIVEPROG -> s.liveprogEnabled
    }

private fun setOn(
    fx: Fx,
    on: Boolean,
) {
    JamesStore.update { st ->
        when (fx) {
            Fx.OUTPUT -> st
            Fx.BASS -> st.copy(bassEnabled = on)
            Fx.EQ -> st.copy(eqEnabled = on)
            Fx.COMPANDER -> st.copy(compEnabled = on)
            Fx.REVERB -> st.copy(reverbEnabled = on)
            Fx.STEREO -> st.copy(stereoEnabled = on)
            Fx.CROSSFEED -> st.copy(crossfeedEnabled = on)
            Fx.TUBE -> st.copy(tubeEnabled = on)
            // effects that need a file cannot be switched on without one
            Fx.CONVOLVER -> st.copy(convEnabled = on && st.convName.isNotBlank())
            Fx.DDC -> st.copy(ddcEnabled = on && st.ddcText.isNotBlank())
            Fx.GRAPHIC_EQ -> st.copy(arbEnabled = on && st.arbText.isNotBlank())
            Fx.LIVEPROG -> st.copy(liveprogEnabled = on && st.liveprogCode.isNotBlank())
        }
    }
}

/** Second line of a card: the loaded file for file-based effects, otherwise what the effect does. */
@Composable
private fun subtitle(
    fx: Fx,
    s: JamesSettings,
): String {
    val file =
        when (fx) {
            Fx.CONVOLVER -> s.convName
            Fx.DDC -> s.ddcName
            Fx.GRAPHIC_EQ -> s.arbName
            Fx.LIVEPROG -> s.liveprogName
            else -> ""
        }
    return when {
        file.isNotBlank() -> file
        fx == Fx.CONVOLVER || fx == Fx.DDC || fx == Fx.GRAPHIC_EQ || fx == Fx.LIVEPROG -> stringResource(R.string.james_none)
        else -> stringResource(fx.desc)
    }
}

@Composable
private fun EffectCard(
    fx: Fx,
    s: JamesSettings,
    onClick: () -> Unit,
) {
    val on = isOn(fx, s)
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = UiDimens.Standard, vertical = UiDimens.Tiny)
                .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Standard, vertical = UiDimens.Large),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                fx.icon,
                contentDescription = null,
                tint = if (on) status_active_green else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = UiDimens.Standard)) {
                Text(stringResource(fx.title), style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle(fx, s),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (fx.hasSwitch) {
                Switch(checked = on, onCheckedChange = { setOn(fx, it) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EffectDetailDialog(
    fx: Fx,
    s: JamesSettings,
    pickers: Pickers,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(fx.title)) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_close))
                            }
                        },
                        actions = {
                            if (fx.hasSwitch) {
                                Switch(
                                    checked = isOn(fx, s),
                                    onCheckedChange = { setOn(fx, it) },
                                    modifier = Modifier.padding(end = UiDimens.Standard),
                                )
                            }
                        },
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                    )
                },
            ) { paddingValues ->
                Column(modifier = Modifier.padding(paddingValues).fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text(
                        stringResource(fx.desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Large),
                    )
                    when (fx) {
                        Fx.OUTPUT -> OutputContent(s)
                        Fx.BASS -> BassContent(s)
                        Fx.EQ -> EqContent(s)
                        Fx.COMPANDER -> CompanderContent(s)
                        Fx.REVERB -> ReverbContent(s)
                        Fx.STEREO -> StereoContent(s)
                        Fx.CROSSFEED -> CrossfeedContent(s)
                        Fx.TUBE -> TubeContent(s)
                        Fx.CONVOLVER -> ConvolverContent(s, pickers.kernel)
                        Fx.DDC -> DdcContent(s, pickers.ddc)
                        Fx.GRAPHIC_EQ -> GraphicEqContent(s, pickers.graphicEq)
                        Fx.LIVEPROG -> LiveprogContent(s, pickers.script)
                    }
                    Spacer(modifier = Modifier.height(UiDimens.FabListPadding))
                }
            }
        }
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
