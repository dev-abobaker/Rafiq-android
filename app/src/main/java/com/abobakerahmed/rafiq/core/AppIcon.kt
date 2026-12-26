package com.abobakerahmed.rafiq.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.abobakerahmed.rafiq.R

/**
 * The launcher icon, chosen by him and nothing else.
 *
 * Every variant is an activity-alias of the splash activity with its own icon. Exactly one alias is
 * enabled at a time: switching enables the chosen one and disables the rest, so the launcher keeps a
 * single working entry and no duplicate. If anything is ever inconsistent — an update, a restore, a
 * crash mid-switch — [ensureOne] puts it right on the next start, because a phone with no icon is
 * worse than any wrong one.
 */
object AppIcon {

    /**
     * The styles, numbered as he names them: «أيقونة 1» is the first style ever shipped, «أيقونة 2»
     * the second, and so on. The number is the style's own and never changes when the order does.
     */
    fun label(context: Context, index: Int): String =
        context.getString(R.string.icon_style_n, TimeFmt.digits((index.coerceIn(0, VARIANTS.lastIndex) + 1).toString()))

    /**
     * The order the list is shown in: «أيقونة 2» first, because it is the one he opens on, then the
     * rest in their own numbers. The number stays the style's own, so the list is not renumbered.
     */
    fun order(): List<Int> = VARIANTS.indices.toList()

    /**
     * The ten styles, in his order and his numbering: «أيقونة 1» is the default and comes first, and
     * the rest follow. Each entry is the label and the activity-alias that enables that picture.
     */
    val VARIANTS: List<Pair<Int, String>> = listOf(
        R.string.icon_1 to ".IconCharcoalOnGold",
        R.string.icon_2 to ".IconGoldOnCharcoal",
        R.string.icon_3 to ".IconGreenGold",
        R.string.icon_4 to ".IconGoldWhite",
        R.string.icon_5 to ".IconRoyalSilver",
        R.string.icon_6 to ".IconBurgundyGold",
        R.string.icon_7 to ".IconTealGold",
        R.string.icon_8 to ".IconWarmBrownBeige",
        R.string.icon_9 to ".IconLantern",
        R.string.icon_10 to ".IconMono"
    )

    /**
     * Aliases from before the ten styles. They are never offered again, but a phone that was on one
     * of them must have it switched off when it moves to a style, or two entries would sit on his
     * home screen.
     */
    private val LEGACY: List<String> = listOf(".IconDefault", ".IconCharcoalOnSilver", ".IconSilverOnCharcoal")

    /**
     * The number a choice made under the old seven-entry list keeps: the same picture, under its new
     * number. Without this, an install that had «فحمي على ذهبي» chosen would quietly become a
     * different icon the moment the list was reordered.
     */
    private val FROM_OLD = mapOf(0 to 0, 1 to 1, 2 to 0, 3 to 0, 4 to 1, 5 to 8, 6 to 9)

    /** The icon each variant draws, for the preview. */
    fun iconRes(index: Int): Int = when (index.coerceIn(0, VARIANTS.lastIndex)) {
        1 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_gold_on_charcoal
        2 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_green_gold
        3 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_gold_white
        4 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_royal_silver
        5 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_burgundy_gold
        6 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_teal_gold
        7 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_warmbrown_beige
        8 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_lantern
        9 -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_mono
        else -> com.abobakerahmed.rafiq.R.mipmap.ic_launcher_charcoal_on_gold
    }

    /**
     * Whether a style paints a background at all. «أيقونة 10» is the mark alone, with an empty
     * background layer, so its previews must not pretend there is a plate behind it.
     */
    fun hasBackground(index: Int): Boolean = index.coerceIn(0, VARIANTS.lastIndex) != 9

    /** The style the app opens on: «أيقونة 1», which is also first in the list. */
    const val DEFAULT = 0
    const val LANTERN = 8

    /** The numbering scheme in force. 2 is the ten styles; 1 was the old seven. */
    private const val SCHEME = 2
    private const val KEY_SCHEME = "app_icon_scheme"

    private fun component(context: Context, alias: String) = ComponentName(context, context.packageName + alias)

    /**
     * Whether the phone has that variant switched on.
     *
     * A component that has never been touched reports DEFAULT, which means "as the manifest says".
     * Only the first alias is declared enabled, so DEFAULT is "on" for it and "off" for the rest.
     * Reading DEFAULT as off is what made the app believe the default variant had failed to switch
     * on and report it, while the icon itself was fine.
     */
    private fun isOn(context: Context, variant: Int): Boolean {
        val state = runCatching {
            context.packageManager.getComponentEnabledSetting(component(context, VARIANTS[variant].second))
        }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && variant == DEFAULT)
    }

    /**
     * The variant in force right now, read from the phone. A component that has never been touched
     * reports DEFAULT, which for the first entry means "on", so the read is done per variant rather
     * than by scanning for the first one that looks enabled.
     */
    fun enabled(context: Context): Int {
        for (index in VARIANTS.indices) if (isOn(context, index)) return index
        return DEFAULT
    }

    /** Switches the launcher to one variant, and only that one. */
    /** Moves a choice made under the old seven-entry list to the number of the same picture. */
    fun migrate(context: Context) {
        val prefs = Prefs(context)
        if (prefs.sp.getInt(KEY_SCHEME, 0) >= SCHEME) return
        val old = prefs.appIcon
        prefs.appIcon = FROM_OLD[old] ?: DEFAULT
        prefs.sp.edit().putInt(KEY_SCHEME, SCHEME).apply()
    }

    /** Called wherever the icon is read, so an old choice is moved before it can be shown. */
    fun ensure(context: Context): Int {
        migrate(context)
        return enabled(context)
    }

    fun apply(context: Context, variant: Int) {
        val chosen = variant.coerceIn(0, VARIANTS.lastIndex)
        // The choice is recorded first: if the phone refuses the switch, he still sees what he
        // picked and the next start tries again, rather than the pick disappearing.
        Prefs(context).appIcon = chosen
        setComponent(context, chosen)
    }

    /**
     * The components only, without recording anything: the Ramadan switch uses this, so the icon it
     * shows is never mistaken for the icon he chose.
     */
    private fun setComponent(context: Context, variant: Int) {
        val chosen = variant.coerceIn(0, VARIANTS.lastIndex)
        val previous = enabled(context)
        val pm = context.packageManager
        val failures = ArrayList<String>()

        // Aliases from the old list are switched off, so a phone that was on one of them cannot end
        // up with two entries on its home screen.
        for (alias in LEGACY) {
            runCatching {
                pm.setComponentEnabledSetting(
                    component(context, alias), PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        fun switch(index: Int, state: Int) {
            runCatching {
                pm.setComponentEnabledSetting(
                    component(context, VARIANTS[index].second), state, PackageManager.DONT_KILL_APP
                )
            }.onFailure { failures.add(VARIANTS[index].second + ": " + it.javaClass.simpleName + " " + (it.message ?: "")) }
        }

        // Does the phone even know this component? A name mismatch would fail exactly like a
        // refusal, and the two need telling apart.
        // MATCH_DISABLED_COMPONENTS matters: without it a component that is declared disabled is
        // reported as missing, which is exactly how a healthy alias looked broken.
        runCatching {
            pm.getActivityInfo(
                component(context, VARIANTS[chosen].second),
                android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS
            )
        }
            .onFailure { failures.add("component not found: " + VARIANTS[chosen].second + " " + (it.message ?: "")) }

        // Off first, then on: a launcher that sees two entries can keep the old one, and a launcher
        // that sees none can drop the shortcut.
        for (index in VARIANTS.indices) {
            if (index == chosen) continue
            switch(index, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
        var on = false
        for (attempt in 1..2) {
            switch(chosen, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            // The package manager can answer with the old value in the same instant, so the state
            // is read back after the call returns, twice, before it is called a failure.
            if (isOn(context, chosen)) { on = true; break }
        }
        if (on) {
            Prefs(context).iconSwitchError = ""
            return
        }
        // Never leave him without an icon: put the previous one back before reporting.
        switch(previous, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        Prefs(context).iconSwitchError =
            "variant $chosen: " + failures.joinToString("; ").take(200).ifEmpty { "no error was raised, the state simply did not change" }
    }

    /** What should be showing right now: his choice, except that the default follows Ramadan. */
    fun expected(context: Context, now: Long = System.currentTimeMillis()): Int {
        val chosen = Prefs(context).appIcon
        return if (chosen == DEFAULT && inRamadan(now)) LANTERN else chosen
    }

    /** What the launcher shows should be what he chose, and always exactly one entry. */
    fun ensureOne(context: Context, now: Long = System.currentTimeMillis()) {
        val wanted = expected(context, now)
        if (!isOn(context, wanted)) setComponent(context, wanted)
    }

    /** Ramadan runs from 1 Ramadan to 1 Shawwal in the app's own Hijri conversion. */
    fun inRamadan(millis: Long): Boolean {
        val (_, month, _) = Dates.hijriParts(millis)
        return month == 8 // Ramadan is the ninth month, zero-based here
    }

    /**
     * The Ramadan icon, without ever touching his own choice: it applies only while the stored
     * choice is the default, and it goes back to the default the day Ramadan ends.
     */
    fun applyRamadan(context: Context, now: Long = System.currentTimeMillis()) {
        val wanted = expected(context, now)
        if (enabled(context) != wanted) setComponent(context, wanted)
    }

    /**
     * One inexact alarm a day, non-wakeup, so the boundary is crossed even if he never opens the
     * app: no service, no wake lock, no exact alarm. A sleeping phone catches up on its next wake.
     */
    fun arm(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
        val intent = Intent(context, com.abobakerahmed.rafiq.core.IconReceiver::class.java)
        val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
            (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                android.app.PendingIntent.FLAG_IMMUTABLE else 0)
        val pending = android.app.PendingIntent.getBroadcast(context, 7711, intent, flags)
        val next = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 5)
            set(java.util.Calendar.SECOND, 0)
        }
        runCatching { manager.set(android.app.AlarmManager.RTC, next.timeInMillis, pending) }
    }
}

/** The daily check: the icon follows Ramadan, and the alarm re-arms itself for tomorrow. */
class IconReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppIcon.migrate(context)
        runCatching { AppIcon.applyRamadan(context) }
        runCatching { AppIcon.arm(context) }
    }
}
