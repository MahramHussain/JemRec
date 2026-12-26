package com.jemcik.jemrec.recordings

import com.jemcik.jemrec.recordings.OggSamples.recording
import com.jemcik.jemrec.recordings.OggSamples.splice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File

/**
 * A reinstall: the recordings are there, the app's preferences are not. The
 * list must show each as it was - a message a message, a messenger call its
 * caller, a kept one kept, an Honor-named one its direction - from what each
 * file says of itself. (The Honor, 2026-10-24: without this every message
 * was an ordinary call, every messenger call "Telegram call".)
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [36])
class RecordingTagsRecoverTest {

    private val app = RuntimeEnvironment.getApplication()
    private val folder = File(app.getExternalFilesDir(null), "recordings").apply { mkdirs() }

    @Before fun forgetTheLastTestsFolders() {
        FakeStorage.forgetFileProviderFolders()
    }

    private val message = "20261022_152242_in.ogg"
    private val telegram = "20261022_163752_in_telegram.ogg"
    private val kept = "20261023_093709_out.ogg"
    private val honor = "Priya Shah@+447700900123_20261020223141.ogg"
    private val untagged = "20261021_101010_out.ogg"

    private fun save(name: String, facts: RecordingTags.Facts?) {
        File(folder, name).writeBytes(if (facts == null) recording() else splice(recording(), facts))
    }

    @Test fun backupDocumentFollowsChangesAndSurvivesClearedPreferences() {
        FakeMediaStore.install()
        val file = File(app.cacheDir, "bookmarks.txt").apply { writeText("") }
        FakeMediaStore.rows.add(FakeMediaStore.Row(92, file.name, file = file))
        val uri = android.content.ContentUris.withAppendedId(FakeMediaStore.collection, 92)
        KeepMarks.set(app, listOf(untagged, kept), true)
        assertTrue(runCatching { BookmarkBackup.link(app, uri, restore = false) }.exceptionOrNull() is SecurityException)
        assertFalse(BookmarkBackup.linked(app))
        PickerGrants.offer(uri)
        BookmarkBackup.link(app, uri, restore = false)
        KeepMarks.set(app, listOf(kept), false)
        BookmarkBackup.sync(app)
        com.jemcik.jemrec.Prefs.of(app).edit().clear().commit()
        BookmarkBackup.link(app, uri, restore = true)
        KeepMarks.recover(app, setOf(untagged, kept), listOf(kept))
        assertEquals(setOf(untagged), KeepMarks.all(app))
        file.writeText("Another document")
        assertTrue(runCatching { BookmarkBackup.sync(app) }.isFailure)
        assertEquals("Another document", file.readText())
    }

    @Test fun backupRestoresLateFilesAndOverridesStaleTags() {
        KeepMarks.set(app, listOf(untagged, honor), true)
        KeepMarks.set(app, listOf(kept), false)
        val bytes = BookmarkBackup.encode(KeepMarks.snapshot(app))
        assertFalse(bytes.decodeToString().contains("Priya"))
        com.jemcik.jemrec.Prefs.of(app).edit().clear().commit()
        KeepMarks.restore(app, BookmarkBackup.decode(bytes))
        KeepMarks.recover(app, setOf(untagged, kept), listOf(kept))
        assertEquals(setOf(untagged), KeepMarks.all(app))
        KeepMarks.recover(app, setOf(honor), emptyList())
        assertEquals(setOf(untagged, honor), KeepMarks.all(app))
        KeepMarks.set(app, listOf(kept), true)
        assertTrue("+" + BookmarkBackup.id(kept) in KeepMarks.snapshot(app))
        assertTrue(runCatching { BookmarkBackup.decode(bytes.dropLast(1).toByteArray()) }.isFailure)
    }

    private fun saveAll() {
        save(message, RecordingTags.Facts(message = true, incoming = true))
        save(telegram, RecordingTags.Facts(incoming = true, caller = "Priya Raman"))
        save(kept, RecordingTags.Facts(incoming = false, kept = true))
        save(honor, RecordingTags.Facts(incoming = false))
        save(untagged, null)
    }

    private fun listed() = Recordings.list(app).associateBy { it.name }

    @Test fun editedCallerWinsOverFilenameAndNotificationAfterReinstall() {
        val name = "20261212_123456_out_botim_Detected Name.ogg"
        val facts = RecordingTags.Facts(caller = "Original", incoming = false, startedAt = 1234L)
        save(name, facts)
        val file = File(folder, name)
        val before = OggSamples.pages(file.readBytes())
        val row = listed().getValue(name)
        assertEquals(CallerEdit.Saved, RecordingCallerOverrides.edit(app, row, "First edit", true))
        KeepMarks.set(app, listOf(name), true)
        assertEquals(1, RecordingTags.writeKept(app, listOf(row)))
        val edited = "Олена = ☎️"
        assertEquals(CallerEdit.Saved, RecordingCallerOverrides.edit(app, row, " $edited ", true))
        assertEquals(facts.copy(editedCaller = edited, kept = true), file.inputStream().use { RecordingTags.read(it) })
        val after = OggSamples.pages(file.readBytes())
        assertEquals(before.size, after.size)
        before.indices.filter { it != 1 }.forEach { org.junit.Assert.assertArrayEquals(before[it], after[it]) }

        forgetInstallation()
        val restored = listed().getValue(name)
        assertEquals(edited, restored.title)
        assertTrue(restored.kept)
        assertEquals(edited, listed().getValue(name).title)
    }

    @Test fun upgradeCopiesExistingEditsEvenIfTheFileWasAlreadyRead() {
        val name = "20261212_123456_in_gochat.ogg"
        save(name, RecordingTags.Facts())
        Recordings.list(app, withCallers = false)
        assertTrue(name in RecordingTags.readNames(app))
        app.openOrCreateDatabase("recording_callers.db", 0, null).use { db ->
            db.execSQL("CREATE TABLE callers (recording_name TEXT PRIMARY KEY NOT NULL, caller TEXT NOT NULL)")
            db.execSQL("INSERT INTO callers VALUES (?, ?)", arrayOf(name, "Existing edit"))
            db.version = 1
        }
        assertEquals("Existing edit", listed().getValue(name).title)
        forgetInstallation()
        assertEquals("Existing edit", listed().getValue(name).title)
    }

    private fun forgetInstallation() {
        assertTrue(app.deleteDatabase("recording_callers.db"))
        app.getSharedPreferences("jemrec_tags_read", 0).edit().clear().commit()
        com.jemcik.jemrec.Prefs.of(app).edit().clear().commit()
    }

    @Test fun editingAnOlderMediaStoreRecordingRequestsAccessToOnlyThatFile() {
        FakeMediaStore.install()
        val name = "20261212_123456_in_gochat.ogg"
        val file = File(app.cacheDir, name).apply { writeBytes(splice(recording(), RecordingTags.Facts())) }
        FakeMediaStore.rows.add(FakeMediaStore.Row(93, name, notOurs = true, file = file))
        val row = listed().getValue(name)
        assertTrue(RecordingCallerOverrides.edit(app, row, "Updated", true) is CallerEdit.NeedsConsent)
        assertEquals(listOf(row.uri), FakeMediaStore.asked.single().uris)
        assertEquals("Updated", listed().getValue(name).title)
        FakeMediaStore.rows[0] = FakeMediaStore.Row(93, name, file = file)
        assertEquals(CallerEdit.Saved, RecordingCallerOverrides.edit(app, row, "Updated", false))
        forgetInstallation()
        assertEquals("Updated", listed().getValue(name).title)
    }

    @Test fun unsupportedOrOversizedEditsStayLocalAndNeverOverwriteAudioOrNewerEdits() {
        val name = "20261212_123456_in_gochat.ogg"
        save(name, RecordingTags.Facts(editedCaller = "Old"))
        val bare = "20261212_123457_out_botim.ogg"
        save(bare, null)
        save(untagged, null)
        val original = File(folder, name).readBytes()
        val row = listed().getValue(name)
        val long = "名".repeat(512)
        assertEquals(CallerEdit.LocalOnly, RecordingCallerOverrides.edit(app, listed().getValue(bare), "No tags", true))
        assertEquals(CallerEdit.LocalOnly, RecordingCallerOverrides.edit(app, row, long, true))
        org.junit.Assert.assertArrayEquals(original, File(folder, name).readBytes())
        app.getSharedPreferences("jemrec_tags_read", 0).edit().clear().commit()
        assertEquals(long, listed().getValue(name).title)
        assertEquals(CallerEdit.Failed, RecordingCallerOverrides.edit(app, listed().getValue(untagged), "No", true))
    }

    @Test fun afterAReinstallEachRecordingIsShownAsItWas() {
        saveAll()
        val list = listed()
        assertTrue(list.getValue(message).message)
        assertEquals("Priya Raman", list.getValue(telegram).caller)
        assertTrue(list.getValue(kept).kept)
        assertFalse(list.getValue(honor).incoming)
        // One with no tags of ours is listed as it always was.
        val plain = list.getValue(untagged)
        assertFalse(plain.message || plain.kept)
        assertEquals(setOf(message), MessageMarks.all(app))
        assertEquals(setOf(kept), KeepMarks.all(app))
    }

    @Test fun eachFileIsReadOnceAndThePreferencesSayAfterThat() {
        saveAll()
        listed()
        // Un-kept since: the list says so, not the file it read before.
        KeepMarks.set(app, listOf(kept), kept = false)
        assertFalse(listed().getValue(kept).kept)
    }

    @Test fun aNameNoLongerListedStaysReadUntil2000NewerHaveGone() {
        saveAll()
        listed()
        File(folder, telegram).delete()
        listed()
        assertTrue(telegram in RecordingTags.readNames(app))
        assertTrue(message in RecordingTags.readNames(app))
        // Newer than every file here, and gone: only the bound moves it.
        val after = FileNames.parse("20270101_000000_in.ogg")!!.startedAt
        val newer = (1..2000).map { RecordingStore.nameFor(java.util.Date(after + it * 1000L), incoming = true) }
        app.getSharedPreferences("jemrec_tags_read", android.content.Context.MODE_PRIVATE).edit()
            .putStringSet("names", RecordingTags.readNames(app) + newer).commit()
        listed()
        val read = RecordingTags.readNames(app)
        assertFalse(telegram in read)
        assertTrue(message in read)
        assertEquals(2000, newer.count { it in read })
    }

    @Test fun aFileThatCouldNotBeReadIsTriedAgain() {
        val gone = File(folder, message)
        val recording = Recordings.describe(message, android.net.Uri.fromFile(gone), 1, 1).copy(filePath = gone.absolutePath)
        RecordingTags.recover(app, listOf(recording))
        assertFalse(message in RecordingTags.readNames(app))
        save(message, RecordingTags.Facts(message = true, incoming = true))
        RecordingTags.recover(app, listOf(recording))
        assertTrue(message in RecordingTags.readNames(app))
        assertEquals(setOf(message), MessageMarks.all(app))
    }

    @Test fun aRowsTimeIsTheCallsNotTheFilesDate() {
        save(message, RecordingTags.Facts(message = true, incoming = true))
        // Written to just now - as marking it kept writes it.
        File(folder, message).setLastModified(System.currentTimeMillis())
        assertEquals(
            Recordings.whenLabel(FileNames.parse(message)!!.startedAt),
            listed().getValue(message).whenLabel,
        )
    }

    @Test fun theKeepMarkIsWrittenIntoTheFile() {
        save(message, RecordingTags.Facts(message = true, incoming = true))
        val recording = listed().getValue(message)
        KeepMarks.set(app, listOf(message), kept = true)
        assertEquals(1, RecordingTags.writeKept(app, listOf(recording)))
        assertEquals(
            RecordingTags.Facts(message = true, incoming = true, kept = true),
            RecordingTags.read(File(folder, message).inputStream()),
        )
        // A file with no room - from before - keeps its mark in the app only.
        save(untagged, null)
        KeepMarks.set(app, listOf(untagged), kept = true)
        assertEquals(0, RecordingTags.writeKept(app, listOf(listed().getValue(untagged))))
    }

    @Test fun aKeepMarkInTheFileOnlyEverAdds() {
        // Kept in the app before its file was first read; the file says not.
        KeepMarks.set(app, listOf(message), kept = true)
        save(message, RecordingTags.Facts(message = true, incoming = true))
        assertTrue(listed().getValue(message).kept)
        assertEquals(setOf(message), KeepMarks.all(app))
    }

    @Test fun aDirectionIsNotedOnlyWhereTheNameDoesNotSayIt() {
        saveAll()
        // The name says in; a file that says otherwise is not believed.
        val contrary = "20261024_101010_in.ogg"
        save(contrary, RecordingTags.Facts(incoming = false))
        val list = listed()
        assertEquals(mapOf(honor to false), FileNames.directions(app))
        assertTrue(list.getValue(contrary).incoming)
    }

    @Test fun aCallerIsNotedOnlyForAMessengerNameWithoutOne() {
        saveAll()
        // A phone call's caller comes from the call log, never from its tags.
        save(untagged, RecordingTags.Facts(incoming = false, caller = "Sam Lee"))
        // A messenger name that carries its caller keeps the name's.
        val named = "20261022_170000_in_telegram_Priya Raman.ogg"
        save(named, RecordingTags.Facts(incoming = true, caller = "Somebody Else"))
        val list = listed()
        assertEquals(mapOf(telegram to "Priya Raman"), FileNames.callers(app))
        assertEquals("Priya Raman", list.getValue(named).caller)
    }

    @Test fun aNameThatIsNotOursIsNeverRead() {
        val foreign = "voice-note.ogg"
        save(foreign, RecordingTags.Facts(message = true, kept = true))
        val row = listed().getValue(foreign)
        assertFalse(row.message || row.kept)
        assertFalse(foreign in RecordingTags.readNames(app))
        assertTrue(MessageMarks.all(app).isEmpty())
    }

    /** Kept in its file and un-kept since, on a file this app may not write -
     *  as after a reinstall, when Android counts the old install's files as
     *  nobody's: only the preferences say so. Root writes a read-only file all
     *  the same, so run as root this has nothing to show. */
    private fun unkeptInThePreferencesAlone() {
        save(kept, RecordingTags.Facts(incoming = false, kept = true))
        assertTrue(listed().getValue(kept).kept)
        val file = File(folder, kept).apply { setWritable(false) }
        assumeFalse("the tests run as root", file.canWrite())
        KeepMarks.set(app, listOf(kept), kept = false)
        assertEquals(0, RecordingTags.writeKept(app, listOf(listed().getValue(kept))))
        assertFalse(listed().getValue(kept).kept)
    }

    private fun stillUnkept() {
        assertFalse(listed().getValue(kept).kept)
        assertEquals(emptySet<String>(), KeepMarks.all(app))
    }

    @Test fun aRemovedKeepMarkStaysRemovedThroughRecentlyDeleted() {
        unkeptInThePreferencesAlone()
        val row = listed().getValue(kept)
        Trash.trash(app, row.uri, row.filePath, row.name)
        listed()
        Trash.restore(app, Trash.list(app).single())
        stillUnkept()
    }

    @Test fun aRemovedKeepMarkStaysRemovedWhenItsFileIsAwayAndReturns() {
        unkeptInThePreferencesAlone()
        // However it left the list - a query that failed, a permission taken
        // back, another folder chosen - it is not a new file when it returns.
        val away = File(app.cacheDir, kept)
        File(folder, kept).renameTo(away)
        assertFalse(kept in listed())
        away.renameTo(File(folder, kept))
        stillUnkept()
    }

    @Test fun theFileEndsAsThePreferencesWhateverOrderTheWritesRunIn() {
        save(message, RecordingTags.Facts(message = true, incoming = true))
        val recording = listed().getValue(message)
        // Kept, then not: the second tap's write runs first, the first's last.
        KeepMarks.set(app, listOf(message), kept = true)
        KeepMarks.set(app, listOf(message), kept = false)
        RecordingTags.writeKept(app, listOf(recording))
        RecordingTags.writeKept(app, listOf(recording))
        assertFalse(RecordingTags.read(File(folder, message).inputStream())!!.kept)
    }
}
