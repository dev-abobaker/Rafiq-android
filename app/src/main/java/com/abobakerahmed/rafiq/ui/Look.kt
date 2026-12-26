package com.abobakerahmed.rafiq.ui

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.card.MaterialCardView

/**
 * Recolours the views that are already on screen, so a theme or accent change lands on the pages
 * that exist instead of building them again. Each colour the app draws with comes from one of a
 * handful of theme attributes; a view that is showing one of them is switched to the matching new
 * one. Anything that is not one of them — a deliberate fixed colour, a photo, a drawing — is left
 * alone, which is why the match is exact rather than nearest.
 */
object Look {

    class Palette(
        val background: Int,
        val surface: Int,
        val surfaceHigh: Int,
        val onSurface: Int,
        val onSurfaceVariant: Int,
        val primary: Int,
        val outline: Int
    )

    fun capture(context: Context): Palette = Palette(
        background = Ui.color(context, android.R.attr.colorBackground),
        surface = Ui.color(context, com.google.android.material.R.attr.colorSurfaceContainer),
        surfaceHigh = Ui.color(context, com.google.android.material.R.attr.colorSurfaceVariant),
        onSurface = Ui.color(context, com.google.android.material.R.attr.colorOnSurface),
        onSurfaceVariant = Ui.color(context, com.google.android.material.R.attr.colorOnSurfaceVariant),
        primary = Ui.primary(context),
        outline = Ui.color(context, com.google.android.material.R.attr.colorOutline)
    )

    /** The same slot in the new palette, or null when the colour is not one of the theme's. */
    private fun map(colour: Int, from: Palette, to: Palette): Int? = when (colour) {
        from.background -> to.background
        from.surface -> to.surface
        from.surfaceHigh -> to.surfaceHigh
        from.onSurface -> to.onSurface
        from.onSurfaceVariant -> to.onSurfaceVariant
        from.primary -> to.primary
        from.outline -> to.outline
        else -> null
    }

    fun recolour(root: View, from: Palette, to: Palette) {
        // A card is also a text view and a group, so each branch hands the rest of the work to the
        // ones it is built from rather than falling through.
        if (root is MaterialCardView) {
            map(root.cardBackgroundColor.defaultColor, from, to)?.let { root.setCardBackgroundColor(it) }
            map(root.strokeColor, from, to)?.let { root.strokeColor = it }
        }
        if (root is TextView) {
            mapText(root, from, to)
        }
        if (root is ImageView && root !is TextView) {
            root.imageTintList?.defaultColor?.let { tint ->
                map(tint, from, to)?.let {
                    root.imageTintList = android.content.res.ColorStateList.valueOf(it)
                }
            }
        }
        // Dividers and any plain background: a view whose background is a single colour.
        (root.background as? ColorDrawable)?.color?.let { flat ->
            map(flat, from, to)?.let { root.setBackgroundColor(it) }
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) recolour(root.getChildAt(i), from, to)
        }
    }

    private fun mapText(view: TextView, from: Palette, to: Palette) {
        map(view.currentTextColor, from, to)?.let { view.setTextColor(it) }
        view.hintTextColors?.defaultColor?.let { hint ->
            map(hint, from, to)?.let { view.setHintTextColor(it) }
        }
        view.compoundDrawableTintList?.defaultColor?.let { tint ->
            map(tint, from, to)?.let { view.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(it) }
        }
    }

    private fun children(group: ViewGroup, from: Palette, to: Palette) {
        for (i in 0 until group.childCount) recolour(group.getChildAt(i), from, to)
    }
}
