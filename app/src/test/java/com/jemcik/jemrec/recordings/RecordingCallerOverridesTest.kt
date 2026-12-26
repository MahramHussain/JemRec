package com.jemcik.jemrec.recordings

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class RecordingCallerOverridesTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test fun manualNameSurvivesReopeningAndOnlyChangesTheChosenRecording() {
        val chosen = recording("20261212_123456_out_botim_Ongoing Call.ogg")
        val other = recording("20261212_123457_out_botim_Ongoing Call.ogg")
        val named = recording("20261212_123458_out_botim_Detected Name.ogg")
        val recordings = listOf(chosen, other, named)
        assertEquals(
            listOf("BOTIM call", "BOTIM call", "Detected Name"),
            RecordingMarks.withCallers(app, recordings).map { it.title },
        )

        RecordingCallerOverrides(app).use { it.save(chosen.name, "First edit") }
        RecordingCallerOverrides(app).use { it.save(chosen.name, "Edited Caller") }
        assertEquals(mapOf(chosen.name to "Edited Caller"), RecordingCallerOverrides.read(app))

        val reloaded = RecordingMarks.withCallers(app, recordings)
        assertEquals(listOf("Edited Caller", "BOTIM call", "Detected Name"), reloaded.map { it.title })
        assertEquals(recordings.map { it.name to it.uri }, reloaded.map { it.name to it.uri })
    }

    @Test fun goChatNamesCanBeCorrectedWithoutChangingTheFile() {
        val call = recording("20261212_123456_in_gochat.ogg")
        assertEquals(true, call.canEditCaller)
        assertEquals("GoChat call", RecordingMarks.withCallers(app, listOf(call)).single().title)
        RecordingCallerOverrides(app).use { it.save(call.name, "Amal Hassan") }
        val reopened = RecordingMarks.withCallers(app, listOf(call)).single()
        assertEquals("Amal Hassan", reopened.title)
        assertEquals(call.name, reopened.name)
        assertEquals(false, recording("20261212_123457_out.ogg").canEditCaller)
    }

    private fun recording(name: String) = Recording(
        name = name,
        uri = Uri.parse("content://test/recordings").buildUpon().appendPath(name).build(),
        whenLabel = "Today",
        incoming = false,
        durationLabel = "0:30",
        sizeLabel = "30 KB",
    )
}
