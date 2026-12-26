package com.example.twotouchkeyboard

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.HorizontalScrollView

/** 指が離れるまでは押した候補のViewと位置を維持する。スライド判定は親クラスに任せる。 */
class CandidateScrollView(context: Context, attrs: AttributeSet) : HorizontalScrollView(context, attrs) {
    var touching = false
        private set
    private var pendingRender: (() -> Unit)? = null
    private val finishTouch = Runnable {
        touching = false
        val render = pendingRender
        pendingRender = null
        render?.invoke()
    }

    fun renderWhenIdle(render: () -> Unit) {
        if (touching) pendingRender = render else render()
    }

    fun cancelPendingRender() {
        pendingRender = null
    }

    override fun shouldDelayChildPressedState() = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            removeCallbacks(finishTouch)
            touching = true
        }
        val handled = super.dispatchTouchEvent(event)
        when (event.actionMasked) {
            // 子ViewがACTION_UPでpostするperformClickを先に処理する。
            MotionEvent.ACTION_UP -> if (isAttachedToWindow) post(finishTouch) else finishTouch.run()
            MotionEvent.ACTION_CANCEL -> finishTouch.run()
            MotionEvent.ACTION_DOWN -> if (!handled) finishTouch.run()
        }
        return handled
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(finishTouch)
        touching = false
        pendingRender = null
        super.onDetachedFromWindow()
    }
}
