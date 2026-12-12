package com.jemcik.jemrec.calls

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class BotimCallNotesTest {
    private val app = RuntimeEnvironment.getApplication()
    private val botim = VoipApps.BOTIM_PACKAGE
    private val start = 1_795_000_000_000L

    @Before fun enableBotimNames() {
        shadowOf(app.packageManager).installPackage(PackageInfo().apply {
            packageName = "com.android.shell"
            applicationInfo = ApplicationInfo().apply { packageName = "com.android.shell" }
            requestedPermissions = arrayOf("android.permission.CAPTURE_VOICE_COMMUNICATION_OUTPUT")
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        })
        VoipApps.setEnabled(app, botim, true)
        VoipCallNotes.setEnabled(app, true)
    }

    @Test fun botimRingingTitleNamesTheCallerWithoutAFullScreenIntent() {
        post(1030, start - 10_000, call("Incoming"))
        post(1030, start - 5_000, call("Amal Hassan", "Incoming"))
        post(1028, start, call("BOTIM", "Voice Call"))

        val note = VoipCallNotes.find(app, botim, start)
        assertEquals("Amal Hassan", note?.name)
        assertEquals(true, note?.incoming)
    }

    @Test fun botimOngoingTitleNamesTheOtherPersonAfterAnOutgoingPlaceholder() {
        val outgoing = call("Outgoing").apply {
            fullScreenIntent = PendingIntent.getActivity(app, 0, Intent("test.call"), PendingIntent.FLAG_IMMUTABLE)
        }
        post(1030, start - 2_000, outgoing)
        post(1028, start, call("Omar Ali", "Video Call").apply {
            category = null
            flags = Notification.FLAG_FOREGROUND_SERVICE
        })

        val note = VoipCallNotes.find(app, botim, start)
        assertEquals("Omar Ali", note?.name)
        assertEquals(false, note?.incoming)
    }

    @Test fun botimStatusTextIsNeverSavedAsTheCaller() {
        post(1030, start - 5_000, call("Incoming"))
        post(1028, start, call("Ongoing Call", "Voice Call"))

        assertNull(VoipCallNotes.find(app, botim, start)?.name)
    }

    @Test fun botimOngoingStatusDoesNotDisplaceTheCallerFromTheRing() {
        post(1030, start - 5_000, call("Amal Hassan", "Incoming"))
        post(1028, start, call("Ongoing Call"))

        val note = VoipCallNotes.find(app, botim, start)
        assertEquals("Amal Hassan", note?.name)
        assertEquals(true, note?.incoming)
    }

    @Test fun legacyOngoingNotesDoNotSupplyACaller() {
        val encoded = VoipCallNotes.encode(VoipCallNotes.Note(botim, start, "Ongoing Call", null))
        assertNull(VoipCallNotes.decode(encoded)?.name)
    }

    @Test fun botimChatNotificationsAndDisabledNamesAreIgnored() {
        post(201, start, call("Omar Ali", "See you later").apply {
            category = Notification.CATEGORY_MESSAGE
            flags = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
        })
        assertNull(VoipCallNotes.find(app, botim, start))

        VoipCallNotes.setEnabled(app, false)
        post(1030, start, call("Amal Hassan", "Incoming"))
        assertNull(VoipCallNotes.find(app, botim, start))
    }

    private fun call(title: String, text: String? = null): Notification =
        Notification.Builder(app, "test-call")
            .setCategory(Notification.CATEGORY_CALL)
            .setContentTitle(title)
            .setContentText(text)
            .build()

    private fun post(id: Int, time: Long, notification: Notification) =
        VoipCallNotes.observe(app, botim, id, time, notification)
}
