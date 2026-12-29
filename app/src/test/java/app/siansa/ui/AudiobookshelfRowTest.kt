package app.siansa.ui

import app.siansa.data.AiProvider
import org.junit.Assert.assertEquals
import org.junit.Test

/** The AI card on Settings › Connections (issue #665): the model a service starts with. */
class AudiobookshelfRowTest {
    @Test fun switchingServiceTakesItsUsualModel() {
        assertEquals("gpt-4.1-mini", aiModelFor(AiProvider.OPENAI, "google/gemini-2.5-flash"))
        assertEquals("my-model", aiModelFor(AiProvider.OTHER, "my-model"))
    }
}
