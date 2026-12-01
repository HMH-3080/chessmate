package chess.ui

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SoundTest {

    private fun peakAmplitude(pcm: ByteArray): Int {
        var peak = 0
        var index = 0
        while (index + 1 < pcm.size) {
            val sample = (pcm[index].toInt() and 0xFF) or (pcm[index + 1].toInt() shl 8)
            peak = maxOf(peak, abs(sample))
            index += 2
        }
        return peak
    }

    @Test
    fun `every effect synthesises audible 16 bit pcm`() {
        SoundEvent.entries.forEach { event ->
            val pcm = Sounds.synthesize(event)
            val expectedBytes = (event.durationSeconds * 44_100).toInt() * 2
            assertEquals(expectedBytes, pcm.size, "${event.name} length")
            assertEquals(0, pcm.size % 2, "${event.name} must be whole samples")
            assertTrue(peakAmplitude(pcm) > 2_000, "${event.name} is silent")
        }
    }

    @Test
    fun `effects differ from each other`() {
        val distinct = SoundEvent.entries.map { Sounds.synthesize(it).toList() }.distinct()
        assertEquals(SoundEvent.entries.size, distinct.size)
    }
}
