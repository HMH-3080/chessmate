package chess.ui

import java.awt.GraphicsEnvironment
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.math.exp
import kotlin.math.sin

/** Game events that make a noise. */
enum class SoundEvent(val durationSeconds: Float) {
    MOVE(0.11f),
    CAPTURE(0.16f),
    CASTLE(0.24f),
    CHECK(0.32f),
    PROMOTE(0.30f),
    GAME_END(0.62f),
    DRAW(0.50f),
}

/**
 * Tiny synthesised sound effects — no audio files to ship.
 *
 * Everything is generated as 16-bit PCM at load time and pushed to one persistent output line on a
 * single daemon thread, so playback never blocks the UI and sounds never overlap each other. If the
 * platform has no usable audio device (CI, headless machines) playback quietly disables itself.
 */
object Sounds {

    private const val RATE = 44_100

    private val format = AudioFormat(RATE.toFloat(), 16, 1, true, false)
    private val cache = ConcurrentHashMap<SoundEvent, ByteArray>()
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "chess-sound").apply { isDaemon = true }
    }

    @Volatile
    private var line: SourceDataLine? = null

    @Volatile
    private var usable = true

    /** Silenced for tests, screenshot runs and headless environments. */
    private val muted: Boolean
        get() = System.getProperty("chess.noSound") != null || GraphicsEnvironment.isHeadless()

    fun play(event: SoundEvent, enabled: Boolean) {
        if (!enabled || muted || !usable) return
        worker.execute { playNow(event) }
    }

    private fun playNow(event: SoundEvent) {
        try {
            val pcm = cache.getOrPut(event) { synthesize(event) }
            val output = line ?: openLine() ?: return
            output.write(pcm, 0, pcm.size)
        } catch (_: Throwable) {
            // A missing or busy audio device must never take the game down.
            usable = false
            line = null
        }
    }

    private fun openLine(): SourceDataLine? = try {
        val output = AudioSystem.getSourceDataLine(format)
        output.open(format, (RATE * 0.4f).toInt() * 2)
        output.start()
        output.also { line = it }
    } catch (_: Throwable) {
        usable = false
        null
    }

    // ------------------------------------------------------------------ synthesis

    internal fun synthesize(event: SoundEvent): ByteArray {
        val frames = (event.durationSeconds * RATE).toInt()
        val buffer = FloatArray(frames)

        when (event) {
            // Chess pieces on a wooden board: a soft knock plus a short transient.
            SoundEvent.MOVE -> {
                knock(buffer, 0f, 192f, 0.42f, 40f, 0.10f)
                transient(buffer, 0f, 0.34f, 70f)
            }
            // Deliberately duller and heavier than a quiet move.
            SoundEvent.CAPTURE -> {
                knock(buffer, 0f, 138f, 0.52f, 30f, 0.14f)
                transient(buffer, 0f, 0.55f, 52f)
                knock(buffer, 0.012f, 235f, 0.18f, 65f, 0.08f)
            }
            SoundEvent.CASTLE -> {
                knock(buffer, 0f, 192f, 0.38f, 40f, 0.09f)
                transient(buffer, 0f, 0.30f, 70f)
                knock(buffer, 0.085f, 172f, 0.34f, 40f, 0.09f)
                transient(buffer, 0.085f, 0.26f, 70f)
            }
            // Rising two-note alert.
            SoundEvent.CHECK -> {
                tone(buffer, 0f, 587.33f, 0.26f, 13f, 0.13f)
                tone(buffer, 0.10f, 880f, 0.24f, 10f, 0.20f)
            }
            // Quick major arpeggio for a promotion.
            SoundEvent.PROMOTE -> {
                val notes = floatArrayOf(523.25f, 659.25f, 783.99f)
                notes.forEachIndexed { index, freq ->
                    tone(buffer, index * 0.055f, freq, 0.22f, 12f, 0.17f)
                }
            }
            // Warm descending cadence: the game is over.
            SoundEvent.GAME_END -> {
                val notes = floatArrayOf(783.99f, 659.25f, 523.25f, 392f)
                notes.forEachIndexed { index, freq ->
                    tone(buffer, index * 0.10f, freq, 0.24f, 7f, 0.30f)
                }
            }
            // Muted, unresolved pair for a draw.
            SoundEvent.DRAW -> {
                tone(buffer, 0f, 440f, 0.20f, 9f, 0.22f)
                tone(buffer, 0.13f, 415.30f, 0.18f, 8f, 0.28f)
            }
        }

        soften(buffer)
        return toPcm16(buffer)
    }

    /** A decaying low sine with a touch of second harmonic — the "wooden" part of a move. */
    private fun knock(
        buffer: FloatArray,
        startSeconds: Float,
        frequency: Float,
        amplitude: Float,
        decay: Float,
        lengthSeconds: Float,
    ) {
        val start = (startSeconds * RATE).toInt()
        val count = (lengthSeconds * RATE).toInt()
        for (i in 0 until count) {
            val index = start + i
            if (index !in buffer.indices) break
            val t = i.toFloat() / RATE
            val envelope = attack(t) * exp(-decay * t)
            val wave = sin(TWO_PI * frequency * t) + 0.28f * sin(2 * TWO_PI * frequency * t)
            buffer[index] += amplitude * envelope * wave
        }
    }

    /** A short filtered noise burst for the attack of a knock. */
    private fun transient(buffer: FloatArray, startSeconds: Float, amplitude: Float, decay: Float) {
        val start = (startSeconds * RATE).toInt()
        val count = (0.035f * RATE).toInt()
        val random = Random(0x5EED_1234)
        var previous = 0f
        for (i in 0 until count) {
            val index = start + i
            if (index !in buffer.indices) break
            val t = i.toFloat() / RATE
            val white = random.nextFloat() * 2f - 1f
            previous += 0.55f * (white - previous)
            buffer[index] += amplitude * 0.55f * attack(t) * exp(-decay * t) * previous
        }
    }

    private fun tone(
        buffer: FloatArray,
        startSeconds: Float,
        frequency: Float,
        amplitude: Float,
        decay: Float,
        lengthSeconds: Float,
    ) {
        val start = (startSeconds * RATE).toInt()
        val count = (lengthSeconds * RATE).toInt()
        for (i in 0 until count) {
            val index = start + i
            if (index !in buffer.indices) break
            val t = i.toFloat() / RATE
            val envelope = attack(t) * exp(-decay * t)
            val wave = sin(TWO_PI * frequency * t) + 0.22f * sin(TWO_PI * frequency * 2f * t)
            buffer[index] += amplitude * envelope * wave
        }
    }

    private fun attack(t: Float): Float = (t / 0.004f).coerceAtMost(1f)

    /** One-pole low pass; removes the harsh edge of raw noise and sines. */
    private fun soften(buffer: FloatArray) {
        var previous = 0f
        for (i in buffer.indices) {
            previous += 0.62f * (buffer[i] - previous)
            buffer[i] = previous
        }
    }

    private fun toPcm16(buffer: FloatArray): ByteArray {
        val peak = buffer.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
        val gain = if (peak > 0.0001f) 0.85f / peak else 0f

        val bytes = ByteArray(buffer.size * 2)
        val fade = (0.004f * RATE).toInt().coerceAtLeast(1)
        for (i in buffer.indices) {
            val edge = minOf(i, buffer.size - 1 - i).coerceAtLeast(0)
            val fadeGain = if (edge < fade) edge.toFloat() / fade else 1f
            val sample = (buffer[i] * gain * fadeGain).coerceIn(-1f, 1f)
            val value = (sample * Short.MAX_VALUE).toInt()
            bytes[i * 2] = (value and 0xFF).toByte()
            bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    private const val TWO_PI = 6.2831855f
}
