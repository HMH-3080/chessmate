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
    MOVE(0.13f),
    CAPTURE(0.17f),
    CASTLE(0.22f),
    CHECK(0.32f),
    PROMOTE(0.30f),
    GAME_END(0.62f),
    DRAW(0.50f),
}

/**
 * Tiny synthesised sound effects — no audio files to ship.
 *
 * The dominant ingredient is a short high-passed noise click with a little pitched body under it.
 * That matters: a purely low "wooden knock" (around 190 Hz) is inaudible on laptop and small
 * desktop speakers, so the move sound sits mostly above 1 kHz where speakers can actually reproduce
 * it.
 *
 * Playback goes through one persistent output line on a single daemon thread, so it never blocks the
 * UI and effects queue instead of overlapping. An unusable audio device disables sound rather than
 * throwing, and the failure is reported through [lastError] so the UI can say why.
 */
object Sounds {

    private const val DEFAULT_RATE = 44_100

    private val cache = ConcurrentHashMap<Long, ByteArray>()
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "chess-sound").apply { isDaemon = true }
    }

    @Volatile
    private var line: SourceDataLine? = null

    @Volatile
    private var rate: Int = DEFAULT_RATE

    @Volatile
    private var retryAtMillis: Long = 0L

    @Volatile
    private var reportedFailure = false

    /** Human-readable reason the last playback attempt failed, or null after a success. */
    @Volatile
    var lastError: String? = null
        private set

    /** The last event the UI asked for, regardless of whether it was muted. Used by tests. */
    @Volatile
    internal var lastRequested: SoundEvent? = null
        private set

    internal fun resetRequestTracking() {
        lastRequested = null
    }

    /** Silenced for tests, screenshot runs and headless environments. */
    private val muted: Boolean
        get() = System.getProperty("chess.noSound") != null || GraphicsEnvironment.isHeadless()

    fun play(event: SoundEvent, enabled: Boolean) {
        lastRequested = event
        if (!enabled || muted) return
        if (System.currentTimeMillis() < retryAtMillis) return
        worker.execute { playNow(event) }
    }

    /**
     * Plays immediately on the calling thread. Also used by the settings "test" button, which is
     * why it deliberately ignores [muted] — it is an explicit request from the user.
     */
    internal fun playNow(event: SoundEvent): Boolean {
        return try {
            val output = line ?: openLine() ?: return false
            val pcm = cache.getOrPut(event.name.lowercase().hashCode().toLong() + rate) {
                synthesize(event, rate)
            }
            output.write(pcm, 0, pcm.size)
            lastError = null
            reportedFailure = false
            retryAtMillis = 0L
            true
        } catch (throwable: Throwable) {
            fail(throwable)
            false
        }
    }

    private fun fail(throwable: Throwable) {
        lastError = throwable::class.simpleName + ": " + (throwable.message ?: "audio unavailable")
        retryAtMillis = System.currentTimeMillis() + 3_000
        runCatching { line?.close() }
        line = null
        if (!reportedFailure) {
            reportedFailure = true
            System.err.println("Chessmate: sound disabled — ${lastError}")
        }
    }

    /**
     * Opens one line and keeps it started. Falls back to 48 kHz when 44.1 kHz is refused, in which
     * case buffers are re-rendered at the new rate.
     */
    private fun openLine(): SourceDataLine? {
        for (candidate in intArrayOf(44_100, 48_000)) {
            val format = AudioFormat(candidate.toFloat(), 16, 1, true, false)
            try {
                val output = AudioSystem.getSourceDataLine(format)
                output.open(format)
                output.start()
                if (rate != candidate) {
                    rate = candidate
                    cache.clear()
                }
                return output.also { line = it }
            } catch (throwable: Throwable) {
                fail(throwable)
            }
        }
        return null
    }

    // ------------------------------------------------------------------ synthesis

    internal fun synthesize(event: SoundEvent, sampleRate: Int = DEFAULT_RATE): ByteArray {
        val frames = (event.durationSeconds * sampleRate).toInt()
        val buffer = FloatArray(frames)

        when (event) {
            SoundEvent.MOVE -> {
                click(buffer, sampleRate, 0f, 1.5f, 130f)
                tone(buffer, sampleRate, 0f, 640f, 0.26f, 45f, 0.07f)
                tone(buffer, sampleRate, 0.006f, 208f, 0.13f, 55f, 0.06f)
            }
            SoundEvent.CAPTURE -> {
                // Lower and weightier than a quiet move, but still clicky.
                click(buffer, sampleRate, 0f, 1.6f, 100f)
                tone(buffer, sampleRate, 0f, 380f, 0.36f, 34f, 0.10f)
                tone(buffer, sampleRate, 0.010f, 150f, 0.24f, 40f, 0.09f)
            }
            SoundEvent.CASTLE -> {
                click(buffer, sampleRate, 0f, 1.3f, 130f)
                tone(buffer, sampleRate, 0f, 496f, 0.22f, 45f, 0.07f)
                click(buffer, sampleRate, 0.075f, 1.2f, 130f)
                tone(buffer, sampleRate, 0.075f, 440f, 0.20f, 45f, 0.07f)
            }
            SoundEvent.CHECK -> {
                click(buffer, sampleRate, 0f, 0.6f, 220f)
                tone(buffer, sampleRate, 0f, 587.33f, 0.30f, 13f, 0.13f)
                tone(buffer, sampleRate, 0.10f, 880f, 0.28f, 10f, 0.20f)
            }
            SoundEvent.PROMOTE -> {
                click(buffer, sampleRate, 0f, 0.55f, 240f)
                val notes = floatArrayOf(523.25f, 659.25f, 783.99f)
                notes.forEachIndexed { index, frequency ->
                    tone(buffer, sampleRate, index * 0.055f, frequency, 0.26f, 12f, 0.17f)
                }
            }
            SoundEvent.GAME_END -> {
                val notes = floatArrayOf(783.99f, 659.25f, 523.25f, 392f)
                notes.forEachIndexed { index, frequency ->
                    tone(buffer, sampleRate, index * 0.10f, frequency, 0.28f, 7f, 0.30f)
                }
            }
            SoundEvent.DRAW -> {
                tone(buffer, sampleRate, 0f, 440f, 0.24f, 9f, 0.22f)
                tone(buffer, sampleRate, 0.13f, 415.30f, 0.22f, 8f, 0.28f)
            }
        }

        soften(buffer)
        return toPcm16(buffer)
    }

    /**
     * The "wooden" part of a move: a short burst of noise with the lows removed, so the energy lands
     * where small speakers can reproduce it.
     */
    private fun click(
        buffer: FloatArray,
        sampleRate: Int,
        startSeconds: Float,
        amplitude: Float,
        decay: Float,
    ) {
        val start = (startSeconds * sampleRate).toInt()
        val count = (0.05f * sampleRate).toInt()
        val random = Random(0xC11C_0001)
        var lowPassed = 0f
        var smoothedTop = 0f
        for (i in 0 until count) {
            val index = start + i
            if (index !in buffer.indices) break
            val t = i.toFloat() / sampleRate
            val white = random.nextFloat() * 2f - 1f
            lowPassed += 0.32f * (white - lowPassed)
            val high = white - lowPassed
            // Roll the very top off so the click reads as wood rather than hiss.
            smoothedTop += 0.45f * (high - smoothedTop)
            buffer[index] += amplitude * attack(t) * exp(-decay * t) * smoothedTop
        }
    }

    private fun tone(
        buffer: FloatArray,
        sampleRate: Int,
        startSeconds: Float,
        frequency: Float,
        amplitude: Float,
        decay: Float,
        lengthSeconds: Float,
    ) {
        val start = (startSeconds * sampleRate).toInt()
        val count = (lengthSeconds * sampleRate).toInt()
        for (i in 0 until count) {
            val index = start + i
            if (index !in buffer.indices) break
            val t = i.toFloat() / sampleRate
            val envelope = attack(t) * exp(-decay * t)
            val wave = sin(TWO_PI * frequency * t) + 0.22f * sin(TWO_PI * frequency * 2f * t)
            buffer[index] += amplitude * envelope * wave
        }
    }

    private fun attack(t: Float): Float = (t / 0.003f).coerceAtMost(1f)

    /** Gentle low pass to take the edge off the noise, applied to the mix. */
    private fun soften(buffer: FloatArray) {
        var previous = 0f
        for (i in buffer.indices) {
            previous += 0.55f * (buffer[i] - previous)
            buffer[i] = previous
        }
    }

    private fun toPcm16(buffer: FloatArray): ByteArray {
        val peak = buffer.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
        val gain = if (peak > 0.0001f) 0.9f / peak else 0f

        val bytes = ByteArray(buffer.size * 2)
        val fade = (0.003f * DEFAULT_RATE).toInt().coerceAtLeast(1)
        for (i in buffer.indices) {
            val edge = minOf(i, buffer.size - 1 - i)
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
