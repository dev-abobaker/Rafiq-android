package com.abobakerahmed.rafiq.ui.location

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.fragment.app.commitNow
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.settings.SettingsFragment

/**
 * «طريقة حساب الصلوات» as its own page, opened from the row under the current-location card. It
 * carries the same settings section the app has always had, so there is one copy of every row.
 */
class PrayerCalcActivity : BaseActivity() {

    companion object {
        private const val TAG = "prayer-calc-page"

        fun intent(context: Context): Intent =
            Intent(context, PrayerCalcActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = FrameLayout(this).apply { id = android.view.View.generateViewId() }
        setContentView(host)
        if (supportFragmentManager.findFragmentByTag(TAG) == null) {
            supportFragmentManager.commitNow {
                add(
                    host.id,
                    SettingsFragment().apply {
                        arguments = Bundle().apply {
                            putString(SettingsFragment.ARG_SECTION, "prayerCalc")
                        }
                    },
                    TAG
                )
            }
        }
    }

}
