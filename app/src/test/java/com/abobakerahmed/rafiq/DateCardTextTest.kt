package com.abobakerahmed.rafiq

import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.ThemeMode
import com.abobakerahmed.rafiq.ui.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateCardTextTest {

    @Test
    fun whatTheDateCardActuallySays() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.theme = ThemeMode.CHARCOAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val greg = activity.findViewById<TextView>(R.id.greg_date).text
        val hijri = activity.findViewById<TextView>(R.id.hijri_date).text
        val nextTime = activity.findViewById<TextView>(R.id.next_time).text
        println("GREG=[" + greg + "] ascii=" + greg.any { it in '0'..'9' })
        println("HIJRI=[" + hijri + "] ascii=" + hijri.any { it in '0'..'9' })
        println("NEXTTIME=[" + nextTime + "] ascii=" + nextTime.any { it in '0'..'9' })
    }
}
