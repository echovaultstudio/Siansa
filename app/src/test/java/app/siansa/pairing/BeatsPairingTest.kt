package app.siansa.pairing

import app.siansa.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The TV added to Siansa Beats from a QR code (issue #1695). */
class BeatsPairingTest {
    private val key = ByteArray(32) { it.toByte() }

    @Test fun theCodeOpensSiansaBeatsPageWithTheKeyAfterTheHash() {
        val code = "AAECAwQFBgcICQoLDA0ODw"
        val url = BeatsPairing.pageUrl("http://192.168.1.106:8090/", code, "Siansa TV (SHIELD Android TV)", key)
        assertEquals(
            "http://192.168.1.106:8090/add-tv?code=AAECAwQFBgcICQoLDA0ODw&name=Siansa+TV+%28SHIELD+Android+TV%29#" + Pairing.encodeKey(key),
            url,
        )
        // The one-time key is only after the #, which a browser never sends.
        assertFalse(url.substringBefore('#').contains(Pairing.encodeKey(key)))
        assertEquals("/api/tv/claim?code=AAECAwQFBgcICQoLDA0ODw", BeatsPairing.claimPath(code))
        assertEquals("""{"code":"AAECAwQFBgcICQoLDA0ODw"}""", BeatsPairing.claimedBody(code))
    }

    @Test fun eachClaimCodeIsNewAnd16Bytes() {
        val code = BeatsPairing.newCode()
        assertEquals(22, code.length)  // 16 bytes, base64url without padding, as Siansa Beats takes it
        assertFalse(code == BeatsPairing.newCode())
    }

    @Test fun theTvIsNamedByItsModel() {
        assertEquals("Siansa TV (SHIELD Android TV)", BeatsPairing.tvName(" SHIELD Android TV "))
        assertEquals("Siansa TV", BeatsPairing.tvName(""))
    }

    @Test fun aKeySealedBySiansaBeatsOpens() {
        // Made by Siansa Beats 0.96's beats.devices.seal with this key (bytes 0 to 31): the two must agree.
        val fromBeats = "-hwB9pejlj1aAs20eKTRTmIjp2kJiUdwztElkkEAy2zWkRh0jfeLiSbiT5gg_LPwgRyuLkaaasDZJkwK0eP1xA3mi8o3OsefmrM4NQFj1vp2GW2J5HJXTJGQI8bblIFgUOY1vt34qUnkGXd8KcQ"
        assertEquals(BeatsPairing.Added("ab12cd34", "tv-key-from-beats", "Siansa TV (SHIELD Android TV)"), BeatsPairing.open(fromBeats, key))
        assertEquals("ab12cd34", BeatsPairing.open("$fromBeats==", key)?.id)
    }

    @Test fun onlyThisCodesKeyOpensIt() {
        val sealed = Pairing.sealText("""{"id":"a","key":"k","name":"TV"}""", key)
        assertEquals("k", BeatsPairing.open(sealed, key)?.key)
        assertNull(BeatsPairing.open(sealed, ByteArray(32)))
        assertNull(BeatsPairing.open("not sealed", key))
        // Sealed with the code's key but with no key in it: nothing to take.
        assertNull(BeatsPairing.open(Pairing.sealText("""{"id":"a"}""", key), key))
    }

    @Test fun theSignInBringsSiansaBeatsAddressButNeverItsKey() {
        val phone = AppSettings(beatsUrl = "http://192.168.1.106:8090", beatsKey = "phone-key")
        val services = Pairing.Services.of(phone)
        assertEquals("http://192.168.1.106:8090", services.beatsUrl)
        val fields = Pairing.Services.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) } }
        assertFalse(fields.any { it.contains("beatsKey") })
        assertTrue("Siansa Beats' address" in services.names)
        val tv = services.into(AppSettings())
        assertEquals("http://192.168.1.106:8090", tv.beatsUrl)
        assertEquals("", tv.beatsKey)
        // A TV that reaches a Siansa Beats already keeps it, and its own key.
        val kept = services.into(AppSettings(beatsUrl = "http://10.0.0.5:8090", beatsKey = "tv-key"))
        assertEquals("http://10.0.0.5:8090" to "tv-key", kept.beatsUrl to kept.beatsKey)
    }

    @Test fun theSignInStillOpensAsBefore() {
        val login = Pairing.Login(url = "http://192.168.1.106:4533", user = "max", password = "pw")
        assertEquals(login, Pairing.open(Pairing.seal(login, key), key))
        assertNull(Pairing.open(Pairing.seal(login, key), ByteArray(32)))
    }

    @Test fun aPhoneIsNamedAndItsPageSaysPhone() {
        assertEquals("Siansa (Pixel 8)", BeatsPairing.phoneName("Pixel 8"))
        val url = BeatsPairing.phonePageUrl("http://192.168.1.106:8090", "AAECAwQFBgcICQoLDA0ODw", "Siansa (Pixel 8)", key)
        assertTrue(url.substringBefore('#').endsWith("&kind=phone"))
        assertEquals(Pairing.encodeKey(key), url.substringAfter('#'))
    }

    @Test fun theKeyIsTakenOnceSiansaBeatsKnowsItArrived() = kotlinx.coroutines.runBlocking {
        val sealed = Pairing.sealText("""{"id":"a","key":"k","name":"Siansa (Pixel 8)"}""", key)
        val asked = mutableListOf<String>()
        val told = mutableListOf<String>()
        var answers = listOf("""{"waiting":true}""", """{"sealed":"$sealed"}""")
        val given = BeatsPairing.waitForKey(
            get = { path -> asked += path; kotlinx.serialization.json.Json.parseToJsonElement(answers.first()).also { answers = answers.drop(1).ifEmpty { answers } } },
            post = { path, body -> told += "$path $body"; kotlinx.serialization.json.JsonObject(emptyMap()) },
            code = "c0de", key = key, everyMs = 0, tries = 5,
        )
        assertEquals("k", given?.key)
        assertEquals(2, asked.size)
        assertEquals(listOf("""/api/tv/claimed {"code":"c0de"}"""), told)
    }

    @Test fun noKeyIsKeptWhenSiansaBeatsIsntTold() = kotlinx.coroutines.runBlocking {
        val sealed = Pairing.sealText("""{"id":"a","key":"k"}""", key)
        val problems = mutableListOf<String?>()
        val given = BeatsPairing.waitForKey(
            get = { kotlinx.serialization.json.Json.parseToJsonElement("""{"sealed":"$sealed"}""") },
            post = { _, _ -> throw java.io.IOException("refused") },
            code = "c0de", key = key, everyMs = 0, tries = 3, problem = { problems += it },
        )
        assertNull(given)
        assertTrue(problems.any { it?.contains("refused") == true })
    }
}
