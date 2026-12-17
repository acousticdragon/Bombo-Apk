package com.bombopad.pro

import android.content.Context
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.bombopad.pro.audio.StudioAudioEngine
import com.bombopad.pro.model.KitPreset
import com.bombopad.pro.model.StreamConfig
import com.bombopad.pro.ui.PadStudioScreen
import com.bombopad.pro.ui.theme.BomboPadTheme

class MainActivity : ComponentActivity() {

    private val audioEngine by lazy { StudioAudioEngine(applicationContext, lifecycleScope) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        audioEngine.start()

        val prefs = getSharedPreferences("bombopad_prefs", Context.MODE_PRIVATE)
        val presets = audioEngine.presetsCatalog()

        setContent {
            var currentPreset by remember {
                val savedId = prefs.getString("preset_id", KitPreset.BOMBO_LEGUERO.id)
                mutableStateOf(KitPreset.entries.firstOrNull { it.id == savedId } ?: KitPreset.BOMBO_LEGUERO)
            }
            var streamConfig by remember {
                mutableStateOf(
                    StreamConfig(
                        host = prefs.getString("pc_host", "") ?: "",
                        port = prefs.getInt("pc_port", 9090),
                        enabled = prefs.getBoolean("pc_enabled", false)
                    )
                )
            }
            var hapticEnabled by remember {
                mutableStateOf(prefs.getBoolean("haptic_enabled", true))
            }

            audioEngine.configurePcStream(streamConfig.host, streamConfig.port, streamConfig.enabled)

            BomboPadTheme {
                PadStudioScreen(
                    currentPreset = currentPreset,
                    pads = presets[currentPreset] ?: presets.getValue(KitPreset.BOMBO_LEGUERO),
                    streamConfig = streamConfig,
                    hapticEnabled = hapticEnabled,
                    onSelectPreset = { nextPreset ->
                        currentPreset = nextPreset
                        prefs.edit().putString("preset_id", nextPreset.id).apply()
                    },
                    onPadHit = { pad, velocity ->
                        if (hapticEnabled) {
                            runCatching {
                                window.decorView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                        }
                        audioEngine.triggerPad(pad, velocity)
                    },
                    onUpdateStream = { updated ->
                        streamConfig = updated
                        prefs.edit()
                            .putString("pc_host", updated.host)
                            .putInt("pc_port", updated.port)
                            .putBoolean("pc_enabled", updated.enabled)
                            .apply()
                        audioEngine.configurePcStream(updated.host, updated.port, updated.enabled)
                    },
                    onToggleHaptic = { enabled ->
                        hapticEnabled = enabled
                        prefs.edit().putBoolean("haptic_enabled", enabled).apply()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        audioEngine.stop()
    }
}
