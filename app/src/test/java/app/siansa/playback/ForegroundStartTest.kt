package app.siansa.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundStartTest {
    @Test fun `only network errors are tried again for minutes`() {
        assertTrue(keepsTryingAfter(androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertTrue(keepsTryingAfter(androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))
        assertFalse(keepsTryingAfter(androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertFalse(keepsTryingAfter(androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))
    }
}
