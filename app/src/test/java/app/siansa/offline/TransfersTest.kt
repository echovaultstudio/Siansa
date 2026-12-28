package app.siansa.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The speed shown while songs and books download. */
class TransfersTest {
    private var now = 1_000L
    private val transfers = Transfers { now }

    /** [seconds] of [bytesASecond] for each of [keys], ten pieces a second. */
    private fun come(seconds: Int, bytesASecond: Int, vararg keys: String) = repeat(seconds * 10) {
        now += 100
        keys.forEach { transfers.got(it, bytesASecond / 10) }
    }

    private fun near(expected: Long, actual: Long?) = assertEquals(expected.toDouble(), actual!!.toDouble(), expected * 0.1)

    @Test fun eachHasItsOwnSpeedAndTogetherTheyAddUp() {
        transfers.begin("a")
        transfers.begin("b")
        come(10, 1_000_000, "a", "b")
        near(1_000_000, transfers.speed("a"))
        near(1_000_000, transfers.speed("b"))
        near(2_000_000, transfers.speed())
    }

    @Test fun oneThatJustBeganSaysNothingYetThenItsSpeedSoFar() {
        transfers.begin("a")
        assertNull(transfers.speed("a"))
        come(1, 1_000_000, "a")
        near(1_000_000, transfers.speed("a"))
    }

    @Test fun oneThatStallsFallsToNothing() {
        transfers.begin("a")
        come(5, 1_000_000, "a")
        now += Transfers.WINDOW_MS + 1
        assertEquals(0L, transfers.speed("a"))
        assertEquals(0L, transfers.speed())
    }

    @Test fun songAfterSongTheSpeedOfAllStays() {
        repeat(6) { n ->
            transfers.begin("$n")
            come(1, 1_000_000, "$n")
            transfers.begin("${n + 1}")
            transfers.ended("$n")
        }
        near(1_000_000, transfers.speed())
    }

    @Test fun withNoneOnItsWayThereIsNoSpeed() {
        transfers.begin("a")
        come(2, 1_000_000, "a")
        transfers.ended("a")
        transfers.got("a", 5)
        assertNull(transfers.speed("a"))
        assertNull(transfers.speed())
    }

    @Test fun theLogSaysSizeTimeAndSpeed() = assertEquals("58.0 MB in 5.3 s, 10.9 MB/s", Transfers.described(58L * 1_048_576, 5_300))
}
