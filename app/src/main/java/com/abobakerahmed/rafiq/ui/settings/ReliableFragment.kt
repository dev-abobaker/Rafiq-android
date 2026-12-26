package com.abobakerahmed.rafiq.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.Fragment
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/** The honest state of everything that keeps the adhan firing, plus what Android cannot do. */
class ReliableFragment : Fragment(), com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private lateinit var headerBox: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, parent: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        // The header lives outside the scroll view, so it stays where it is while the page moves.
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground, android.graphics.Color.BLACK))
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), 0)
        }
        headerBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(headerBox)
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 26f))
        }
        scroll.addView(container)
        root.addView(scroll)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        prefs = Prefs(requireContext())
        build()
    }

    private fun build() {
        val ctx = requireContext()
        container.removeAllViews()

        // The shared band, with a back arrow as this page's own leading control.
        val back = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            rotation = 180f
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            val pad = Ui.dp(ctx, 2f)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 24f), Ui.dp(ctx, 24f))
            isClickable = true
            setOnClickListener { parentFragmentManager.popBackStack() }
        }
        headerBox.removeAllViews()
        headerBox.addView(com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.reliable_title, R.drawable.ic_shield, leading = back
        ))

        val states = card()
        content(states).addView(permissionRow(
            getString(R.string.reliable_exact),
            PrayerScheduler.canScheduleExact(ctx),
            getString(R.string.reliable_open)
        ) { openExactAlarmSettings() })
        content(states).addView(permissionRow(
            getString(R.string.reliable_notifications),
            NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
            getString(R.string.reliable_open)
        ) { openNotificationSettings() })
        content(states).addView(permissionRow(
            getString(R.string.reliable_battery),
            isBatteryExempt(),
            getString(R.string.reliable_open)
        ) { openBatterySettings() })
        container.addView(states)

        val armed = card()
        content(armed).addView(paragraph(armedText()))
        val rearm = MaterialButton(ctx).apply {
            text = getString(R.string.reliable_rearm)
            setOnClickListener {
                val count = PrayerScheduler.arm(ctx)
                Toast.makeText(ctx, getString(R.string.reliable_rearmed, com.abobakerahmed.rafiq.core.TimeFmt.digits(count)), Toast.LENGTH_SHORT).show()
                build()
            }
        }
        content(armed).addView(rearm, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 10f)
            marginStart = Ui.dp(ctx, 6f)
            bottomMargin = Ui.dp(ctx, 10f)
        })
        container.addView(armed)

        val oem = card()
        // The title row carries the collapse control, and the card opens folded.
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 4f))
            setOnClickListener {
                prefs.oemOpen = !prefs.oemOpen
                build()
            }
        }
        head.addView(sectionHeader(R.string.reliable_oem_title).apply {
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(ctx))
            rotation = if (prefs.oemOpen) 90f else -90f
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
        })
        content(oem).addView(head)
        if (prefs.oemOpen) {
            for (res in listOf(
                R.string.reliable_oem_xiaomi, R.string.reliable_oem_oppo, R.string.reliable_oem_vivo,
                R.string.reliable_oem_samsung, R.string.reliable_oem_huawei, R.string.reliable_oem_other
            )) {
                content(oem).addView(oemParagraph(getString(res)))
            }
        }
        container.addView(oem)

        val limits = card()
        content(limits).addView(sectionHeader(R.string.reliable_limits_title).apply {
            setPadding(0, 0, 0, Ui.dp(ctx, 2f))
        })
        // This is the card about what Android will not allow: one small faint line.
        content(limits).addView(TextView(requireContext()).apply {
            setText(R.string.reliable_limits_body)
            textSize = 10.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Ui.onSurfaceVariant(requireContext()).let { c ->
                android.graphics.Color.argb(
                    150, android.graphics.Color.red(c),
                    android.graphics.Color.green(c), android.graphics.Color.blue(c)
                )
            })
            setPadding(0, Ui.dp(requireContext(), 2f), 0, Ui.dp(requireContext(), 2f))
        })
        container.addView(limits)
    }

    private fun armedText(): String {
        val count = prefs.armedCount
        val at = prefs.lastArmAt
        if (count <= 0 || at <= 0L) return getString(R.string.reliable_armed_none)
        val ageHours = (System.currentTimeMillis() - at) / 3_600_000L
        return if (ageHours > 48) {
            getString(R.string.reliable_armed_stale, TimeFmt.dateTime(at))
        } else {
            getString(R.string.reliable_armed_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(count), TimeFmt.dateTime(at))
        }
    }

    private fun isBatteryExempt(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = requireContext().getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(requireContext().packageName)
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${requireContext().packageName}")))
        }
    }

    private fun openNotificationSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
            )
        }
    }

    private fun openBatterySettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${requireContext().packageName}"))
            )
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    private fun card() = MaterialCardView(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.dp(requireContext(), 12f) }
        setCardBackgroundColor(Ui.color(requireContext(), com.google.android.material.R.attr.colorSurfaceContainer))
        radius = Ui.dp(requireContext(), 20f).toFloat()
        strokeWidth = Ui.dp(requireContext(), 1f)
        strokeColor = Ui.outline(requireContext())
        cardElevation = 0f
        addView(LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(requireContext(), 14f), Ui.dp(requireContext(), 8f), Ui.dp(requireContext(), 14f), Ui.dp(requireContext(), 10f))
        })
    }

    private fun content(card: MaterialCardView) = card.getChildAt(0) as LinearLayout

    private fun divider() = View(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        setBackgroundColor(Ui.outline(requireContext()))
    }

    /**
     * One device's instructions: the make in the accent, the arrows between the steps in the
     * accent, and the steps themselves faint, so the eye follows the path rather than the words.
     */
    /**
     * What Android will not let the app do on each phone maker: one small faint line, the rest of
     * the instruction a tap away, so the page stays readable and short.
     */
    /**
     * One maker's instruction: the company or phone name in the accent, the arrow and the steps
     * faint, the whole thing readable at normal size.
     */
    private fun oemParagraph(text: String) = TextView(requireContext()).apply {
        val cut = text.indexOfAny(charArrayOf(':', '：'))
        if (cut > 0) {
            val head = android.text.SpannableString(text)
            head.setSpan(
                android.text.style.ForegroundColorSpan(Ui.primary(requireContext())),
                0, cut, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            val faint = Ui.onSurfaceVariant(requireContext()).let { c ->
                android.graphics.Color.argb(
                    150, android.graphics.Color.red(c),
                    android.graphics.Color.green(c), android.graphics.Color.blue(c)
                )
            }
            head.setSpan(
                android.text.style.ForegroundColorSpan(faint),
                cut, head.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            this.text = head
        } else {
            this.text = text
            setTextColor(Ui.onSurfaceVariant(requireContext()))
        }
        textSize = 12f
        setPadding(0, Ui.dp(requireContext(), 6f), 0, Ui.dp(requireContext(), 2f))
        setLineSpacing(Ui.dp(requireContext(), 2f).toFloat(), 1f)
    }

    private fun paragraph(text: String, muted: Boolean = false) = TextView(requireContext()).apply {
        if (text.isBlank()) {
            visibility = View.GONE
        }
        this.text = text
        setTextAppearance(R.style.TextAppearance_Rafiq_Body)
        setTextColor(if (muted) Ui.onSurfaceVariant(requireContext()) else Ui.onSurface(requireContext()))
        setPadding(0, Ui.dp(requireContext(), 8f), 0, Ui.dp(requireContext(), 8f))
        setLineSpacing(Ui.dp(requireContext(), 3f).toFloat(), 1f)
    }

    private fun sectionHeader(res: Int) = TextView(requireContext()).apply {
        setText(res)
        setTextAppearance(R.style.TextAppearance_Rafiq_Section)
        setPadding(0, Ui.dp(requireContext(), 20f), 0, Ui.dp(requireContext(), 4f))
    }

    private fun permissionRow(label: String, granted: Boolean, action: String, onClick: () -> Unit): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 56f)
            setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 6f))
        }
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
        })
        texts.addView(TextView(ctx).apply {
            text = getString(if (granted) R.string.reliable_granted else R.string.reliable_missing)
            setTextAppearance(R.style.TextAppearance_Rafiq_Label)
            setTextColor(if (granted) Ui.primary(ctx) else 0xFFB3261E.toInt())
        })
        val button = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = action
            isAllCaps = false
            setOnClickListener { onClick() }
        }
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button)
        return row
    }
}
