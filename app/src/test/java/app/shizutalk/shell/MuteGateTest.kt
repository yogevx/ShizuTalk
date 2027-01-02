package app.shizutalk.shell

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuteGateTest {
    private fun frame(value: Short = 10_000) = ShortArray(960) { value }

    @Test
    fun unmutedFramesAreLeftAlone() {
        val gate = MuteGate({ false })
        val f = frame()
        assertFalse(gate.apply(f, 0))
        assertArrayEquals(frame(), f)
    }

    @Test
    fun aMutedSideFadesOutThenStaysSilent() {
        var muted = false
        val gate = MuteGate({ muted })
        gate.apply(frame(), 0)
        muted = true
        val first = frame()
        assertTrue(gate.apply(first, 100))
        assertEquals(10_000 * 959 / 960, first.first().toInt())
        assertEquals(0, first.last().toInt())
        assertTrue(first.toList().zipWithNext().all { (a, b) -> b <= a })
        val next = frame()
        assertTrue(gate.apply(next, 120))
        assertTrue(next.all { it.toInt() == 0 })
    }

    @Test
    fun unmutingFadesBackIn() {
        var muted = true
        val gate = MuteGate({ muted })
        gate.apply(frame(), 0)
        muted = false
        val back = frame()
        assertFalse(gate.apply(back, 100))
        assertEquals(0, back.first().toInt())
        assertTrue(back.toList().zipWithNext().all { (a, b) -> b >= a })
        val after = frame()
        gate.apply(after, 120)
        assertArrayEquals(frame(), after)
    }

    @Test
    fun theStateIsReadAtMostOncePerInterval() {
        var reads = 0
        val gate = MuteGate({ reads++; false })
        for (ms in 0L until 1_000L step 20) gate.apply(frame(), ms)
        assertEquals(10, reads)
    }

    @Test
    fun aFailedReadCountsAsNotMuted() {
        val gate = MuteGate({ throw IllegalStateException("audio service gone") })
        val f = frame()
        assertFalse(gate.apply(f, 0))
        assertArrayEquals(frame(), f)
        assertTrue(gate.unreadable)
    }

    @Test
    fun aReadThatWorksAgainIsUsed() {
        var fails = true
        val gate = MuteGate({ if (fails) throw IllegalStateException("audio service gone") else true })
        gate.apply(frame(), 0)
        fails = false
        assertTrue(gate.apply(frame(), 100))
        assertFalse(gate.unreadable)
    }

    @Test
    fun aChangeIsSeenOnlyAtTheNextRead() {
        var muted = false
        val gate = MuteGate({ muted })
        gate.apply(frame(), 0)
        muted = true
        val early = frame()
        assertFalse(gate.apply(early, 80))
        assertArrayEquals(frame(), early)
        assertTrue(gate.apply(frame(), 100))
    }
}
