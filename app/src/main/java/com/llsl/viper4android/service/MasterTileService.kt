package com.llsl.viper4android.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.llsl.viper4android.data.repository.ViperRepository
import com.llsl.viper4android.rootless.RootlessController
import com.llsl.viper4android.rootless.james.JamesStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Quick Settings tiles. [MasterTileService] switches ViPER and JamesDSP together; [ViperTileService] and
 * [JamesTileService] switch one engine each.
 */
abstract class EngineTileService : TileService() {
    @Inject
    lateinit var repository: ViperRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    protected abstract val usesViper: Boolean
    protected abstract val usesJames: Boolean

    private suspend fun viperOn(): Boolean = repository.getBooleanPreference(ViperRepository.PREF_MASTER_ENABLE).first()

    private fun jamesOn(): Boolean {
        JamesStore.init(applicationContext)
        return JamesStore.settings.value.enabled
    }

    /** On when any engine this tile controls is on. */
    private suspend fun isOn(): Boolean = (usesViper && viperOn()) || (usesJames && jamesOn())

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { render(isOn()) }
    }

    override fun onClick() {
        super.onClick()
        val next = (qsTile?.state != Tile.STATE_ACTIVE)
        render(next)
        if (next) RootlessController.allowPromptNotification()
        scope.launch {
            if (usesViper) {
                repository.setBooleanPreference(ViperRepository.PREF_MASTER_ENABLE, next)
                ViperService.toggleMaster(this@EngineTileService, next)
            }
            if (usesJames) {
                JamesStore.init(applicationContext)
                JamesStore.update { it.copy(enabled = next) }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render(enabled: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}

@AndroidEntryPoint
class MasterTileService : EngineTileService() {
    override val usesViper = true
    override val usesJames = true
}

@AndroidEntryPoint
class ViperTileService : EngineTileService() {
    override val usesViper = true
    override val usesJames = false
}

@AndroidEntryPoint
class JamesTileService : EngineTileService() {
    override val usesViper = false
    override val usesJames = true
}
