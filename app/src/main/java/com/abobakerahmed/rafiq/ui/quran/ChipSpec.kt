package com.abobakerahmed.rafiq.ui.quran

/**
 * The one specification for every chip in the mushaf: the page's head, the band that opens a surah,
 * and the page's foot — in the printed mode and in the free mode alike.
 *
 * Before this the three were drawn by four separate code paths and had drifted: the head was set a
 * shade smaller than the foot in the same frame, the band's name was set larger than its own count
 * and its type, the printed page set the chips in one face and the free one in another, and the
 * head and the foot each shrank their text by a different rule. A chip is now one size, one face,
 * one weight and one fit, and the only thing that differs between the three is where their panels
 * sit in their own drawing.
 *
 * The text size is a fraction of the chip's WIDTH, not its height: the three frames have different
 * heights, so a height-relative size made the band's text twice the head's on the same page. Width
 * is the one measure all three share, so one number gives one size on the screen.
 */
object ChipSpec {

    /** Every chip's text, as a fraction of the chip's width. One size, all three chips, both modes. */
    const val TEXT = 0.026f

    /** How much of its panel a line of chip text may fill before it is set smaller. */
    const val FIT = 0.96f

    /** How many times a frame's drawing is laid down, so its thin lines reach the colour they are drawn in. */
    const val FRAME_PASSES = 3

    // The panels, as fractions of the frame's own width and height, measured off his drawings.
    val HEAD_NAME = floatArrayOf(0.748f, 0.994f, 0.102f, 0.888f)
    val HEAD_JUZ = floatArrayOf(0.006f, 0.251f, 0.102f, 0.888f)
    val BAND_NAME = floatArrayOf(0.345f, 0.655f, 0.10f, 0.90f)
    val BAND_COUNT = floatArrayOf(0.815f, 0.902f, 0.14f, 0.79f)
    val BAND_PLACE = floatArrayOf(0.098f, 0.185f, 0.14f, 0.79f)
    val FOOT_NUMBER = floatArrayOf(0.444f, 0.555f, 0.112f, 0.888f)
}
