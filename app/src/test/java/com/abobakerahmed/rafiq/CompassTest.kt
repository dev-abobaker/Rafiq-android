package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prefs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

/** The qibla compass: does it find a sensor, does it get a bearing, and does it draw. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompassTest {

    @Test
    fun compassWorks() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sm = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
        println("COMPASS rotation=" + sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) +
            " game=" + sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) +
            " geomagnetic=" + sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR) +
            " accel=" + sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) +
            " magnet=" + sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD))
        val activity = Robolectric.buildActivity(com.abobakerahmed.rafiq.ui.MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        val compass = activity.findViewById<View>(R.id.compass)
        println("COMPASS view=" + compass + " size=" + compass.width + "x" + compass.height)
        val bearing = activity.findViewById<TextView>(R.id.qibla_bearing)?.text
        val heading = activity.findViewById<TextView>(R.id.qibla_heading)?.text
        val line = activity.findViewById<TextView>(R.id.direction_line)?.text
        println("COMPASS bearing=$bearing heading=$heading line=$line")
        // The sensor is the phone's; the drawing is ours. Give the dial a heading and draw it.
        (compass as? com.abobakerahmed.rafiq.ui.home.CompassView)?.heading = 42.0
        if (compass.width > 0) {
            val bmp = Bitmap.createBitmap(compass.width, compass.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF1E1E1E.toInt())
            compass.draw(canvas)
            FileOutputStream(File("/tmp/shots/compass.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            var gold = 0
            for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
                val c = bmp.getPixel(x, y)
                val r = (c shr 16 and 0xFF); val g = (c shr 8 and 0xFF); val bl = (c and 0xFF)
                if (r > 150 && g > 110 && g < 200 && bl < 150 && r > bl + 40) gold++
            }
            println("COMPASS accent pixels=$gold")
        }
    }
}
