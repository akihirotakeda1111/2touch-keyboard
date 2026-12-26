package com.example.twotouchkeyboard

import android.app.Activity
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.TextView
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class CompletionPopupTest {
    private lateinit var host: FrameLayout
    private lateinit var bar: FrameLayout
    private lateinit var popup: CompletionPopup
    private val selected = mutableListOf<String>()
    private val latestWindow: PopupWindow?
        get() = shadowOf((host.context as Activity).application).latestPopupWindow

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        host = FrameLayout(activity)
        activity.setContentView(host)
        // Robolectricでは配置済みのActivityでもwindowVisibilityがGONEのままになる。
        bar = object : FrameLayout(activity) {
            override fun getWindowVisibility() = VISIBLE
        }
        popup = CompletionPopup(bar) { selected.add(it) }
    }

    @After
    fun tearDown() = popup.dismiss()

    @Test
    fun pendingSuggestion_usesOnlyTheLabelAreaAboveTheBar() {
        popup.show("よろしくお願いします")
        assertNull(latestWindow)
        attachBar()

        val window = requireNotNull(latestWindow)
        val label = window.contentView as TextView
        assertTrue(window.isShowing)
        assertFalse(window.isFocusable)
        assertFalse(window.isTouchModal)
        assertTrue(window.isTouchable)
        assertEquals(0, window.animationStyle)
        assertTrue(window.width in 1 until bar.width)
        assertEquals(label.measuredWidth, window.width)
        assertEquals(bar.height, window.height)
        val position = IntArray(2)
        bar.getLocationOnScreen(position)
        val params = label.rootView.layoutParams as WindowManager.LayoutParams
        assertEquals(position[0] + (bar.width - window.width) / 2, params.x)
        assertTrue(params.y + window.height < position[1])
        assertEquals("補完、よろしくお願いします", label.contentDescription)

        host.removeView(bar)
        assertFalse(window.isShowing)
        label.performClick()
        assertTrue(selected.isEmpty())
    }

    @Test
    fun updatingText_reusesWindowAndCommitsOnlyTheCurrentFullTextOnce() {
        attachBar()
        popup.show("よろしく")
        val window = requireNotNull(latestWindow)
        val longText = "よろしくお願いします".repeat(12)
        popup.show(longText)
        assertSame(window, latestWindow)
        assertTrue(window.width in 1 until bar.width)
        val label = window.contentView as TextView
        assertEquals(longText, label.text.toString())
        label.performClick()
        label.performClick()
        assertEquals(listOf(longText), selected)
        assertFalse(window.isShowing)
    }

    @Test
    fun insufficientSpaceAboveBar_removesTheWindow() {
        attachBar()
        popup.show("よろしく")
        val window = requireNotNull(latestWindow)
        val position = IntArray(2)
        bar.getLocationOnScreen(position)
        bar.offsetTopAndBottom(-position[1])
        bar.viewTreeObserver.dispatchOnGlobalLayout()
        assertFalse(window.isShowing)
    }

    @Test
    fun dismissal_cancelsPendingShowAndRejectsOldClicks() {
        popup.show("よろしく")
        popup.dismiss()
        attachBar()
        assertNull(latestWindow)

        popup.show("よろしく")
        val old = requireNotNull(latestWindow)
        popup.dismiss()
        assertFalse(old.isShowing)
        popup.show("よろしく")
        old.contentView.performClick()
        assertTrue(selected.isEmpty())
    }

    @Test
    fun updateDuringTouch_doesNotSelectReplacement() {
        attachBar()
        popup.show("よろしく")
        idle()
        val label = requireNotNull(latestWindow).contentView
        fun touch(action: Int) {
            val event = MotionEvent.obtain(0L, 0L, action, 10f, 10f, 0)
            label.dispatchTouchEvent(event)
            event.recycle()
        }
        touch(MotionEvent.ACTION_DOWN)
        assertTrue(label.isPressed)
        popup.show("よろしくお願いします")
        touch(MotionEvent.ACTION_UP)
        idle()
        assertTrue(selected.isEmpty())
    }

    private fun attachBar() {
        val height = bar.resources.getDimensionPixelSize(R.dimen.candidate_bar_height)
        host.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, height, Gravity.BOTTOM))
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
}
