package com.example.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.data.EmaaRuntimeState
import com.example.model.EngineStatus

/**
 * Quick Settings Tile for toggling Emaa.
 * When starting from STOPPED, launches MainActivity with EXTRA_AUTO_START so Android 14+
 * camera/microphone foreground service starts cleanly from a visible Activity.
 */
class EmaaTileService : TileService() {

    companion object {
        fun requestTileSync(context: Context) {
            try {
                requestListeningState(context, ComponentName(context, EmaaTileService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileVisual()
    }

    override fun onClick() {
        super.onClick()
        when (EmaaRuntimeState.engineStatus.value) {
            EngineStatus.STOPPED -> {
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_AUTO_START, true)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = PendingIntent.getActivity(
                        this,
                        204,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pi)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(launchIntent)
                }
            }
            EngineStatus.ACTIVE, EngineStatus.WAITING_FOR_APP -> {
                EmaaForegroundService.sendAction(this, EmaaForegroundService.ACTION_PAUSE)
            }
            EngineStatus.PAUSED -> {
                EmaaForegroundService.sendAction(this, EmaaForegroundService.ACTION_RESUME)
            }
        }
        syncTileVisual()
    }

    private fun syncTileVisual() {
        val tile = qsTile ?: return
        val status = EmaaRuntimeState.engineStatus.value
        tile.state = when (status) {
            EngineStatus.ACTIVE, EngineStatus.WAITING_FOR_APP -> Tile.STATE_ACTIVE
            EngineStatus.PAUSED, EngineStatus.STOPPED -> Tile.STATE_INACTIVE
        }
        tile.label = "إيماء"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (status) {
                EngineStatus.ACTIVE -> "يعمل الآن"
                EngineStatus.WAITING_FOR_APP -> "بانتظار تطبيق"
                EngineStatus.PAUSED -> "متوقف مؤقتاً"
                EngineStatus.STOPPED -> "متوقف"
            }
        }
        tile.updateTile()
    }
}
