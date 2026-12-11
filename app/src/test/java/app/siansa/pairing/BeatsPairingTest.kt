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

    /** The device key pair Siansa Beats' fixed example was made for (its private scalar). */
    private val fixedPrivate: java.security.PrivateKey = run {
        val params = java.security.AlgorithmParameters.getInstance("EC").apply { init(java.security.spec.ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(java.security.spec.ECParameterSpec::class.java)
        val d = java.math.BigInteger("1f2e3d4c5b6a79881f2e3d4c5b6a79881f2e3d4c5b6a79881f2e3d4c5b6a7988", 16)
        java.security.KeyFactory.getInstance("EC").generatePrivate(java.security.spec.ECPrivateKeySpec(d, params))
    }
    private val fixedPublic = "BL18c7iLLptM7aYgIrLai-Exk6W1btwm5994QuJM0LXrBgWtp72oOsaiuA1-MUBA-kf_Frg7rIXO2wFEUbt85xo"

    /** Made by Siansa Beats 0.97's beats.devices.seal_for for [fixedPublic]: the two must agree. */
    private val fromBeats = kotlinx.serialization.json.Json.parseToJsonElement(
        """{"epk": "BP8G8YmWexfwiy9CHHFPzVInNi7vnrta7dx-FcyfJJE6Y_PWiZkt9xd9UX70dvhKIBVZvm3HMMcjz-11_rp3Qi4", "sealed": "rGjBk42vs0R3TyG_nQ0gvQRbK8jzGreHCFQ8TT02JMyVXQuI_pEUM07-CbE14U7j_IHGDu7K-6fpIa_x2gV5YxwQxMPARKeOGkH5xXQvYMZ0JRfFmZU1g7xoC_18_gtjzAr8cA"}""",
    ) as kotlinx.serialization.json.JsonObject

    @Test fun theCodeHasThePublicKeyAndNothingSecret() {
        val keys = BeatsPairing.newKeys()
        val code = "AAECAwQFBgcICQoLDA0ODw"
        val url = BeatsPairing.pageUrl("http://192.168.1.106:8090/", code, "Siansa TV (SHIELD Android TV)", keys.public)
        assertEquals(
            "http://192.168.1.106:8090/add-tv?code=AAECAwQFBgcICQoLDA0ODw&pk=" + BeatsPairing.encodePublic(keys.public) +
                "&name=Siansa+TV+%28SHIELD+Android+TV%29",
            url,
        )
        assertFalse(url.contains('#'))
        assertEquals(87, BeatsPairing.encodePublic(keys.public).length)  // 65 bytes, base64url: an uncompressed point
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

    @Test fun aKeySealedBySiansaBeatsOpensWithTheDevicesPrivateKeyOnly() {
        assertEquals(BeatsPairing.Added("ab12cd34", "phone-key-from-beats", "Siansa (Pixel 8)"), BeatsPairing.open(fromBeats, fixedPrivate))
        assertNull(BeatsPairing.open(fromBeats, BeatsPairing.newKeys().private))
        assertNull(BeatsPairing.open(kotlinx.serialization.json.JsonObject(emptyMap()), fixedPrivate))
    }

    @Test fun theCheckNumberIsSiansaBeats() {
        // Siansa Beats works out "883 211" for the bytes 0 to 64 (its test_devices.py), and "140 887" for the fixed key.
        assertEquals("883 211", BeatsPairing.checkNumber(ByteArray(65) { it.toByte() }))
        assertEquals("140 887", BeatsPairing.checkNumber(java.util.Base64.getUrlDecoder().decode(fixedPublic)))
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
        val url = BeatsPairing.phonePageUrl("http://192.168.1.106:8090", "AAECAwQFBgcICQoLDA0ODw", "Siansa (Pixel 8)", BeatsPairing.newKeys().public)
        assertTrue(url.endsWith("&kind=phone"))
    }

    @Test fun theKeyIsTakenOnceSiansaBeatsKnowsItArrivedFromTheKeyItself() = kotlinx.coroutines.runBlocking {
        val asked = mutableListOf<String>()
        val told = mutableListOf<String>()
        var answers = listOf<kotlinx.serialization.json.JsonElement>(kotlinx.serialization.json.Json.parseToJsonElement("""{"waiting":true}"""), fromBeats)
        val given = BeatsPairing.waitForKey(
            get = { path -> asked += path; answers.first().also { answers = answers.drop(1).ifEmpty { answers } } },
            post = { path, body, key -> told += "$path $body $key"; kotlinx.serialization.json.JsonObject(emptyMap()) },
            code = "c0de", privateKey = fixedPrivate, everyMs = 0, tries = 5,
        )
        assertEquals("phone-key-from-beats", given?.key)
        assertEquals(2, asked.size)
        // Said with the new key itself: only the device that has it can.
        assertEquals(listOf("""/api/tv/claimed {"code":"c0de"} phone-key-from-beats"""), told)
    }

    @Test fun noKeyIsKeptWhenSiansaBeatsIsntTold() = kotlinx.coroutines.runBlocking {
        val problems = mutableListOf<String?>()
        val given = BeatsPairing.waitForKey(
            get = { fromBeats },
            post = { _, _, _ -> throw java.io.IOException("refused") },
            code = "c0de", privateKey = fixedPrivate, everyMs = 0, tries = 3, problem = { problems += it },
        )
        assertNull(given)
        assertTrue(problems.any { it?.contains("refused") == true })
    }

    @Test fun askingForTheKeySendsNoKey() {
        // Gitar's review of #1702: the open claim mustn't carry a key saved earlier over the network.
        val files = listOf("app/src/main/java/app/siansa/pairing/BeatsJoin.kt", "tv/src/main/java/app/siansa/tvapp/TvBeatsPair.kt")
        for (path in files) {
            val text = listOf(java.io.File(path), java.io.File("../$path")).first { it.isFile }.readText()
            assertTrue(path, text.contains("graph.beats.getOpen(path)"))
            assertFalse(path, text.contains("graph.beats.get(path)"))
        }
        val api = listOf(java.io.File("src/main/java/app/siansa/net/BeatsApi.kt"), java.io.File("app/src/main/java/app/siansa/net/BeatsApi.kt")).first { it.isFile }.readText()
        val open = api.substringAfter("suspend fun getOpen(").substringBefore("\n    }\n")
        assertFalse(open.contains("Authorization") || open.contains("request("))
    }
}
