package app.siansa.playback

import app.siansa.data.AppJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Song ends heard off their grid go to Siansa Beats to be fixed once (0.80, the owner, 5 Dec). */
class GridReportsTest {
    private val outro = BeatEnd(bpm = 125.7, beatMs = 351_900.0, barMs = 351_900.0, rhythm = 1f, steady = 1f)
    private val intro = BeatEnd(bpm = 125.7, beatMs = 500.0, barMs = 500.0, rhythm = 1f, steady = 1f)

    @Test fun onlyAnEndHeardOffItsGridIsReported() {
        // The owner's mix, 5 Dec: Music People's kicks +33 ms over 68, Skyfall's +0 over 17.
        val reports = GridReports.of("music-people", GridCheck.Side(68, 33), outro, "skyfall", GridCheck.Side(17, 0), intro)
        assertEquals(listOf(GridReports.Report("music-people", "skyfall", "outro", 33, 68, 351_900.0)), reports)
        // Both off: each at its own end, the other as its partner.
        val both = GridReports.of("a", GridCheck.Side(11, -23), outro, "b", GridCheck.Side(16, 28), intro)
        assertEquals(listOf("a" to "outro", "b" to "intro"), both.map { it.id to it.end })
        assertEquals("a", both[1].partner)
        // Too few kicks to tell, within 20 ms, or no song: nothing.
        assertTrue(GridReports.of("a", GridCheck.Side(3, 40), outro, "b", GridCheck.Side(20, 15), intro).isEmpty())
        assertTrue(GridReports.of(null, GridCheck.Side(68, 33), outro, "b", GridCheck.Side(0, null), intro).isEmpty())
    }

    @Test fun theBodyIsWhatSiansaBeatsTakes() {
        val body = AppJson.parseToJsonElement(
            GridReports.body(listOf(GridReports.Report("music-people", "skyfall", "outro", 33, 68, 351_900.0))),
        ) as JsonObject
        val report = body["reports"]!!.jsonArray.single().jsonObject
        assertEquals("music-people", report["id"]!!.jsonPrimitive.content)
        assertEquals("skyfall", report["partner"]!!.jsonPrimitive.content)
        assertEquals("outro", report["end"]!!.jsonPrimitive.content)
        assertEquals("33", report["off_ms"]!!.jsonPrimitive.content)
        assertEquals("68", report["kicks"]!!.jsonPrimitive.content)
        assertEquals(351_900.0, report["beat_ms"]!!.jsonPrimitive.content.toDouble(), 0.0)
        // The ids also on top, so the request names the server they're on.
        assertEquals(listOf("music-people", "skyfall"), body["song_ids"]!!.jsonArray.map { it.jsonPrimitive.content })
    }
}
