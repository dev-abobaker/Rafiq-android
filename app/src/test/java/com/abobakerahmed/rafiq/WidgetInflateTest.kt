package com.abobakerahmed.rafiq

import android.content.Context
import android.view.LayoutInflater
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WidgetInflateTest {

    @Test
    fun inflateWidgets() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        for (id in intArrayOf(R.layout.widget_rafiq, R.layout.widget_rafiq_sys, R.layout.widget_rafiq_small, R.layout.widget_rafiq_small_sys)) {
            try {
                LayoutInflater.from(ctx).inflate(id, null)
                println("OK $id")
            } catch (t: Throwable) {
                println("FAIL $id: " + t)
                var c: Throwable? = t.cause
                while (c != null) { println("  caused by: $c"); c = c.cause }
            }
        }
    }
}
