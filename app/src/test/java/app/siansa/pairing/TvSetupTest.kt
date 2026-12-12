package app.siansa.pairing

import app.siansa.data.AppSettings
import app.siansa.data.UserEntry
import app.siansa.data.UserFiles
import app.siansa.net.SourceKind
import app.siansa.ui.chosenLibraries
import app.siansa.ui.tvSetupParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One QR code sets up the TV from the phone: servers, libraries, services and Siansa Beats (issue #1710). */
class TvSetupTest {
    private val nd = "http://192.168.1.10:4533"
    private fun server(user: String, url: String = nd, inUse: Boolean = false, kind: SourceKind = SourceKind.OPENSUBSONIC) =
        Pairing.Server(Pairing.Login(source = kind.name, url = url, user = user, password = "pw-$user"), inUse = inUse)
    private fun tvUser(id: Int, user: String, url: String = nd, kind: SourceKind = SourceKind.OPENSUBSONIC) =
        TvSetup.TvUser(id, kind, UserFiles.serverKey(url), user)

    private val phone = AppSettings(
        navidromeUrl = nd, navidromeUser = "max", navidromePassword = "pw",
        audioMuseUrl = "http://192.168.1.10:8000", audioMuseToken = "am",
        lastFmEnabled = true, lastFmApiKey = "k", lastFmSecret = "s", lastFmUser = "max", lastFmSession = "sess",
        audiobookshelfUrl = "http://abs", audiobookshelfToken = "abs-token",
        beatsUrl = "http://192.168.1.10:8090", beatsKey = "phone-beats-key",
    )

    @Test fun aSealedSetupOpensWithItsKeyOnly() {
        val setup = Pairing.Setup(listOf(server("max", inUse = true), server("kids")), beats = true)
        val key = Pairing.newKey()
        val sealed = Pairing.sealSetup(setup, key)
        assertEquals(setup, Pairing.openSetup(sealed, key))
        assertNull(Pairing.openSetup(sealed, Pairing.newKey()))
        assertFalse("pw-kids" in sealed)
        val changed = sealed.dropLast(2) + if (sealed.endsWith("AA")) "AB" else "AA"
        assertNull(Pairing.openSetup(changed, key))
    }

    @Test fun anOlderPhonesLoginIsASetupOfThatOneServer() {
        val key = Pairing.newKey()
        val login = Pairing.Login(url = nd, user = "max", password = "pw")
        val setup = Pairing.openSetup(Pairing.seal(login, key), key)
        assertNotNull(setup)
        assertEquals(login, setup!!.inUse.login)
        assertTrue(setup.inUse.inUse)
        assertFalse(setup.beats)
    }

    @Test fun anEmptyOrHugeSetupIsTurnedAway() {
        val key = Pairing.newKey()
        assertNull(Pairing.openSetup(Pairing.sealSetup(Pairing.Setup(emptyList()), key), key))
        val many = Pairing.Setup((0..Pairing.MAX_SERVERS).map { server("u$it") })
        assertNull(Pairing.openSetup(Pairing.sealSetup(many, key), key))
        assertNull(Pairing.openSetup(Pairing.sealSetup(Pairing.Setup(listOf(server("max", url = ""))), key), key))
    }

    @Test fun theTvsReplyOpensOnlyWithTheCodesKey() {
        val key = Pairing.newKey()
        val reply = Pairing.Reply(beatsPage = "http://192.168.1.10:8090/add-tv?code=x", check = "123 456")
        assertEquals(reply, Pairing.openReply(Pairing.sealReply(reply, key), key))
        assertNull(Pairing.openReply(Pairing.sealReply(reply, Pairing.newKey()), key))
        assertNull(Pairing.openReply("Signed in", key))
    }

    @Test fun onlyThePickedServicesLeaveThePhone() {
        val all = Pairing.Services.of(phone)
        assertEquals(setOf(Pairing.Part.AUDIOMUSE, Pairing.Part.LASTFM, Pairing.Part.BOOKS, Pairing.Part.BEATS), all.parts)
        val some = all.only(setOf(Pairing.Part.LASTFM))
        assertEquals(setOf(Pairing.Part.LASTFM), some.parts)
        assertEquals("", some.audioMuseToken)
        assertEquals("", some.audiobookshelfToken)
        assertEquals("", some.beatsUrl)
        // On the TV, what wasn't sent stays as the TV had it.
        val tv = some.into(AppSettings(audioMuseUrl = "http://tv-am"))
        assertEquals("http://tv-am", tv.audioMuseUrl)
        assertEquals("sess", tv.lastFmSession)
        assertEquals(listOf(Pairing.Part.AUDIOMUSE, Pairing.Part.BOOKS, Pairing.Part.LASTFM, Pairing.Part.BEATS), tvSetupParts(listOf(all)))
    }

    @Test fun siansaBeatsKeyNeverTravels() {
        val sealed = Pairing.sealSetup(Pairing.Setup(listOf(Pairing.Server(Pairing.Login.of(phone, withServices = true)))), Pairing.newKey())
        val text = Pairing.Services.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) } }
        assertFalse(text.any { it.contains("beatsKey", ignoreCase = true) })
        assertFalse("phone-beats-key" in sealed)
    }

    @Test fun thePhoneSendsWhatsPickedEachWithItsOwnLoginAndLibraries() {
        val kids = phone.copy(navidromeUser = "kids", navidromePassword = "kpw", lastFmSession = "", lastFmEnabled = false)
        val users = listOf(
            UserEntry(0, "max on x", connected = true, user = "max", serverName = "Home"),
            UserEntry(1, "kids on x", connected = true, user = "kids"),
            UserEntry(2, "New user", connected = false),
        )
        val setup = PhonePairing.setupOf(
            users, picked = mapOf(0 to setOf("1", "3"), 1 to emptySet(), 2 to emptySet()),
            parts = setOf(Pairing.Part.LASTFM, Pairing.Part.BEATS), active = 0, shown = setOf(0, 1),
            settingsOf = { if (it == 0) phone else kids },
        )!!
        assertEquals(listOf("max", "kids"), setup.servers.map { it.login.user })
        assertEquals(listOf("pw", "kpw"), setup.servers.map { it.login.password })
        assertEquals(setOf("1", "3"), setup.servers[0].libraries)
        assertEquals("Home", setup.servers[0].name)
        assertTrue(setup.servers[0].inUse && !setup.servers[1].inUse)
        assertTrue(setup.servers.all { it.shown })
        assertTrue(setup.beats)
        assertEquals("sess", setup.servers[0].login.services!!.lastFmSession)
        assertEquals("", setup.servers[0].login.services!!.audioMuseUrl)
        assertEquals("http://192.168.1.10:8090", setup.servers[0].login.services!!.beatsUrl)
        // Nothing picked, nothing to send; the phone's user in use not picked, the first one picked is the TV's.
        assertNull(PhonePairing.setupOf(users, emptyMap(), emptySet(), 0, emptySet()) { phone })
        val noMax = PhonePairing.setupOf(users, mapOf(1 to emptySet()), emptySet(), 0, emptySet()) { kids }!!
        assertTrue(noMax.inUse.inUse)
        assertFalse(noMax.beats)
    }

    @Test fun aNewTvTakesTheServerInUseAndAddsTheRest() {
        val setup = Pairing.Setup(listOf(server("max", inUse = true), server("kids"), server("anna", url = "http://jelly:8096", kind = SourceKind.JELLYFIN)))
        val plan = TvSetup.plan(setup, listOf(tvUser(0, "")), activeId = 0, activeSignedIn = false)
        assertEquals("max", plan.active!!.login.user)
        assertTrue(plan.updates.isEmpty())
        assertEquals(listOf("kids", "anna"), plan.adds.map { it.login.user })
    }

    @Test fun addingAServerOnTheTvTakesOneItDoesntHaveYet() {
        // Max is the TV's first user; Add a server or user made user 1, empty and in use.
        val setup = Pairing.Setup(listOf(server("max", inUse = true), server("kids")))
        val plan = TvSetup.plan(setup, listOf(tvUser(0, "max"), tvUser(1, "")), activeId = 1, activeSignedIn = false)
        assertEquals("kids", plan.active!!.login.user)
        assertEquals(setOf(0), plan.updates.keys)
        assertTrue(plan.adds.isEmpty())
    }

    @Test fun aTvThatHasThemAllSignsNothingInTwice() {
        // Max is the TV's first user; Add a server or user made user 1, empty and in use; the phone sends only max.
        val plan = TvSetup.plan(Pairing.Setup(listOf(server("max", inUse = true))), listOf(tvUser(0, "max"), tvUser(1, "")), activeId = 1, activeSignedIn = false)
        assertNull(plan.active)
        assertEquals(setOf(0), plan.updates.keys)
        assertTrue(plan.adds.isEmpty())
    }

    @Test fun aSignedInTvOnlyUpdatesAndAdds() {
        val setup = Pairing.Setup(listOf(server("MAX", inUse = true), server("kids"), server("kids")))
        val plan = TvSetup.plan(setup, listOf(tvUser(0, "max"), tvUser(1, "kids")), activeId = 0, activeSignedIn = true)
        assertNull(plan.active)
        assertEquals(setOf(1), plan.updates.keys)
        assertTrue(plan.adds.isEmpty())
        // The same name on another server, or another kind at the same address, is another login.
        assertFalse(TvSetup.same(server("max", url = "http://other:4533"), tvUser(0, "max")))
        assertFalse(TvSetup.same(server("max", kind = SourceKind.EMBY), tvUser(0, "max")))
        assertTrue(TvSetup.same(server("max", url = "$nd/"), tvUser(0, "max")))
    }

    @Test fun theSameLoginTwiceIsAddedOnce() {
        val setup = Pairing.Setup(listOf(server("max", inUse = true), server("kids"), server("Kids")))
        val plan = TvSetup.plan(setup, listOf(tvUser(0, "")), activeId = 0, activeSignedIn = false)
        assertEquals(listOf("kids"), plan.adds.map { it.login.user })
    }

    @Test fun thePhoneAddsTheTvToItsOwnSiansaBeatsWithItsOwnKey() {
        val reply = Pairing.Reply("http://192.168.1.10:8090/add-tv?code=c", "123 456", beatsCode = "c0de", beatsPublicKey = "BPK", beatsName = "Siansa TV (SHIELD)")
        val body = PhonePairing.beatsAddBody(reply, "192.168.1.10:8090/", "phone-key")
        assertNotNull(body)
        val json = kotlinx.serialization.json.Json.parseToJsonElement(body!!) as kotlinx.serialization.json.JsonObject
        assertEquals(listOf("c0de", "BPK", "Siansa TV (SHIELD)", "tv"), listOf("code", "pk", "name", "kind").map { json[it].toString().trim('"') })
        // The phone's key goes as the request's key, never in what's sent.
        assertFalse("phone-key" in body)
        // No key of its own, another Siansa Beats, or an older TV's answer: its page instead.
        assertNull(PhonePairing.beatsAddBody(reply, "http://192.168.1.10:8090", ""))
        assertNull(PhonePairing.beatsAddBody(reply, "http://192.168.1.99:8090", "phone-key"))
        assertNull(PhonePairing.beatsAddBody(Pairing.Reply("http://192.168.1.10:8090/add-tv?code=c", "123 456"), "http://192.168.1.10:8090", "phone-key"))
        assertTrue(PhonePairing.sameBeats("HTTP://192.168.1.10:8090/", "192.168.1.10:8090"))
    }

    @Test fun eachWayAddingTheTvToSiansaBeatsGoesIsSaid() = kotlinx.coroutines.runBlocking {
        val reply = Pairing.Reply("http://192.168.1.10:8090/add-tv?code=c", "123 456", beatsCode = "c0de", beatsPublicKey = "BPK", beatsName = "TV")
        val opened = mutableListOf<String>()
        suspend fun add(r: Pairing.Reply = reply, key: String = "phone-key", post: suspend () -> Unit) =
            PhonePairing.addTvToBeats(r, "http://192.168.1.10:8090", key, post = { path, _, k ->
                assertEquals(PhonePairing.TV_ADD_PATH, path); assertEquals(key, k); post()
            }) { opened += it }
        assertEquals(PhonePairing.BeatsAdd.ADDED, add {})
        assertEquals(PhonePairing.BeatsAdd.ADDED, add { throw app.siansa.net.ApiException("added already", 409) })
        assertTrue(opened.isEmpty())
        // Refused (an older Siansa Beats), or not reached: its page instead.
        assertEquals(PhonePairing.BeatsAdd.PAGE, add { throw app.siansa.net.ApiException("Sign in", 403) })
        assertEquals(PhonePairing.BeatsAdd.PAGE, add { throw java.io.IOException("no route") })
        assertEquals(2, opened.size)
        // No key of the phone's own: the page, without asking Siansa Beats at all.
        assertEquals(PhonePairing.BeatsAdd.PAGE, add(key = "") { error("asked") })
        // Nothing to add.
        assertEquals(PhonePairing.BeatsAdd.NONE, add(Pairing.Reply()) { error("asked") })
        assertEquals(listOf(reply.beatsPage, reply.beatsPage, reply.beatsPage), opened)
    }

    @Test fun setUpYourTvSaysHowSiansaBeatsWent() {
        val reply = Pairing.Reply("http://beats/add-tv", "123 456")
        assertNull(app.siansa.ui.beatsDoneLine(Pairing.Reply(), null))
        assertNull(app.siansa.ui.beatsDoneLine(reply, PhonePairing.BeatsAdd.NONE))
        assertEquals("Siansa Beats: adding the TV…", app.siansa.ui.beatsDoneLine(reply, null))
        assertTrue(app.siansa.ui.beatsDoneLine(reply, PhonePairing.BeatsAdd.ADDED)!!.startsWith("✓ Siansa Beats: the TV is added"))
        assertTrue("123 456" in app.siansa.ui.beatsDoneLine(reply, PhonePairing.BeatsAdd.PAGE)!!)
    }

    @Test fun librariesTickedAreThoseTheServerHasOrAll() {
        assertEquals(setOf("1", "2"), chosenLibraries(emptySet(), listOf("1", "2")))
        assertEquals(setOf("2"), chosenLibraries(setOf("2", "9"), listOf("1", "2")))
        assertEquals(setOf("1", "2"), chosenLibraries(setOf("9"), listOf("1", "2")))
    }
}
