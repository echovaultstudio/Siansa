package app.siansa.log

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import java.io.ByteArrayOutputStream

/** Freezes and native crashes, as Android tells of them at the next start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CrashExitsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun varint(value: Long): ByteArray = ByteArrayOutputStream().apply {
        var left = value
        while (left > 0x7f) { write((left and 0x7f or 0x80).toInt()); left = left ushr 7 }
        write(left.toInt())
    }.toByteArray()

    private fun number(field: Int, value: Long) = varint(field * 8L) + varint(value)
    private fun part(field: Int, bytes: ByteArray) = varint(field * 8L + 2) + varint(bytes.size.toLong()) + bytes
    private fun part(field: Int, text: String) = part(field, text.toByteArray())

    private fun stone(): ByteArray {
        fun thread(id: Long, vararg frames: ByteArray) = part(16, number(1, id) + part(2, number(1, id) + frames.fold(ByteArray(0)) { all, f -> all + part(4, f) }))
        return number(5, 100) + number(6, 312) + part(10, number(1, 11) + part(2, "SIGSEGV") + part(4, "SEGV_MAPERR")) +
            part(14, "abort: Secret Song.flac") +
            thread(100, part(4, "main")) +
            thread(312, number(1, 0x1234) + part(4, "decode") + part(6, "/data/app/x/lib/arm64/libffmpegJNI.so"), number(1, 0xabc) + part(6, "/system/lib64/libc.so"))
    }

    @Test fun aNativeCrashSaysItsSignalAndTheCrashedThreadsCalls() {
        val read = Tombstone.read(stone())
        assertEquals("SIGSEGV SEGV_MAPERR", read.signal)
        assertEquals(listOf("libffmpegJNI.so.decode", "libc.so.0xabc"), read.frames.map { it.name })
        val event = CrashEvent.of(CrashExit(CrashExits.NATIVE, read.signal, read.frames, 0), "id", "Emby").toString()
        assertFalse("the abort message is never read", event.contains("Secret Song"))
    }

    @Test fun brokenRecordsAreRefused() {
        assertThrows(Exception::class.java) { Tombstone.read(byteArrayOf(0x12, 0x7f, 1)) }
        assertThrows(Exception::class.java) { Tombstone.read(ByteArray(20) { -1 }) }
    }

    @Test fun aFreezeSaysWhatTheMainThreadWasDoing() {
        val frames = CrashExits.mainThread(ANR)
        assertEquals(listOf("java.lang.Object.wait", "app.siansa.data.LibraryDb.load", "android.os.Looper.loop"), frames.map { it.name })
        assertEquals(CrashFrame("app.siansa.data.LibraryDb", "load", "LibraryDb.kt", 42), frames[1])
        assertEquals(true, frames[1].inApp)
    }

    @Test fun onlyFreezesAndNativeCrashesSinceItWasSwitchedOn() {
        val manager = shadowOf(context.getSystemService(ActivityManager::class.java))
        for ((reason, at) in listOf(
            ApplicationExitInfo.REASON_ANR to 1_000L, ApplicationExitInfo.REASON_ANR to 3_000L, ApplicationExitInfo.REASON_CRASH to 4_000L,
            ApplicationExitInfo.REASON_CRASH_NATIVE to 5_000L, ApplicationExitInfo.REASON_USER_REQUESTED to 6_000L,
        )) manager.addApplicationExitInfo(ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setReason(reason).setTimestamp(at).build())
        assertEquals(listOf("Freeze" to 3_000L, "Native crash" to 5_000L), CrashExits.since(context, 2_000L).map { it.type to it.timeMs })
    }

    private companion object {
        val ANR = """
            ----- pid 100 at 2026-12-25 -----
            Cmd line: app.siansa

            "Signal Catcher" daemon prio=10 tid=6 Runnable
              at app.siansa.Other.thread(Other.kt:1)

            "main" prio=5 tid=1 Waiting
              | group="main" sCount=1
              native: #00 pc 0000 /system/lib64/libc.so (syscall+28)
              at java.lang.Object.wait(Native method)
              - waiting on <0x0> (a java.lang.Object)
              at app.siansa.data.LibraryDb.load(LibraryDb.kt:42)
              at android.os.Looper.loop(Looper.java:317)

            "Thread-2" prio=5 tid=2 Waiting
              at app.siansa.Other.thread(Other.kt:1)
        """.trimIndent()
    }
}
