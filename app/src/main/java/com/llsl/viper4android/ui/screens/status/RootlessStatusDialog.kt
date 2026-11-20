package com.llsl.viper4android.ui.screens.status

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.llsl.viper4android.R
import com.llsl.viper4android.rootless.AudioPolicyDump
import com.llsl.viper4android.rootless.PipelineState
import com.llsl.viper4android.rootless.RootlessController
import com.llsl.viper4android.rootless.RootlessPrefs
import com.llsl.viper4android.rootless.ShizukuHelper
import com.llsl.viper4android.rootless.james.ChainOrder
import com.llsl.viper4android.rootless.james.JamesStore
import com.llsl.viper4android.rootless.james.LocalJamesEngine
import com.llsl.viper4android.ui.components.ActionRow
import com.llsl.viper4android.ui.components.DialogCard
import com.llsl.viper4android.ui.components.DialogSectionLabel
import com.llsl.viper4android.ui.components.InfoRow
import com.llsl.viper4android.ui.components.LabeledDropdown
import com.llsl.viper4android.ui.components.LabeledSwitch
import com.llsl.viper4android.ui.components.RowDivider
import com.llsl.viper4android.ui.components.UiDimens
import kotlinx.coroutines.delay
import kotlin.concurrent.thread

/** What is running, what it needs, and which apps are being processed. */
@Composable
fun RootlessStatusDialog(
    viperOn: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val capture by PipelineState.capture.collectAsState()
    val shizuku by ShizukuHelper.status.collectAsState()
    val james by JamesStore.settings.collectAsState()
    val result by ShizukuHelper.lastResult.collectAsState()

    // Shizuku can start/stop while the dialog is open, and the DUMP grant can change.
    LaunchedEffect(Unit) {
        while (true) {
            ShizukuHelper.refresh()
            delay(1000)
        }
    }

    val grantedMsg = stringResource(R.string.shizuku_result_granted)
    val partialMsg = stringResource(R.string.shizuku_result_partial)
    val failedMsg = stringResource(R.string.shizuku_result_failed)
    val deniedMsg = stringResource(R.string.shizuku_result_denied_permanently)
    LaunchedEffect(result) {
        val m =
            when (result) {
                "granted" -> grantedMsg
                "partial" -> partialMsg
                "failed" -> failedMsg
                "denied_permanently" -> deniedMsg
                else -> null
            }
        if (m != null) Toast.makeText(context, m, Toast.LENGTH_LONG).show()
    }

    AlertDialog(
        modifier = Modifier.fillMaxWidth(0.9f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.menu_status))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                // ---- engines -------------------------------------------------------------
                DialogSectionLabel(label = stringResource(R.string.status_section_engines))
                DialogCard {
                    InfoRow(
                        label = stringResource(R.string.status_engine_viper),
                        value = stringResource(if (viperOn) R.string.status_on else R.string.status_off),
                    )
                    RowDivider()
                    InfoRow(
                        label = stringResource(R.string.status_engine_james),
                        value =
                            stringResource(
                                when {
                                    !LocalJamesEngine.available -> R.string.status_unavailable
                                    james.enabled -> R.string.status_on
                                    else -> R.string.status_off
                                },
                            ),
                    )
                }
                OrderPicker(james.order) { order -> JamesStore.update { it.copy(order = order) } }

                // ---- use together with the stand-alone JamesDSP app ---------------------------------
                DialogSectionLabel(label = stringResource(R.string.status_section_chain))
                ChainSection(context, capture.chainState)

                // ---- capture ---------------------------------------------------------------
                DialogSectionLabel(label = stringResource(R.string.status_section_capture))
                DialogCard {
                    InfoRow(
                        label = stringResource(R.string.status_capture_state),
                        value = stringResource(if (capture.running) R.string.status_active else R.string.status_inactive),
                    )
                    RowDivider()
                    InfoRow(
                        label = stringResource(R.string.status_capture_rate),
                        value = if (capture.sampleRate > 0) "${capture.sampleRate} Hz" else stringResource(R.string.status_unknown),
                    )
                    RowDivider()
                    InfoRow(
                        label = stringResource(R.string.status_capture_buffer),
                        value =
                            if (capture.bufferFrames > 0) {
                                stringResource(
                                    R.string.status_buffer_option,
                                    capture.bufferFrames,
                                    bufferMs(capture.bufferFrames, capture.sampleRate),
                                )
                            } else {
                                stringResource(R.string.status_unknown)
                            },
                    )
                    RowDivider()
                    InfoRow(
                        label = stringResource(R.string.status_silence_originals),
                        value =
                            stringResource(
                                if (capture.dumpAvailable && AudioPolicyDump.canRead(context)) {
                                    R.string.status_silence_ok
                                } else {
                                    R.string.status_silence_missing
                                },
                            ),
                    )
                }
                BufferPicker(context)
                DialogCard {
                    ActionRow(
                        label = stringResource(R.string.status_restart_capture),
                        subtitle = stringResource(R.string.status_restart_capture_desc),
                        icon = Icons.Default.Refresh,
                        onClick = { RootlessController.restart(context) },
                    )
                }

                // ---- Shizuku -----------------------------------------------------------------
                DialogSectionLabel(label = stringResource(R.string.status_section_access))
                DialogCard {
                    InfoRow(
                        label = stringResource(R.string.status_shizuku),
                        value = stringResource(shizukuStatusText(shizuku)),
                    )
                    RowDivider()
                    ShizukuAction(context, shizuku)
                }

                // ---- sessions ------------------------------------------------------------------
                DialogSectionLabel(label = stringResource(R.string.status_section_sessions))
                if (capture.sessions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.status_sessions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = UiDimens.XSmall, vertical = UiDimens.Medium),
                    )
                } else {
                    DialogCard {
                        capture.sessions.forEachIndexed { index, row ->
                            if (index > 0) RowDivider()
                            InfoRow(
                                label = appLabel(context, row.packageName),
                                value =
                                    stringResource(
                                        when {
                                            row.excluded && !row.captureAllowed -> R.string.status_session_blocked
                                            row.excluded -> R.string.status_session_excluded
                                            row.muted -> R.string.status_session_processed
                                            else -> R.string.status_session_unmuted
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun ChainSection(
    context: Context,
    state: Int,
) {
    var enabled by remember { mutableStateOf(RootlessPrefs.chainEnabled(context)) }
    var pkg by remember { mutableStateOf(RootlessPrefs.chainPackage(context)) }
    DialogCard {
        LabeledSwitch(
            label = stringResource(R.string.status_chain_label),
            subtitle = stringResource(R.string.status_chain_desc),
            checked = enabled,
            onCheckedChange = {
                enabled = it
                RootlessPrefs.setChainEnabled(context, it)
            },
        )
        if (enabled) {
            OutlinedTextField(
                value = pkg,
                onValueChange = {
                    pkg = it
                    RootlessPrefs.setChainPackage(context, it)
                },
                singleLine = true,
                label = { Text(stringResource(R.string.status_chain_package)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Medium),
            )
            Text(
                text =
                    stringResource(
                        when (state) {
                            PipelineState.CHAIN_ACTIVE -> R.string.status_chain_active
                            PipelineState.CHAIN_BLOCKED -> R.string.status_chain_blocked
                            else -> R.string.status_chain_waiting
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (state == PipelineState.CHAIN_BLOCKED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.padding(UiDimens.Medium),
            )
        }
    }
}

@Composable
private fun OrderPicker(
    order: ChainOrder,
    onChange: (ChainOrder) -> Unit,
) {
    val labels =
        listOf(
            stringResource(R.string.status_order_james_first),
            stringResource(R.string.status_order_viper_first),
        )
    LabeledDropdown(
        label = stringResource(R.string.status_chain_order),
        selectedValue = labels[if (order == ChainOrder.JAMES_FIRST) 0 else 1],
        options = labels,
        onOptionSelected = { i, _ -> onChange(if (i == 0) ChainOrder.JAMES_FIRST else ChainOrder.VIPER_FIRST) },
    )
}

@Composable
private fun BufferPicker(context: Context) {
    val options = RootlessPrefs.BUFFER_OPTIONS
    var current by remember { mutableIntStateOf(RootlessPrefs.bufferFrames(context)) }
    val rate = PipelineState.sampleRate
    val labels = options.map { stringResource(R.string.status_buffer_option, it, bufferMs(it, rate)) }
    LabeledDropdown(
        label = stringResource(R.string.status_buffer_label),
        selectedValue = labels[options.indexOf(current).coerceAtLeast(0)],
        options = labels,
        onOptionSelected = { i, _ ->
            current = options[i]
            RootlessPrefs.setBufferFrames(context, options[i])
        },
    )
    Text(
        text = stringResource(R.string.status_buffer_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = UiDimens.XSmall, end = UiDimens.XSmall, bottom = UiDimens.Medium),
    )
}

@Composable
private fun ShizukuAction(
    context: Context,
    status: ShizukuHelper.Status,
) {
    when (status) {
        ShizukuHelper.Status.NOT_INSTALLED ->
            ActionRow(
                label = stringResource(R.string.shizuku_action_get),
                subtitle = stringResource(R.string.shizuku_action_get_desc),
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )

        ShizukuHelper.Status.NOT_RUNNING ->
            ActionRow(
                label = stringResource(R.string.shizuku_action_open),
                subtitle = stringResource(R.string.shizuku_action_open_desc),
                onClick = {
                    context.packageManager
                        .getLaunchIntentForPackage("moe.shizuku.privileged.api")
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ?.let { runCatching { context.startActivity(it) } }
                },
            )

        ShizukuHelper.Status.NEEDS_PERMISSION ->
            ActionRow(
                label = stringResource(R.string.shizuku_action_allow),
                subtitle = stringResource(R.string.shizuku_action_allow_desc),
                onClick = { ShizukuHelper.requestPermission() },
            )

        ShizukuHelper.Status.READY ->
            ActionRow(
                label = stringResource(R.string.shizuku_action_grant),
                subtitle = stringResource(R.string.shizuku_action_grant_desc),
                onClick = { thread(name = "shizuku-grant") { ShizukuHelper.grantPermissions(context) } },
            )
    }
}

internal fun shizukuStatusText(status: ShizukuHelper.Status): Int =
    when (status) {
        ShizukuHelper.Status.NOT_INSTALLED -> R.string.shizuku_not_installed
        ShizukuHelper.Status.NOT_RUNNING -> R.string.shizuku_not_running
        ShizukuHelper.Status.NEEDS_PERMISSION -> R.string.shizuku_needs_permission
        ShizukuHelper.Status.READY -> R.string.shizuku_ready
    }

private fun bufferMs(
    frames: Int,
    rate: Int,
): Int = (frames * 1000L / (if (rate > 0) rate else 48000)).toInt()

private fun appLabel(
    context: Context,
    pkg: String,
): String =
    runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
