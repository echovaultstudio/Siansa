package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The one place a cover's colour is found and made into paint ([CoverPaint]). */
class CoverPaintTest {
    /** A picture of [parts]: how many pixels of each colour. */
    private fun picture(vararg parts: Pair<Int, Long>): IntArray = parts.flatMap { (n, c) -> List(n) { c.toInt() } }.toIntArray()
    private fun near(expected: Long, c: Color, by: Double = 14.0) =
        assertTrue("$c, ${CoverPaint.hueOf(c)} for ${CoverPaint.hueOf(Color(expected))}", !CoverPaint.isGrey(c) && CoverPaint.hueApart(CoverPaint.hueOf(c), CoverPaint.hueOf(Color(expected))) <= by)

    // ---- the colour of a picture ----

    @Test fun theColourSeenMostIsTaken() {
        near(0xFF2A5AB8, CoverPaint.read(picture(7000 to 0xFF2A5AB8, 3000 to 0xFFB83A2A)).main)
        // A nearly black cover's own tint can't be seen: its lively title is the colour, not the black.
        near(0xFFD2141E, CoverPaint.read(picture(9400 to 0xFF06161C, 600 to 0xFFD2141E)).main)
        // Pale, but all over it.
        near(0xFFF0D2DA, CoverPaint.read(picture(10000 to 0xFFF0D2DA)).main)
        near(0xFF0C1838, CoverPaint.read(picture(10000 to 0xFF0C1838)).main)
    }

    @Test fun aPictureWithHardlyAnyColourIsGrey() {
        val grey = mapOf(
            "nearly black" to picture(10000 to 0xFF06161C),
            "black and white" to picture(5000 to 0xFFFFFFFF, 5000 to 0xFF000000),
            "a face on grey" to picture(8000 to 0xFF303030, 2000 to 0xFFB89A8C),
            // Document One, Machine Learning: light greys with a cool tint.
            "cool greys" to picture(2700 to 0xFFB8BCC4, 2100 to 0xFF6B6D75, 2000 to 0xFFB0B0B9, 1700 to 0xFF232323, 1500 to 0xFF47484A),
            // MORE D4TA: black and white, with stripes of three colours. One of them would be a guess (issue #1027).
            "stripes" to picture(6300 to 0xFF1E1E1E, 450 to 0xFFA3938E, 2100 to 0xFFD0D0D0, 300 to 0xFF24272D, 280 to 0xFF536A94, 240 to 0xFF6B3F3B, 170 to 0xFF8EBC82, 160 to 0xFF191919),
        )
        for ((name, p) in grey) assertTrue("$name: ${CoverPaint.read(p).main}", CoverPaint.isGrey(CoverPaint.read(p).main))
    }

    @Test fun aSmallYellowTitleIsYellowNotKhaki() {
        // Piano Drum & Bass: black and grey, a bright yellow title (issue #1027).
        val c = CoverPaint.read(picture(6700 to 0xFF000000, 2000 to 0xFF6E7174, 1030 to 0xFF3A3C3D, 150 to 0xFFE8E21E, 120 to 0xFFC1C069)).main
        near(0xFFE8E21E, c)
    }

    @Test fun aSepiaCoverIsTanNotItsRedLights() {
        // UKF Drum and Bass 2026: sepia, with a little bright red from the police lights (issue #994).
        near(0xFF947D72, CoverPaint.read(picture(2000 to 0xFF151413, 2000 to 0xFF292421, 2000 to 0xFFAD998D, 1900 to 0xFF947D72, 1800 to 0xFF6D5851, 300 to 0xFFD23A2A)).main, by = 20.0)
    }

    /** Dark teal and black, with bright yellow: not a black and white cover. The teal is seen most, and the yellow is kept beside it. */
    @Test fun aDullColourBesideALivelyOneIsNotGrey() {
        val read = CoverPaint.read(picture(4200 to 0xFF2D434E, 3800 to 0xFF0A0A0A, 800 to 0xFFF2F2EE, 1200 to 0xFFE5DC23))
        near(0xFF2D434E, read.main)
        assertTrue("${read.others}", read.others.any { CoverPaint.hueApart(CoverPaint.hueOf(it), CoverPaint.hueOf(Color(0xFFE5DC23))) < 14 })
        // A logo's worth of it doesn't: that picture is grey, as it was.
        assertTrue(CoverPaint.isGrey(CoverPaint.read(picture(4200 to 0xFF2D434E, 4600 to 0xFF0A0A0A, 800 to 0xFFF2F2EE, 400 to 0xFFE5DC23)).main))
    }

    /** Cool greys hardly anyone sees as blue, with a good part of red: the red is the colour. */
    @Test fun aFaintTintLeavesTheColourToTheLivelyOne() {
        near(0xFFB2162E, CoverPaint.read(picture(5000 to 0xFFD9DFEA, 3800 to 0xFF101010, 1200 to 0xFFB2162E)).main)
    }

    @Test fun theOtherColoursAreUnlikeTheMainOne() {
        val read = CoverPaint.read(picture(5000 to 0xFF2F8C96, 3000 to 0xFFC8506A, 1900 to 0xFFE0A560, 100 to 0xFF00FF00))
        assertTrue(read.others.isNotEmpty() && read.others.size <= CoverTones.OTHERS)
        for (o in read.others) assertTrue("$o", CoverPaint.hueApart(CoverPaint.hueOf(o), CoverPaint.hueOf(read.main)) > 14)
    }

    /** A photo's second colour is in many near shades, each a small part of it. */
    @Test fun aSecondColourInManyShadesCounts() {
        val shades = (0 until 200).map { i -> CoverPaint.at(Color(0xFFB87A3A), 40.0 + i % 20, 30.0 + i / 20) }.map { it.copy(alpha = 1f) }
        val sky = (0 until 400).map { i -> CoverPaint.at(Color(0xFF4F8BAD), 45.0 + i % 25, 30.0 + i / 25) }
        val read = CoverPaint.read((shades + sky).flatMap { c -> List(16) { c } }.map { c -> c.toArgb() }.toIntArray())
        near(0xFF4F8BAD, read.main)
        assertTrue("${read.others}", read.others.any { CoverPaint.hueApart(CoverPaint.hueOf(it), CoverPaint.hueOf(Color(0xFFB87A3A))) < 15 })
    }

    @Test fun aPictureIsAlwaysReadTheSame() {
        val p = picture(3000 to 0xFF2F8C96, 3000 to 0xFFC8506A, 2000 to 0xFFE0A560, 2000 to 0xFF303848)
        assertEquals(CoverPaint.read(p), CoverPaint.read(p))
    }

    @Test fun nothingToReadIsNoColour() {
        assertEquals(CoverTones.UNREADABLE, CoverPaint.read(IntArray(0)))
        assertEquals(CoverTones.UNREADABLE, CoverPaint.read(IntArray(50)))
    }

    // ---- paint ----

    private val covers = (0 until 360 step 15).map { Color.hsl(it.toFloat(), 0.8f, 0.5f) } +
        listOf(0xFF0F2347, 0xFFE9E1CF, 0xFFFFE600, 0xFF263238, 0xFFF8BBD0).map { Color(it) }
    private val greys = listOf(Color.Black, Color.White, Color(0xFF7F7F7F))

    private val strengths = listOf(0, 35, 70, 100).map { CardStrength.of(it) }

    /** What the whole engine is for: a yellow card is as bright as a blue one. */
    @Test fun everyColourIsAsBrightAsEveryOther() {
        val cards = strengths.flatMap { s -> listOf<(Color) -> Color>({ CoverPaint.card(it, strength = s).first }, { CoverPaint.card(it, strength = s).second }) }
        for (paint in cards + CoverPaint::page + CoverPaint::bar) {
            val tones = covers.map { CoverPaint.toneOf(paint(it)) }
            assertTrue("${tones.min()} to ${tones.max()}", tones.max() - tones.min() < 1.0)
        }
    }

    @Test fun whiteWordsReadOnAllOfThemTheSmallOnesToo() {
        for (c in covers + greys) for (fill in strengths.flatMap { CoverPaint.card(c, strength = it).toList() } + CoverPaint.page(c) + CoverPaint.bar(c)) {
            assertTrue("$c: ${whiteContrast(fill)}", whiteContrast(fill) >= 4.5f)
        }
    }

    @Test fun aColourKeepsItsHueAndAGreyStaysGrey() {
        for (c in covers) for (p in listOf(CoverPaint.page(c), CoverPaint.card(c).second, CoverPaint.bar(c))) {
            assertTrue("$c gave $p", CoverPaint.hueApart(CoverPaint.hueOf(c), CoverPaint.hueOf(p)) < 8)
        }
        for (g in greys) for (p in listOf(CoverPaint.page(g), CoverPaint.card(g).second, CoverPaint.bar(g))) assertTrue("$g gave $p", CoverPaint.isGrey(p))
    }

    /** The fade under a name and the ground behind a round photo go through a picture's bright colours: a grey one is still grey there. */
    @Test fun aGreyPicturesOwnColoursMakeAGreyCard() {
        for (g in greys + Color(0xFF7A7A80)) {
            val paint = PicturePaint.of(g, g)
            for (c in listOf(paint.first, paint.second)) for (fill in CoverPaint.card(c).toList() + cardLights(c, emptyList(), CardStrength.FULL)) {
                assertTrue("$g gave $fill", CoverPaint.isGrey(fill))
            }
        }
    }

    @Test fun aCardAndThePageItOpensAreOneColour() {
        for (c in covers) assertEquals(CoverPaint.card(c).first, CoverPaint.page(c))
    }

    @Test fun moreIntensityIsABrighterCardWithMoreColour() {
        val steps = (0..100 step 5).map { CardStrength.of(it) }
        for ((less, more) in steps.zipWithNext()) assertTrue("$less $more", more.top > less.top && more.foot > less.foot && more.chroma > less.chroma)
        assertEquals(CardStrength.LEAST, CardStrength.of(-20))
        assertEquals(CardStrength.FULL, CardStrength.of(300))
        val blue = Color(0xFF2A4BC8)
        val tones = steps.map { CoverPaint.toneOf(CoverPaint.card(blue, strength = it).first) }
        assertEquals(tones.sorted(), tones)
    }

    /** Home's Intensity is its cards' alone. */
    @Test fun aPageHasNoIntensity() {
        for (c in covers) assertEquals(CoverPaint.card(c, strength = CardStrength.FULL).first, CoverPaint.page(c))
    }

    // ---- Play and the seek bar ----

    /** Pages and covers behind them, dark and light (issues #970, #1028). */
    private val pages = listOf(0xFF000000, 0xFF101418, 0xFF121212, 0xFF3A2A20, 0xFF56604A, 0xFF606060, 0xFFB8B8B8, 0xFFF7F7F7, 0xFFFFFFFF).map { Color(it) }

    @Test fun playStandsOutOnEveryPage() {
        for (page in pages) for (c in covers + greys) {
            val play = CoverPaint.play(c, page)
            assertTrue("$c on $page: ${CoverPaint.contrast(play.controls, page)}", CoverPaint.contrast(play.controls, page) >= CoverPaint.CONTROLS_CONTRAST - 0.05)
            assertTrue("$c on $page, words", CoverPaint.contrast(play.text, page) >= CoverPaint.TEXT_CONTRAST - 0.05)
            assertTrue("$c on $page, its mark", CoverPaint.contrast(play.onControls, play.controls) >= CoverPaint.TEXT_CONTRAST)
        }
    }

    @Test fun playIsOfThePagesOwnHue() {
        for (c in covers) for (page in listOf(Color(0xFF121212), Color(0xFFF7F7F7))) {
            val play = CoverPaint.play(c, page).controls
            assertTrue("$c gave $play", CoverPaint.isGrey(play) || CoverPaint.hueApart(CoverPaint.hueOf(CoverPaint.page(c)), CoverPaint.hueOf(play)) < 10)
        }
    }

    @Test fun aBlackAndWhiteCoversPlayIsSilver() {
        for (g in greys) CoverPaint.play(g, Color(0xFF121212)).controls.let { assertTrue("$it", CoverPaint.isGrey(it) && it.red > 0.7f) }
    }

    @Test fun aLightPagesPlayIsDarkerThanThePage() {
        val page = pageBackdrop(Color(0xFFF7F7F7), Color(0xFF203440))
        assertTrue(CoverPaint.play(Color(0xFF09A2E5), page).controls.luminance() < page.luminance())
    }

    // ---- covers Siansa Beats drew ----

    @Test fun onlyTheArtistsCoversAreTakenApart() {
        fun own(mix: String) = "beats-cover:api/mixes/cover/$mix?user=max&v=1#named"
        assertTrue(beatsDiscs(own("2026-12-23-rediscover")))
        assertFalse(beatsDiscs(own("2026-12-23-None-None-now-1")))
        assertFalse(beatsDiscs(own("2026-12-23-daily-2")))
        assertFalse(beatsDiscs("beats-cover:api/mixes/cover/2026-12-23-rediscover"))
        assertFalse(beatsDiscs(null))
    }

    /** A cover of artists as Siansa Beats draws it: its grey ground, with the discs in these colours (null: none there), where its `cover.py` has them (DISCS). */
    private fun artists(middle: Int, left: Int?, right: Int?, foot: Int? = null): CoverTones {
        val side = 120
        val pixels = IntArray(side * side) { 0xFF808080.toInt() }
        fun disc(x: Double, y: Double, wide: Double, colour: Int?) {
            if (colour == null) return
            for (i in pixels.indices) if (Math.hypot((i % side + 0.5) / side - x, (i / side + 0.5) / side - y) <= wide / 2) pixels[i] = colour
        }
        disc(0.095, 0.80, 0.40, foot); disc(0.905, 0.80, 0.40, foot)
        disc(0.905, 0.215, 0.40, right); disc(0.095, 0.215, 0.40, left)
        disc(0.5, 0.5, 0.628, 0xFF808080.toInt()); disc(0.5, 0.5, 0.60, middle)
        return readDiscs(pixels, side, side)
    }

    @Test fun aGreyArtistInTheMiddleLeavesTheColourToTheOnesBeside() {
        val red = 0xFFB02020.toInt(); val blue = 0xFF2040B0.toInt(); val green = 0xFF208040.toInt(); val grey = 0xFF505050.toInt()
        fun Int.hue() = CoverPaint.hueOf(Color(this))
        fun assertHue(of: Int, tones: CoverTones) = assertTrue("$tones", CoverPaint.hueApart(of.hue(), CoverPaint.hueOf(tones.main)) < 5.0)
        assertHue(red, artists(red, blue, green))
        assertHue(blue, artists(grey, blue, green))
        assertHue(green, artists(grey, grey, green))
        assertHue(green, artists(grey, null, green))
        // All grey: grey as the one in the middle is. The two at the foot aren't on every card, so they aren't asked.
        val none = artists(grey, null, null, foot = red)
        assertTrue(CoverPaint.isGrey(none.main))
        assertEquals(CoverPaint.toneOf(Color(grey)), CoverPaint.toneOf(none.main), 1.5)
        // One that can't be read (see-through) is passed over; with none that can, nothing is read.
        assertTrue(CoverPaint.isGrey(artists(0, grey, grey).main))
        assertHue(green, artists(0, grey, green))
        assertEquals(CoverTones.UNREADABLE, artists(0, 0, 0))
    }
}
