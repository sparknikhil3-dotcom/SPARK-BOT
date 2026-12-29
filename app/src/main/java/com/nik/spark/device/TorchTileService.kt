package com.nik.spark.device

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: pull down the notification panel on the lock screen and tap "SPARK Torch". */
class TorchTileService : TileService() {
    override fun onStartListening() { refresh() }

    override fun onClick() {
        TorchController.toggle(this)
        refresh()
    }

    private fun refresh() {
        qsTile?.apply {
            state = if (TorchController.isOn()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
}
