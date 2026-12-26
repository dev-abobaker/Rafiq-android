package com.abobakerahmed.rafiq

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.audio.AdhanService
import com.abobakerahmed.rafiq.audio.AlertService
import com.abobakerahmed.rafiq.core.AlarmNow
import com.abobakerahmed.rafiq.core.AlertSession
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Reminders
import com.abobakerahmed.rafiq.core.VolumeActions
import com.abobakerahmed.rafiq.core.VolumeWatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * The four actions he defined, each checked on its own against every kind of sound.
 *
 * «لا شيء» changes nothing; «غفوة» postpones an alarm or occasion by its own minutes and mutes
 * anything else; «إيقاف المنبه» stops whatever is sounding; «مستوى الصوت» steps the stream the sound
 * is really on. Nothing happens when the app is silent, so the keys stay the phone's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class VolumeActionsTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs: Prefs get() = Prefs(ctx)
    private val app: android.app.Application get() = ApplicationProvider.getApplicationContext()

    @After
    fun silenceEverything() {
        AdhanService.setPlaying(false)
        AlertService.setPlaying(false)
        AlarmNow.clear()
        AlertSession.stop()
    }

    private fun nextService(): android.content.Intent? = Shadows.shadowOf(app).nextStartedService

    private fun key(code: Int = KeyEvent.KEYCODE_VOLUME_DOWN) = VolumeActions.handle(ctx, code)

    @Test
    fun nothingChangesNothing() {
        prefs.volumeAction = Reminders.VOLUME_NOTHING
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 4, 0)
        AdhanService.setPlaying(true)

        assertTrue("the key is taken so the phone does not move the volume", key())
        assertNull("no sound is touched", nextService())
        assertEquals("the volume is untouched", 4, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun nothingPutsBackAVolumeThePhoneMovedWhileWeWereSounding() {
        prefs.volumeAction = Reminders.VOLUME_NOTHING
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        AdhanService.setPlaying(true)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0)
        assertTrue(VolumeActions.onVolumeChangedOutsideTheApp(ctx, AudioManager.STREAM_MUSIC, 4))
        assertEquals("put back as it was", 4, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    @Test
    fun snoozePostponesAnAlarmByItsOwnMinutes() {
        prefs.volumeAction = Reminders.VOLUME_SNOOZE
        var postponed = false
        AlarmNow.playing = true
        AlarmNow.postpone = { postponed = true }
        AlarmNow.silence = { }

        assertTrue(key())
        assertTrue("the alarm is postponed", postponed)
        assertNull("and not stopped", nextService())
    }

    @Test
    fun snoozeMutesEverythingElse() {
        prefs.volumeAction = Reminders.VOLUME_SNOOZE
        AlertService.setPlaying(true)
        assertTrue(key())
        assertEquals("the alert is muted, not stopped", AlertService.ACTION_MUTE, nextService()?.action)
    }

    @Test
    fun stopStopsWhicheverSoundIsPlaying() {
        prefs.volumeAction = Reminders.VOLUME_STOP

        AlertService.setPlaying(true)
        assertTrue(key())
        assertEquals("the alert stops", AlertService.ACTION_STOP, nextService()?.action)
        AlertService.setPlaying(false)

        AdhanService.setPlaying(true)
        assertTrue(key())
        assertEquals("the adhan stops", AdhanService.ACTION_STOP, nextService()?.action)
        AdhanService.setPlaying(false)

        var silenced = false
        AlarmNow.playing = true
        AlarmNow.silence = { silenced = true }
        assertTrue(key())
        assertTrue("the alarm is silenced", silenced)
    }

    @Test
    fun levelStepsTheStreamTheSoundIsOn() {
        prefs.volumeAction = Reminders.VOLUME_LEVEL
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // The alert is set to play on the notification stream, so that is the one that must move.
        AlertService.setPlaying(true)
        AlertService.setStream(AudioManager.STREAM_NOTIFICATION)
        audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 3, 0)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 6, 0)

        assertTrue(key(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals("one step up on the sound's own stream", 4, audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION))
        assertEquals("and the alarm stream is left alone", 6, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun theLeftoverValuesActOnNothing() {
        AdhanService.setPlaying(true)
        for (leftover in listOf(Reminders.VOLUME_MUTE, Reminders.VOLUME_IGNORE)) {
            prefs.volumeAction = leftover
            assertFalse("$leftover is not one of the four", key())
            assertNull(nextService())
        }
    }

    @Test
    fun theKeysAreThePhonesWhenNothingSounds() {
        prefs.volumeAction = Reminders.VOLUME_STOP
        assertFalse(key())
        assertFalse(VolumeActions.onVolumeChangedOutsideTheApp(ctx, AudioManager.STREAM_MUSIC, 5))
    }

    @Test
    fun aKeyOnTheMainScreenStopsTheAlert() {
        prefs.volumeAction = Reminders.VOLUME_STOP
        val activity = org.robolectric.Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.MainActivity::class.java
        ).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        AlertService.setPlaying(true)
        assertTrue(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
        assertEquals("the alert is stopped", AlertService.ACTION_STOP, nextService()?.action)
    }

    @Test
    fun theFullScreenAdhanAndDuaScreensTakeTheVolumeKey() {
        for (screen in listOf(
            com.abobakerahmed.rafiq.ui.adhan.AdhanActivity::class.java,
            com.abobakerahmed.rafiq.ui.adhan.DuaAfterAdhanActivity::class.java
        )) {
            screen.getDeclaredMethod("onKeyDown", Int::class.javaPrimitiveType, android.view.KeyEvent::class.java)
        }
    }

    @Test
    fun theSessionAndTheWatchExistOnlyWhileSomethingSounds() {
        assertFalse(AlertSession.active)
        assertFalse(VolumeWatcher.active)
        AdhanService.setPlaying(true)
        AlertSession.start(ctx)
        assertTrue(AlertSession.active)
        assertTrue(VolumeWatcher.active)
        AdhanService.setPlaying(false)
        AlertSession.stopIfSilent()
        assertFalse(AlertSession.active)
        assertFalse(VolumeWatcher.active)
    }

    @Test
    fun stopClosesTheScreensASoundOpened() {
        prefs.volumeAction = Reminders.VOLUME_STOP
        AlertService.setPlaying(true)
        VolumeActions.handle(ctx, KeyEvent.KEYCODE_VOLUME_DOWN)
        val sent = Shadows.shadowOf(app).broadcastIntents
        assertTrue(
            "the full-screen adhan and duʿa screens are told to close",
            sent.any { it.action == com.abobakerahmed.rafiq.core.SoundScreens.ACTION_CLOSE }
        )
    }

    @Test
    fun theAdhansStopLeavesNothingBehind() {
        prefs.volumeAction = Reminders.VOLUME_STOP
        AdhanService.setPlaying(true)
        VolumeActions.handle(ctx, KeyEvent.KEYCODE_VOLUME_DOWN)
        val intent = nextService()
        assertEquals(AdhanService.ACTION_STOP, intent?.action)
        assertTrue(
            "the notification goes at once, not after his configured delay",
            intent?.getBooleanExtra(AdhanService.EXTRA_NOW, false) == true
        )
    }
}
