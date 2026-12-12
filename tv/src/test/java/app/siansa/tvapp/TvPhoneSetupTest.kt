package app.siansa.tvapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The TV set up from the phone's one code (issue #1710). */
class TvPhoneSetupTest {
    @Test fun theBeatsPageSaysWhereAddingFromThePhoneIs() {
        assertEquals(
            "Adding this TV from your phone: tap Add this TV on Siansa Beats' page there, which shows 123 456.",
            tvBeatsFromPhoneLine(TvPhoneSetup.Beats.Waiting("123 456")),
        )
        assertTrue(tvBeatsFromPhoneLine(TvPhoneSetup.Beats.Waiting("123 456", "Siansa Beats isn't answering.")).endsWith("isn't answering."))
        assertEquals("Added from your phone as Siansa TV (SHIELD).", tvBeatsFromPhoneLine(TvPhoneSetup.Beats.Added("Siansa TV (SHIELD)")))
    }

    @Test fun theCodeClosesAfterTooManyTurnedAway() {
        assertEquals(10, PairingServer.MAX_REFUSED)
    }
}
