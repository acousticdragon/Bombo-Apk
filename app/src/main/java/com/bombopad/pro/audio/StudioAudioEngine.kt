package com.bombopad.pro.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.bombopad.pro.model.KitPreset
import com.bombopad.pro.model.PadConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.random.Random

/**
 * Motor de audio PCM de 48 kHz / 16-bit / Mono con mezcla en tiempo real,
 * round-robin multi-velocidad, afinación por pad, salida local de baja latencia
 * y envío UDP PCM directo a la PC / DAW en red local.
 */
class StudioAudioEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        const val SAMPLE_RATE = 48000
        private const val MIX_BLOCK_SAMPLES = 96 // 2 ms por bloque a 48 kHz para latencia mínima
    }

    private data class ActiveVoice(
        val pcm: ShortArray,
        var pos: Int,
        val gain: Float
    )

    private val sampleBank = HashMap<String, ShortArray>()
    private val activeVoices = ArrayList<ActiveVoice>(32)
    private val voicesLock = Any()

    @Volatile
    private var streamTargetHost: String? = null
    @Volatile
    private var streamTargetPort: Int = 9090
    @Volatile
    private var streamEnabled: Boolean = false

    private var udpSocket: DatagramSocket? = null
    private var mixJob: Job? = null
    private var audioTrack: AudioTrack? = null

    fun presetsCatalog(): Map<KitPreset, List<PadConfig>> = mapOf(
        KitPreset.BOMBO_LEGUERO to listOf(
            PadConfig(0, "Parche", "Centro cuero", "leguero_parche", 0xFF38BDF8),
            PadConfig(1, "Grave", "Tronco ceibo", "leguero_grave", 0xFF6366F1),
            PadConfig(2, "Aro", "Madera dura", "leguero_aro", 0xFFF59E0B),
            PadConfig(3, "Chacarera", "Apagado / snap", "leguero_choke", 0xFF10B981),
            PadConfig(4, "Parche Agudo", "Tensión alta", "leguero_parche", 0xFF38BDF8, pitchSemitones = 3.5f),
            PadConfig(5, "Aro Grave", "Borde profundo", "leguero_aro", 0xFFF59E0B, pitchSemitones = -4f),
            PadConfig(6, "Chasquido", "Golpe seco", "leguero_choke", 0xFF10B981, pitchSemitones = 2f),
            PadConfig(7, "Sub Ceibo", "Profundidad", "leguero_grave", 0xFF6366F1, pitchSemitones = -3f),
            PadConfig(8, "Redoble", "Doble golpe", "leguero_parche", 0xFFA855F7, pitchSemitones = 1.5f)
        ),
        KitPreset.CAJON_PERUANO to listOf(
            PadConfig(0, "Grave Centro", "Sub madera", "cajon_grave", 0xFF6366F1),
            PadConfig(1, "Agudo Borde", "Slap seco", "cajon_agudo", 0xFF38BDF8),
            PadConfig(2, "Sub Profundo", "Baja frecuencia", "cajon_grave", 0xFF8B5CF6, pitchSemitones = -2.5f),
            PadConfig(3, "Brillo Tapa", "Ataque filo", "cajon_agudo", 0xFF10B981, pitchSemitones = 3f),
            PadConfig(4, "Clave", "Madera", "clave", 0xFFF59E0B),
            PadConfig(5, "Shaker", "Granos", "shaker", 0xFF34D399),
            PadConfig(6, "Grave Medio", "Cuerpo", "cajon_grave", 0xFF6366F1, pitchSemitones = 2f),
            PadConfig(7, "Agudo Suave", "Fantasma", "cajon_agudo", 0xFF38BDF8, pitchSemitones = -1.5f, gain = 0.75f),
            PadConfig(8, "Aro Seco", "Percusión", "leguero_aro", 0xFFF59E0B)
        ),
        KitPreset.DRUM_KIT to listOf(
            PadConfig(0, "Kick", "Bombo 22\"", "kick", 0xFF6366F1),
            PadConfig(1, "Snare", "Caja 14\"", "snare", 0xFF38BDF8),
            PadConfig(2, "Hi-Hat", "Cerrado", "hihat_closed", 0xFFF59E0B),
            PadConfig(3, "Open Hat", "Abierto", "hihat_open", 0xFF34D399),
            PadConfig(4, "Tom Alto", "Tom 10\"", "tom_high", 0xFF8B5CF6),
            PadConfig(5, "Floor Tom", "Chancha 16\"", "tom_floor", 0xFF3B82F6),
            PadConfig(6, "Rimshot", "Aro", "leguero_aro", 0xFFF59E0B),
            PadConfig(7, "Shaker", "Textura", "shaker", 0xFF10B981),
            PadConfig(8, "Clave", "Pulso", "clave", 0xFFEC4899)
        ),
        KitPreset.LATIN_PERCUSSION to listOf(
            PadConfig(0, "Conga", "Abierta", "conga", 0xFF10B981),
            PadConfig(1, "Bongó", "Macho agudo", "bongo", 0xFF38BDF8),
            PadConfig(2, "Clave", "2-3 / 3-2", "clave", 0xFFF59E0B),
            PadConfig(3, "Shaker", "Maraca / shaker", "shaker", 0xFF34D399),
            PadConfig(4, "Conga Grave", "Tumbadora", "conga", 0xFF6366F1, pitchSemitones = -3.5f),
            PadConfig(5, "Bongó Grave", "Hembra", "bongo", 0xFF8B5CF6, pitchSemitones = -3f),
            PadConfig(6, "Aro", "Cáscara", "leguero_aro", 0xFFF59E0B),
            PadConfig(7, "Grave", "Bombo base", "leguero_grave", 0xFF3B82F6),
            PadConfig(8, "Chacarera", "Folclore", "leguero_choke", 0xFFEC4899)
        )
    )

    fun start() {
        if (mixJob?.isActive == true) return
        loadAllSamples()

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(MIX_BLOCK_SAMPLES * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        audioTrack = track

        mixJob = scope.launch(Dispatchers.IO) {
            val accum = FloatArray(MIX_BLOCK_SAMPLES)
            val outShorts = ShortArray(MIX_BLOCK_SAMPLES)
            val outBytes = ByteArray(MIX_BLOCK_SAMPLES * 2)

            while (isActive) {
                accum.fill(0f)
                synchronized(voicesLock) {
                    val it = activeVoices.iterator()
                    while (it.hasNext()) {
                        val v = it.next()
                        val remaining = v.pcm.size - v.pos
                        if (remaining <= 0) {
                            it.remove()
                            continue
                        }
                        val n = minOf(MIX_BLOCK_SAMPLES, remaining)
                        for (i in 0 until n) {
                            accum[i] += v.pcm[v.pos + i] * v.gain
                        }
                        v.pos += n
                        if (v.pos >= v.pcm.size) {
                            it.remove()
                        }
                    }
                }

                for (i in 0 until MIX_BLOCK_SAMPLES) {
                    val clamped = accum[i].coerceIn(-32767f, 32767f).toInt().toShort()
                    outShorts[i] = clamped
                    outBytes[i * 2] = (clamped.toInt() and 0xFF).toByte()
                    outBytes[i * 2 + 1] = ((clamped.toInt() ushr 8) and 0xFF).toByte()
                }

                runCatching { track.write(outShorts, 0, MIX_BLOCK_SAMPLES) }

                val host = streamTargetHost
                if (streamEnabled && !host.isNullOrBlank()) {
                    sendUdpPcm(host, streamTargetPort, outBytes)
                }
            }
        }
    }

    fun stop() {
        mixJob?.cancel()
        mixJob = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
        runCatching { udpSocket?.close() }
        udpSocket = null
    }

    fun configurePcStream(host: String, port: Int, enabled: Boolean) {
        streamTargetHost = host.trim().takeIf { it.isNotEmpty() }
        streamTargetPort = port.coerceIn(1024, 65535)
        streamEnabled = enabled && (streamTargetHost != null)
        if (streamEnabled && udpSocket == null) {
            runCatching { udpSocket = DatagramSocket() }
        }
    }

    fun triggerPad(pad: PadConfig, velocity: Float = 0.85f) {
        val tier = when {
            velocity < 0.48f -> "soft"
            velocity < 0.78f -> "med"
            else -> "hard"
        }
        val baseKey = "${pad.samplePrefix}_$tier"
        val raw = sampleBank[baseKey] ?: sampleBank["${pad.samplePrefix}_med"] ?: return
        val pitched = if (kotlin.math.abs(pad.pitchSemitones) > 0.05f) {
            resampleSemitones(raw, pad.pitchSemitones)
        } else {
            raw
        }
        val velScale = (0.35f + 0.65f * velocity.coerceIn(0.15f, 1f)) * pad.gain
        val jitter = Random.nextFloat() * 0.04f - 0.02f
        synchronized(voicesLock) {
            if (activeVoices.size >= 24) {
                activeVoices.removeAt(0)
            }
            activeVoices.add(ActiveVoice(pitched, 0, (velScale + jitter).coerceAtLeast(0.05f)))
        }
    }

    private fun resampleSemitones(src: ShortArray, semitones: Float): ShortArray {
        val ratio = 2.0.pow(semitones / 12.0).toFloat()
        val outLen = (src.size / ratio).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, src.size - 1)
            val idx1 = (idx0 + 1).coerceAtMost(src.size - 1)
            val frac = pos - idx0
            val s0 = src[idx0].toFloat()
            val s1 = src[idx1].toFloat()
            out[i] = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun sendUdpPcm(host: String, port: Int, pcmBytes: ByteArray) {
        runCatching {
            val sock = udpSocket ?: DatagramSocket().also { udpSocket = it }
            // Header 'BPP1' (4 bytes) + seq/flags (4 bytes) + 16-bit LE PCM samples
            val buf = ByteBuffer.allocate(8 + pcmBytes.size).order(ByteOrder.BIG_ENDIAN)
            buf.put("BPP1".toByteArray(Charsets.US_ASCII))
            buf.putInt(pcmBytes.size)
            buf.put(pcmBytes)
            val arr = buf.array()
            val pkt = DatagramPacket(arr, arr.size, InetAddress.getByName(host), port)
            sock.send(pkt)
        }
    }

    private fun loadAllSamples() {
        if (sampleBank.isNotEmpty()) return
        runCatching {
            val files = context.assets.list("samples") ?: return
            for (name in files) {
                if (!name.endsWith(".wav")) continue
                context.assets.open("samples/$name").use { stream ->
                    val pcm = decodeWavMono16(stream)
                    if (pcm != null && pcm.isNotEmpty()) {
                        sampleBank[name.removeSuffix(".wav")] = pcm
                    }
                }
            }
        }
    }

    private fun decodeWavMono16(stream: InputStream): ShortArray? {
        val baos = ByteArrayOutputStream()
        val tmp = ByteArray(8192)
        while (true) {
            val r = stream.read(tmp)
            if (r <= 0) break
            baos.write(tmp, 0, r)
        }
        val bytes = baos.toByteArray()
        if (bytes.size <= 44) return null
        val pcmData = bytes.copyOfRange(44, bytes.size)
        val count = pcmData.size / 2
        val out = ShortArray(count)
        val bb = ByteBuffer.wrap(pcmData).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            out[i] = bb.short
        }
        return out
    }
}
