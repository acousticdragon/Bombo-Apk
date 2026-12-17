package com.bombopad.pro.model

enum class KitPreset(
    val id: String,
    val title: String,
    val subtitle: String
) {
    BOMBO_LEGUERO("bombo_leguero", "Bombo Leguero", "Parche, grave, aro y chacarera"),
    CAJON_PERUANO("cajon_peruano", "Caja Peruana", "Sub grave, madera, slap y agudos"),
    DRUM_KIT("drum_kit", "Batería Acústica", "Bombo, caja, hi-hat, toms y platos"),
    LATIN_PERCUSSION("latin_perc", "Percusión Latina", "Conga, bongó, clave y shaker")
}

data class PadConfig(
    val index: Int,
    val label: String,
    val shortRole: String,
    val samplePrefix: String,
    val ledColorHex: Long,
    val pitchSemitones: Float = 0f,
    val gain: Float = 1.0f
)

data class StreamConfig(
    val host: String = "",
    val port: Int = 9090,
    val enabled: Boolean = false
)
