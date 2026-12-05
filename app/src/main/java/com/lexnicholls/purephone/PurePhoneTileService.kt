package com.lexnicholls.purephone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.lexnicholls.purephone.data.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PurePhoneTileService : TileService() {

    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)

    private lateinit var appSettings: AppSettings

    override fun onCreate() {
        super.onCreate()
        appSettings = AppSettings(applicationContext)
    }

    override fun onDestroy() {
        super.onDestroy()
        job.cancel()
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTileAppearance()
    }

    override fun onClick() {
        super.onClick()

        scope.launch {
            val now = System.currentTimeMillis()
            val isActive = appSettings.isActive.first()
            var pausedUntil = appSettings.pausedUntilTimestamp.first()
            var pauseDuration = appSettings.pauseDurationMinutes.first()

            if (pausedUntil > 0L && now >= pausedUntil) {
                appSettings.setPausedUntilTimestamp(0L)
                appSettings.setPauseDurationMinutes(0)
                pausedUntil = 0L
                pauseDuration = 0
            }

            val isPaused = isActive && pausedUntil > now

            when {
                !isActive -> {
                    appSettings.setIsActive(true)
                    appSettings.setPauseDurationMinutes(0)
                    appSettings.setPausedUntilTimestamp(0L)
                }
                !isPaused -> {
                    appSettings.setIsActive(true)
                    appSettings.setPauseDurationMinutes(30)
                    appSettings.setPausedUntilTimestamp(now + (30 * 60 * 1000L))
                }
                pauseDuration == 30 -> {
                    appSettings.setIsActive(true)
                    appSettings.setPauseDurationMinutes(60)
                    appSettings.setPausedUntilTimestamp(now + (60 * 60 * 1000L))
                }
                pauseDuration == 60 -> {
                    appSettings.setIsActive(true)
                    appSettings.setPauseDurationMinutes(120)
                    appSettings.setPausedUntilTimestamp(now + (120 * 60 * 1000L))
                }
                else -> {
                    appSettings.setIsActive(false)
                    appSettings.setPauseDurationMinutes(0)
                    appSettings.setPausedUntilTimestamp(0L)
                }
            }

            updateTileAppearance()
        }
    }

    private fun updateTileAppearance() {
        val tile = qsTile ?: return

        scope.launch {
            val now = System.currentTimeMillis()
            val isActive = appSettings.isActive.first()
            var pausedUntil = appSettings.pausedUntilTimestamp.first()
            var pauseDuration = appSettings.pauseDurationMinutes.first()

            if (pausedUntil > 0L && now >= pausedUntil) {
                appSettings.setPausedUntilTimestamp(0L)
                appSettings.setPauseDurationMinutes(0)
                pausedUntil = 0L
                pauseDuration = 0
            }

            val isPaused = isActive && pausedUntil > now

            val subtitleText: String
            val icon: Icon

            when {
                !isActive -> {
                    tile.state = Tile.STATE_INACTIVE
                    subtitleText = "Apagado"
                    icon = Icon.createWithResource(this@PurePhoneTileService, R.drawable.shield_24)
                }
                isPaused -> {
                    tile.state = Tile.STATE_ACTIVE
                    when (pauseDuration) {
                        30 -> {
                            subtitleText = "Pausa 30m"
                            icon = createShieldWithTextIcon(this@PurePhoneTileService, "30")
                        }
                        60 -> {
                            subtitleText = "Pausa 1h"
                            icon = createShieldWithTextIcon(this@PurePhoneTileService, "1")
                        }
                        120 -> {
                            subtitleText = "Pausa 2h"
                            icon = createShieldWithTextIcon(this@PurePhoneTileService, "2")
                        }
                        else -> {
                            subtitleText = "Pausa"
                            icon = createShieldWithTextIcon(this@PurePhoneTileService, "P")
                        }
                    }
                }
                else -> {
                    tile.state = Tile.STATE_ACTIVE
                    subtitleText = "Activo"
                    icon = Icon.createWithResource(this@PurePhoneTileService, R.drawable.shield_lock_24)
                }
            }

            tile.label = "PurePhone"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = subtitleText
            } else {
                tile.label = "PurePhone ($subtitleText)"
            }
            tile.icon = icon

            tile.updateTile()
        }
    }

    companion object {
        fun createShieldWithTextIcon(context: Context, text: String): Icon {
            val sizePx = 96
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val drawable = ContextCompat.getDrawable(context, R.drawable.shield_24)?.mutate()
            drawable?.let {
                DrawableCompat.setTint(it, Color.WHITE)
                it.setBounds(0, 0, sizePx, sizePx)
                it.draw(canvas)
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.DEFAULT_BOLD
                textSize = if (text.length > 1) 32f else 42f
                textAlign = Paint.Align.CENTER
            }

            val x = sizePx / 2f
            val y = (sizePx / 2f) - ((paint.descent() + paint.ascent()) / 2f) + 2f
            canvas.drawText(text, x, y, paint)

            return Icon.createWithBitmap(bitmap)
        }
    }
}
