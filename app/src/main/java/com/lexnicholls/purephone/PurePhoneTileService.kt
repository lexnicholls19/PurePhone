package com.lexnicholls.purephone

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lexnicholls.purephone.data.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PurePhoneTileService : TileService() {

    // Creamos un scope para poder ejecutar funciones asíncronas (como leer y guardar en AppSettings)
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)

    private lateinit var appSettings: AppSettings

    override fun onCreate() {
        super.onCreate()
        // Inicializamos tu clase de preferencias pasando el contexto del servicio
        appSettings = AppSettings(applicationContext)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Limpiamos las corrutinas si el servicio se destruye
        job.cancel()
    }

    override fun onStartListening() {
        super.onStartListening()
        // Se llama cada vez que el panel de ajustes rápidos se hace visible
        updateTileAppearance()
    }

    override fun onClick() {
        super.onClick()

        scope.launch {
            // Leemos el estado actual directamente de tu clase AppSettings
            val currentState = appSettings.isActive.first()

            // Invertimos el estado (Toggle)
            val newState = !currentState

            // Guardamos el nuevo estado (esto también actualizará tu MainScreen automáticamente)
            appSettings.setIsActive(newState)

            // Actualizamos la interfaz del botón
            updateTileAppearance()
        }
    }

    private fun updateTileAppearance() {
        val tile = qsTile ?: return

        scope.launch {
            // Leemos el valor más reciente
            val isActive = appSettings.isActive.first()

            if (isActive) {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Bloqueo Activo"
                // Usamos tu icono de candado cerrado
                tile.icon = Icon.createWithResource(this@PurePhoneTileService, R.drawable.shield_lock_24)
            } else {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "Bloqueo Inactivo"
                // Usamos tu icono normal
                tile.icon = Icon.createWithResource(this@PurePhoneTileService, R.drawable.shield_24)
            }

            // Aplicamos los cambios visuales al Tile
            tile.updateTile()
        }
    }
}