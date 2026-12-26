package com.example.twotouchkeyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.widget.Button

/** 数字は補助表示のみ。入力処理や読み上げに使うボタンのラベルには含めない。 */
@SuppressLint("AppCompatCustomView")
class DigitKeyButton(context: Context, attrs: AttributeSet) : Button(context, attrs) {
    private val digit = text.toString()
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.key_number_text)
        textSize = resources.getDimension(R.dimen.key_number_size)
    }
    private val start = resources.getDimension(R.dimen.key_number_start)
    private val baselineY = resources.getDimension(R.dimen.key_number_top) - numberPaint.ascent()

    var showNumber = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitLabel()
    }

    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
        super.onTextChanged(text, start, before, count)
        fitLabel()
    }

    // ケータイ打ちでは「あいうえお」や「0123456789」も1キー内に収める。
    private fun fitLabel() {
        if (width == 0 || text.isNullOrEmpty()) return
        val available = width - compoundPaddingLeft - compoundPaddingRight - 4 * resources.displayMetrics.density
        val naturalWidth = paint.measureText(text.toString()) / textScaleX
        if (available > 0 && naturalWidth > 0) textScaleX = minOf(1f, available / naturalWidth)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (showNumber && text.toString() != digit && baselineY < baseline + paint.ascent()) {
            canvas.drawText(digit, start, baselineY, numberPaint)
        }
    }
}
