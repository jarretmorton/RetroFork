package com.swordfish.lemuroid.common.drawable

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint

/**
 * Text on a coloured field.
 *
 * [bottomColor] and [textColor] are RetroFork's: the field can be a vertical gradient rather than
 * a flat colour, which is what lets a game with no cover art be drawn as the amber screen from the
 * app icon instead of a randomly hued block.
 */
class TextDrawable(
    private val text: String,
    private val color: Int,
    private val bottomColor: Int = color,
    private val textColor: Int = Color.WHITE,
) : Drawable() {
    private val mTextBounds = Rect()
    private val mPaint: TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        mPaint.textAlign = Paint.Align.CENTER
        mPaint.typeface = Typeface.MONOSPACE
        mPaint.getTextBounds(text, 0, text.length, mTextBounds)
        fillPaint.color = color
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        fillPaint.shader =
            if (color == bottomColor) {
                null
            } else {
                LinearGradient(
                    0f,
                    bounds.top.toFloat(),
                    0f,
                    bounds.bottom.toFloat(),
                    color,
                    bottomColor,
                    Shader.TileMode.CLAMP,
                )
            }
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRect(bounds, fillPaint)

        mPaint.color = textColor
        mPaint.textSize = bounds.height() * 0.3f
        val xPos = bounds.width().toFloat() / 2
        val yPos = (bounds.height().toFloat() / 2 - (mPaint.descent() + mPaint.ascent()) / 2)
        canvas.drawText(text, xPos, yPos, mPaint)
    }

    override fun getOpacity(): Int = mPaint.alpha

    override fun getIntrinsicWidth(): Int = -1

    override fun getIntrinsicHeight(): Int = -1

    override fun setAlpha(alpha: Int) {
        mPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(p0: ColorFilter?) {
        mPaint.colorFilter = p0
        invalidateSelf()
    }
}
