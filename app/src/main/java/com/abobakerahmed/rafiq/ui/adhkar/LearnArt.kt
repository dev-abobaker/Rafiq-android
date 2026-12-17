package com.abobakerahmed.rafiq.ui.adhkar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin

/**
 * The drawings beside the teaching steps. They are our own schematic line figures, not photographs:
 * one stick-and-limb figure, one stroke weight for every step and the same proportions throughout,
 * so the whole guide reads as one set.
 *
 * Arm angles are measured from straight down, clockwise for the left arm and anticlockwise for the
 * right: 0 hangs by the side, 90 points straight out, 170 points up.
 */
object LearnArt {

    private class Pose(
        val lean: Float,                       // 0 standing, 90 bowing, 180 prostrate
        val kneel: Boolean = false,
        val sit: Boolean = false,
        val armLeft: Pair<Float, Float> = 8f to 4f,    // upper arm, then forearm
        val armRight: Pair<Float, Float> = 8f to 4f,
        val headTurn: Float = 0f,
        val finger: Boolean = false
    )

    private fun pose(key: String): Pose = when (key) {
        "niyyah" -> Pose(0f, armLeft = 22f to 62f, armRight = 22f to 62f)
        "hands" -> Pose(0f, armLeft = 35f to 55f, armRight = 35f to 55f)
        "mouth" -> Pose(0f, armLeft = 8f to 4f, armRight = 38f to 105f)
        "face" -> Pose(0f, armLeft = 35f to 110f, armRight = 35f to 110f)
        "arms" -> Pose(0f, armLeft = 45f to 70f, armRight = 45f to 70f)
        "head" -> Pose(0f, armLeft = 8f to 4f, armRight = 55f to 145f)
        "ears" -> Pose(0f, armLeft = 70f to 115f, armRight = 70f to 115f)
        "feet" -> Pose(28f, armLeft = 8f to 4f, armRight = 35f to 25f)
        "shahada" -> Pose(0f, armLeft = 8f to 4f, armRight = 45f to 100f, finger = true)
        "standing" -> Pose(0f)
        "takbir" -> Pose(0f, armLeft = 105f to 25f, armRight = 105f to 25f)
        "opening" -> Pose(0f)
        "fatiha" -> Pose(0f, armLeft = 22f to 62f, armRight = 22f to 62f)
        "surah" -> Pose(0f, armLeft = 22f to 62f, armRight = 22f to 62f)
        "ruku" -> Pose(90f, armLeft = 12f to 6f, armRight = 12f to 6f)
        "rise" -> Pose(0f)
        "sujud" -> Pose(178f, kneel = true, armLeft = 30f to 10f, armRight = 30f to 10f)
        "sit" -> Pose(0f, kneel = true, sit = true, armLeft = 28f to 55f, armRight = 28f to 55f)
        "sujud2" -> Pose(178f, kneel = true, armLeft = 30f to 10f, armRight = 30f to 10f)
        "tashahhud" -> Pose(0f, kneel = true, sit = true, armLeft = 28f to 55f, armRight = 28f to 55f, finger = true)
        "salawat" -> Pose(0f, kneel = true, sit = true, armLeft = 28f to 55f, armRight = 28f to 55f)
        "salam" -> Pose(0f, kneel = true, sit = true, armLeft = 28f to 55f, armRight = 28f to 55f, headTurn = 22f)
        "after" -> Pose(0f, armLeft = 40f to 75f, armRight = 40f to 75f)
        else -> Pose(0f)
    }

    /** Draws one pose, centred in a box [h] tall. */
    fun draw(canvas: Canvas, key: String, cx: Float, cy: Float, h: Float, color: Int) {
        val p = pose(key)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = h * 0.030f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        val unit = h
        val hipY = cy + unit * 0.16f
        val hipX = cx
        val torso = unit * 0.28f
        val lean = Math.toRadians(p.lean.toDouble())
        val shoulderX = hipX + (sin(lean) * torso).toFloat()
        val shoulderY = hipY - (cos(lean) * torso).toFloat()
        val headR = unit * 0.082f
        val neck = unit * 0.075f
        val turn = Math.toRadians(p.headTurn.toDouble())
        val headX = shoulderX + (sin(lean) * neck).toFloat() + (sin(turn) * headR).toFloat()
        val headY = shoulderY - (cos(lean) * neck).toFloat() + (Math.abs(sin(turn)) * headR * 0.4f).toFloat()

        canvas.drawLine(hipX, hipY, shoulderX, shoulderY, line)
        canvas.drawCircle(headX, headY, headR, line)

        // legs
        if (p.kneel || p.sit) {
            canvas.drawLine(hipX, hipY, hipX + unit * 0.15f, hipY + unit * 0.04f, line)
            canvas.drawLine(hipX + unit * 0.15f, hipY + unit * 0.04f, hipX + unit * 0.19f, hipY + unit * 0.19f, line)
            canvas.drawLine(hipX, hipY, hipX - unit * 0.07f, hipY + unit * 0.19f, line)
        } else {
            canvas.drawLine(hipX, hipY, hipX - unit * 0.07f, hipY + unit * 0.22f, line)
            canvas.drawLine(hipX, hipY, hipX + unit * 0.07f, hipY + unit * 0.22f, line)
        }

        // arms: measured from straight down, mirrored for the two sides
        for ((side, angles) in listOf(-1 to p.armLeft, 1 to p.armRight)) {
            val upper = unit * 0.16f
            val fore = unit * 0.15f
            val a1 = Math.toRadians(angles.first.toDouble())
            val a2 = Math.toRadians(angles.second.toDouble())
            val elbowX = shoulderX + (sin(a1) * upper * side).toFloat()
            val elbowY = shoulderY + (cos(a1) * upper).toFloat()
            val handX = elbowX + (sin(a2) * fore * side).toFloat()
            val handY = elbowY + (cos(a2) * fore).toFloat()
            canvas.drawLine(shoulderX, shoulderY, elbowX, elbowY, line)
            canvas.drawLine(elbowX, elbowY, handX, handY, line)
            if (p.finger && side == 1) {
                canvas.drawLine(handX, handY, handX, handY - unit * 0.055f, line)
            }
        }
        // the ground the figure stands or prostrates on
        canvas.drawLine(cx - unit * 0.26f, cy + unit * 0.40f, cx + unit * 0.26f, cy + unit * 0.40f, line)
    }
}
