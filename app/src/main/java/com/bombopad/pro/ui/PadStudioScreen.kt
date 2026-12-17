package com.bombopad.pro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bombopad.pro.model.KitPreset
import com.bombopad.pro.model.PadConfig
import com.bombopad.pro.model.StreamConfig

/**
 * Interfaz minimalista inspirada en pads electrónicos de estudio (matriz 3x2 + barra superior de acento):
 * negro mate, tiras LED sutiles por pad, selector de instrumento y envío de audio PCM a la PC.
 */
@Composable
fun PadStudioScreen(
    currentPreset: KitPreset,
    pads: List<PadConfig>,
    streamConfig: StreamConfig,
    hapticEnabled: Boolean,
    onSelectPreset: (KitPreset) -> Unit,
    onPadHit: (PadConfig, Float) -> Unit,
    onUpdateStream: (StreamConfig) -> Unit,
    onToggleHaptic: (Boolean) -> Unit
) {
    var showPcModal by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var lastHitLabel by remember { mutableStateOf("48 kHz · 16-bit PCM") }

    val topPads = pads.take(3)
    val mainPads = pads.drop(3).take(6)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF14171D), Color(0xFF0B0D10))
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Barra superior minimalista tipo consola
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KitPreset.entries.forEach { preset ->
                        val selected = preset == currentPreset
                        Surface(
                            color = if (selected) Color(0xFF232834) else Color(0xFF12151B),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (selected) Color(0xFF38BDF8).copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelectPreset(preset)
                                    lastHitLabel = preset.title
                                }
                        ) {
                            Text(
                                text = preset.title,
                                color = if (selected) Color.White else Color(0xFF8E96A8),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Visor LCD monocromático compacto + PC audio + ajuste
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xFF1A221E),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, Color(0xFF2A3830), RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = lastHitLabel,
                                color = Color(0xFFBBF7D0),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = if (streamConfig.enabled) Color(0xFF0EA5E9).copy(alpha = 0.22f) else Color(0xFF161A22),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (streamConfig.enabled) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { showPcModal = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiTethering,
                                contentDescription = "Audio a PC",
                                tint = if (streamConfig.enabled) Color(0xFF38BDF8) else Color(0xFF9CA3AF),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (streamConfig.enabled) "PC ON" else "PC Audio",
                                color = if (streamConfig.enabled) Color(0xFF38BDF8) else Color(0xFFD1D5DB),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    IconButton(
                        onClick = { showSettingsModal = true },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF161A22))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ajustes",
                            tint = Color(0xFF9CA3AF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Fila superior de 3 pads slim (como los sub-pads superiores del controlador)
            if (topPads.size == 3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    topPads.forEach { pad ->
                        RubberPad(
                            pad = pad,
                            isSlim = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onHit = { vel ->
                                lastHitLabel = pad.label
                                onPadHit(pad, vel)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Matriz principal de 6 pads de goma mate (3 columnas x 2 filas)
            val rows = mainPads.chunked(3)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rows.forEach { rowPads ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPads.forEach { pad ->
                            RubberPad(
                                pad = pad,
                                isSlim = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                onHit = { vel ->
                                    lastHitLabel = pad.label
                                    onPadHit(pad, vel)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPcModal) {
        PcStreamDialog(
            config = streamConfig,
            onDismiss = { showPcModal = false },
            onSave = { updated ->
                onUpdateStream(updated)
                showPcModal = false
            }
        )
    }

    if (showSettingsModal) {
        AlertDialog(
            onDismissRequest = { showSettingsModal = false },
            containerColor = Color(0xFF141820),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFD1D5DB),
            title = { Text("Ajustes de Pad", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vibración al golpear")
                    Switch(checked = hapticEnabled, onCheckedChange = onToggleHaptic)
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsModal = false }) { Text("Listo") }
            }
        )
    }
}

@Composable
private fun RubberPad(
    pad: PadConfig,
    isSlim: Boolean,
    modifier: Modifier = Modifier,
    onHit: (Float) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.972f else 1f,
        animationSpec = tween(durationMillis = 55),
        label = "padScale"
    )
    val ledColor = Color(pad.ledColorHex)

    Box(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(if (isSlim) 12.dp else 16.dp))
            .background(
                if (pressed) Color(0xFF232730) else Color(0xFF171A20)
            )
            .border(
                width = 1.dp,
                color = if (pressed) ledColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.07f),
                shape = RoundedCornerShape(if (isSlim) 12.dp else 16.dp)
            )
            .pointerInput(pad.index) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val now = System.currentTimeMillis()
                    val delta = (now - lastTapMs).coerceAtLeast(40L)
                    lastTapMs = now
                    val velocity = if (delta < 180L) 0.96f else if (delta < 360L) 0.78f else 0.62f
                    pressed = true
                    onHit(velocity)
                    down.consume()
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
            .padding(horizontal = 12.dp, vertical = if (isSlim) 6.dp else 12.dp)
    ) {
        // Barra LED superior sutil como los pads electrónicos
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.55f)
                .height(if (pressed) 4.dp else 2.dp)
                .clip(CircleShape)
                .background(ledColor.copy(alpha = if (pressed) 1f else 0.55f))
        )

        if (isSlim) {
            Text(
                text = pad.label,
                color = Color(0xFFE5E7EB),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                Text(
                    text = pad.label,
                    color = Color(0xFFF3F4F6),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pad.shortRole,
                    color = Color(0xFF8E96A8),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PcStreamDialog(
    config: StreamConfig,
    onDismiss: () -> Unit,
    onSave: (StreamConfig) -> Unit
) {
    var hostInput by remember { mutableStateOf(config.host) }
    var portInput by remember { mutableStateOf(config.port.toString()) }
    var enabledInput by remember { mutableStateOf(config.enabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141820),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD1D5DB),
        title = { Text("Enviar audio PCM a la PC", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Envía el audio en vivo (48 kHz · 16-bit · Mono) a tu PC para grabar en DAW o usar como entrada.",
                    fontSize = 12.sp,
                    color = Color(0xFF9CA3AF)
                )
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text("IP de la PC (ej: 192.168.0.15)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Puerto UDP") },
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Activar envío a PC")
                    Switch(checked = enabledInput, onCheckedChange = { enabledInput = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = portInput.toIntOrNull() ?: 9090
                    onSave(StreamConfig(host = hostInput.trim(), port = p, enabled = enabledInput && hostInput.isNotBlank()))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
