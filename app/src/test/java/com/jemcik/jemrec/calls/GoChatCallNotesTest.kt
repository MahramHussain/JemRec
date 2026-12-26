package com.jemcik.jemrec.calls

import android.app.Notification
import android.app.Person
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.jemcik.jemrec.recordings.FileNames
import com.jemcik.jemrec.recordings.RecordingSaver
import com.jemcik.jemrec.recordings.SaverFakes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class GoChatCallNotesTest {
    private val app = RuntimeEnvironment.getApplication()
    private val pkg = "net.gochat.app"
    private val start = 1_795_000_000_000L

    @Before fun enableGoChat() {
        shadowOf(app.packageManager).installPackage(PackageInfo().apply {
            packageName = "com.android.shell"
            applicationInfo = ApplicationInfo().apply { packageName = "com.android.shell" }
            requestedPermissions = arrayOf("android.permission.CAPTURE_VOICE_COMMUNICATION_OUTPUT")
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        })
        VoipApps.setEnabled(app, pkg, true)
        VoipCallNotes.setEnabled(app, true)
    }

    private fun call(title: String, text: String) = Notification.Builder(app, "calls")
        .setCategory(Notification.CATEGORY_CALL).setContentTitle(title).setContentText(text).build()

    private fun post(n: Notification, at: Long = start) = VoipCallNotes.observe(app, pkg, 42, at, n)

    @Test fun theRingNamesTheSavedFileAndTheAudioSurvives() {
        assertEquals(pkg, VoipApps.wire(app))
        post(call("Incoming video call", "أمل حسن"), start - 5_000)
        post(call("GoChat Messenger", "Ongoing call"))
        val recorder = SaverFakes(app)
        recorder.install(start + 10_000)
        try {
            val file = "jemrec_rec_${start}_voip-net.gochat.app.dat"
            recorder.files[file] = SaverFakes.stream(10)
            val saved = runBlocking { RecordingSaver.save(app, file, incoming = false) } as RecordingSaver.Outcome.Saved
            assertTrue(saved.incoming)
            assertTrue(saved.name.endsWith("_in_gochat_أمل حسن.ogg"))
            assertEquals("أمل حسن", FileNames.parse(saved.name)?.caller)
            assertArrayEquals(SaverFakes.content(0 until 10), recorder.file(saved.name).readBytes())
        } finally {
            recorder.restore()
        }
    }

    @Test fun explicitDateOnlyChoiceStillKeepsTheCallerInTheLibrary() {
        FileNames.setFormat(app, FileNames.Format.DATE)
        post(call("GoChat", "Calling Omar Ali | Cancel"))
        val recorder = SaverFakes(app)
        recorder.install(start + 10_000)
        try {
            val file = "jemrec_rec_${start}_out_voip-net.gochat.app.dat"
            recorder.files[file] = SaverFakes.stream(10)
            val saved = runBlocking { RecordingSaver.save(app, file, incoming = false) } as RecordingSaver.Outcome.Saved
            assertTrue(saved.name.endsWith("_out_gochat.ogg"))
            assertEquals("Omar Ali", FileNames.callers(app)[saved.name])
        } finally {
            recorder.restore()
        }
    }

    @Test fun goChatCallControlsAreNotPartOfTheName() {
        val goChat = VoipApps.byPackage(pkg)
        fun caller(title: String, text: String) = VoipCallNotes.callerIn(goChat, null, title, text)
        assertEquals("Ali H.", caller("GoChat", "Calling Ali H. | Cancel"))
        assertEquals("Maya", caller("Video call to Maya", "Ringing"))
        assertEquals("أمل", caller("جاري الاتصال أمل | إلغاء", "يرن"))
        assertEquals("प्रिया", caller("प्रिया पर कॉल किया जा रहा है | रद्द करना", "रिंगिंग"))
        assertEquals("Chris", caller("In call • Tap to return", "Chris"))
        assertNull(caller("Ongoing voice call", "In call • Tap to return"))
        assertNull(caller("مكالمة صوتية جارية", "داخل المكالمة • اضغط للعودة"))
        assertNull(caller("चल रही वीडियो कॉल", "कॉल में • वापस लौटने के लिए टैप करें"))
    }

    @Test fun androidsCallPersonComesFirst() {
        post(call("Other title", "Other text").apply {
            extras.putParcelable(Notification.EXTRA_CALL_PERSON, Person.Builder().setName("Maya Ali").build())
            extras.putInt(Notification.EXTRA_CALL_TYPE, Notification.CallStyle.CALL_TYPE_ONGOING)
        })
        assertEquals("Maya Ali", VoipCallNotes.find(app, pkg, start)?.name)
    }

    @Test fun ongoingServiceCanNameAnOutgoingCaller() {
        post(call("Calling…", "00:03"))
        assertNull(VoipCallNotes.find(app, pkg, start)?.name)
        post(call("Omar Ali", "Voice call").apply {
            category = null
            flags = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
        }, start + 1_000)
        val note = VoipCallNotes.find(app, pkg, start)
        assertEquals("Omar Ali", note?.name)
        assertEquals(false, note?.incoming)
    }

    @Test fun messagesMissedCallsAndDisabledSwitchesNeverSupplyNames() {
        post(call("Upload", "Private document").apply {
            category = null
            flags = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
        })
        for (kind in listOf(Notification.CATEGORY_MESSAGE, Notification.CATEGORY_MISSED_CALL)) {
            post(call("Unrelated", "Private text").apply {
                category = kind
                flags = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
            })
        }
        assertNull(VoipCallNotes.find(app, pkg, start))
        VoipApps.setEnabled(app, pkg, false)
        post(call("Amal", "Incoming call"))
        assertNull(VoipCallNotes.find(app, pkg, start))
        VoipApps.setEnabled(app, pkg, true)
        VoipCallNotes.setEnabled(app, false)
        post(call("Amal", "Incoming call"))
        assertNull(VoipCallNotes.find(app, pkg, start))
    }
}
