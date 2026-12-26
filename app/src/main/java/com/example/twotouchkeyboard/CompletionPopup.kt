package com.example.twotouchkeyboard

import android.annotation.SuppressLint
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** 候補バーの上に補完候補を1件だけ表示する。IME本体の高さは変えない。 */
internal class CompletionPopup(
    private val anchor: ViewGroup,
    private val onSelected: (String) -> Unit,
) : View.OnAttachStateChangeListener {
    private var candidate: String? = null
    private var popup: PopupWindow? = null
    private val location = IntArray(2)
    private val onLayout = ViewTreeObserver.OnGlobalLayoutListener { render() }

    fun show(text: String) {
        if (text.isBlank()) {
            dismiss()
            return
        }
        if (candidate == null) {
            anchor.addOnAttachStateChangeListener(this)
            if (anchor.isAttachedToWindow) anchor.viewTreeObserver.addOnGlobalLayoutListener(onLayout)
        }
        candidate = text
        render()
    }

    fun dismiss() {
        if (candidate == null) return
        candidate = null
        anchor.removeOnAttachStateChangeListener(this)
        anchor.viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
        popup?.dismiss()
        popup = null
    }

    override fun onViewAttachedToWindow(v: View) {
        v.viewTreeObserver.addOnGlobalLayoutListener(onLayout)
    }

    override fun onViewDetachedFromWindow(v: View) = dismiss()

    // getLocationOnScreen / getLocationInWindow は文字の方向にかかわらず左上が原点。
    @SuppressLint("RtlHardcoded")
    private fun render() {
        val text = candidate ?: return
        if (!anchor.isAttachedToWindow || !anchor.isLaidOut) return
        val gap = anchor.resources.getDimensionPixelSize(R.dimen.keyboard_outer_padding)
        val height = anchor.resources.getDimensionPixelSize(R.dimen.candidate_bar_height)
        val maxWidth = anchor.width - 2 * gap
        val insetTop = ViewCompat.getRootWindowInsets(anchor)
            ?.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())
            ?.top ?: 0
        anchor.getLocationOnScreen(location)
        if (!anchor.isShown || anchor.windowVisibility != View.VISIBLE ||
            maxWidth < height || location[1] - gap - height < insetTop
        ) {
            popup?.dismiss()
            return
        }

        val window = popup ?: createWindow().also { popup = it }
        val label = window.contentView as TextView
        if (label.text != text) {
            // タップの途中で候補が変わっても、指を離したときに次の候補を確定しない。
            label.cancelPendingInputEvents()
            label.isPressed = false
            label.text = text
            label.contentDescription = anchor.resources.getString(R.string.completion_description, text)
        }
        label.measure(
            MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        val width = label.measuredWidth
        // Android 9以前のPopupWindowでは親ウィンドウ相対の座標を使う。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) anchor.getLocationInWindow(location)
        val x = location[0] + (anchor.width - width) / 2
        val y = location[1] - gap - height
        if (window.isShowing) {
            window.update(x, y, width, height)
            return
        }
        window.width = width
        window.height = height
        try {
            window.showAtLocation(anchor, Gravity.TOP or Gravity.LEFT, x, y)
        } catch (_: WindowManager.BadTokenException) {
            // 入力先の切り替えと重なってIMEのトークンが無効になった。
            dismiss()
        } catch (_: WindowManager.InvalidDisplayException) {
            dismiss()
        }
    }

    private fun createWindow(): PopupWindow {
        val label = LayoutInflater.from(anchor.context).inflate(R.layout.completion_popup, anchor, false) as TextView
        label.setOnClickListener {
            val text = candidate ?: return@setOnClickListener
            if (popup?.contentView !== label || popup?.isShowing != true || label.text != text) {
                return@setOnClickListener
            }
            dismiss()
            onSelected(text)
        }
        // 透明な余白もタップを遮るので、ラベルと同じ幅の窓だけを作る。
        return PopupWindow(label, 0, 0, false).apply {
            isTouchable = true
            isOutsideTouchable = false
            isClippingEnabled = false
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            animationStyle = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setTouchModal(false)
                setIsLaidOutInScreen(true)
            }
        }
    }
}
