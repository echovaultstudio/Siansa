package app.siansa.ui

import app.siansa.data.AppSettings
import app.siansa.mix.Notice
import app.siansa.mix.NoticeIconColours
import app.siansa.mix.NoticeKind
import app.siansa.mix.Notices
import app.siansa.mix.PinnedCard
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A colour for each notice's icon (issue #1733; the owner, 14 Dec 2026: "I want colour picker for the icons", "theme
 * but notices has an individual picker"): picked per kind under Settings › Home, and per notice of your own.
 */
class NoticeIconColoursTest {
    @Test fun everyKindIsOnAutoUntilAColourIsPicked() {
        val none = AppSettings().noticeIconColours
        assertEquals(NoticeIconColours(), none)
        for (kind in NoticeKind.entries) assertEquals("", none.of(kind))
        assertEquals("", Notices.liked().colour)
        assertEquals("", PinnedCard.new().noticeColour)
    }

    @Test fun aPickedColourIsSavedAndReadBack() {
        val picked = NoticeIconColours().with(NoticeKind.UPDATE, "QUIET").with(NoticeKind.LIKED, "PINK")
        assertEquals("update:QUIET,liked:PINK", picked.format())
        assertEquals(picked, NoticeIconColours.parse(picked.format()))
        assertEquals("PINK", picked.of(NoticeKind.LIKED))
        assertEquals("", picked.of(NoticeKind.CARRY_ON))
        // Back to Auto: it's left out again.
        assertEquals("update:QUIET", picked.with(NoticeKind.LIKED, "").format())
    }

    @Test fun whatCantBeReadIsLeftOut() {
        assertEquals(NoticeIconColours(), NoticeIconColours.parse(null))
        assertEquals(NoticeIconColours(), NoticeIconColours.parse("gone:RED,liked:,,:BLUE"))
        assertEquals("TEAL", NoticeIconColours.parse(" liked: TEAL ").of(NoticeKind.LIKED))
    }

    @Test fun theChoicesAreAutoTheAccentTheIconColourAndThePalette() {
        assertEquals(listOf("", "ACCENT", "ICON") + NoticeColour.entries.map { it.name }, NOTICE_ICON_CHOICES.map { it.key })
        assertEquals(NOTICE_ICON_CHOICES.size, NOTICE_ICON_CHOICES.map { it.label }.toSet().size)
        assertEquals("Auto", noticeIconChoice("").label)
        assertEquals("Pink", noticeIconChoice("PINK").label)
        // A colour's name from a newer or older Siansa that isn't known here: Auto, never a crash.
        assertEquals("", noticeIconChoice("MAUVE").key)
        assertEquals("", noticeIconChoice(null).key)
    }

    @Test fun aNoticeOfYourOwnCarriesItsCardsColour() {
        assertEquals("TEAL", Notices.custom("p", "new releases", 3, "album", true, "TEAL")?.colour)
        assertEquals("", Notices.custom("p", "new releases", 3, "album")?.colour)
        // A card saved before there was a colour reads as Auto.
        val json = Json { ignoreUnknownKeys = true }
        val saved = json.encodeToString(PinnedCard.serializer(), PinnedCard.new().copy(notice = true, noticeColour = "RED"))
        assertTrue(saved, saved.contains("\"noticeColour\":\"RED\""))
        assertEquals("RED", json.decodeFromString(PinnedCard.serializer(), saved).noticeColour)
        assertEquals("", json.decodeFromString(PinnedCard.serializer(), saved.replace(",\"noticeColour\":\"RED\"", "")).noticeColour)
    }

    /** The picked colour doesn't change which notice it is: Home's row tells notices apart by kind and key. */
    @Test fun aColourIsNotPartOfWhatANoticeIs() {
        val liked = Notices.liked()
        assertEquals(liked.key, liked.copy(colour = "PINK").key)
        assertEquals(NoticeIconGroup.HEART, noticeIconGroup(Notice(NoticeKind.LIKED, "liked", "Liked songs", "liked", colour = "BLUE")))
    }
}
