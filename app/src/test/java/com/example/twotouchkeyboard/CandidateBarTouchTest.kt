package com.example.twotouchkeyboard

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-port-mdpi")
class CandidateBarTouchTest {
    private lateinit var scroll: CandidateScrollView
    private lateinit var container: LinearLayout
    private lateinit var controller: CandidateBarController
    private val selected = mutableListOf<String>()
    private val candidates = listOf("橋", "箸", "端", "はし", "ハシ", "梯", "嘴", "橋梁")
    private var downTime = 0L

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setContentView(R.layout.keyboard_view)
        scroll = activity.findViewById(R.id.candidate_scroll)
        container = activity.findViewById(R.id.candidate_container)
        controller = CandidateBarController(container, scroll) { error("Unexpected action: $it") }
        refresh(candidates)
        idle()
    }

    @Test
    fun tapDuringReordering_commitsTheOriginalWordOnce() {
        val item = container.getChildAt(1)
        assertTrue(item.width >= 72)
        assertEquals(48, item.height)
        val x = (item.left + item.right) / 2f
        touch(MotionEvent.ACTION_DOWN, x)
        refresh(candidates)
        refresh(candidates.reversed())
        assertSame(item, container.getChildAt(1))
        touch(MotionEvent.ACTION_UP, x)
        idle()

        assertEquals(listOf("箸"), selected)
        assertEquals(candidates.last(), (container.getChildAt(0) as TextView).text.toString())
    }

    @Test
    fun divider_isInsideTheNextTapTarget() {
        val edge = container.getChildAt(0).right
        assertEquals(edge, container.getChildAt(1).left)
        touch(MotionEvent.ACTION_DOWN, edge + 0.5f)
        touch(MotionEvent.ACTION_UP, edge + 0.5f)
        idle()
        assertEquals(listOf("箸"), selected)
    }

    @Test
    fun tapAfterReadingChanged_doesNotCommitEvenIfTheSameWordIsOffered() {
        touch(MotionEvent.ACTION_DOWN, 30f)
        controller.invalidateSelection()
        refresh(listOf("橋", "橋本"))
        touch(MotionEvent.ACTION_UP, 30f)
        idle()
        assertTrue(selected.isEmpty())

        touch(MotionEvent.ACTION_DOWN, 30f)
        touch(MotionEvent.ACTION_UP, 30f)
        idle()
        assertEquals(listOf("橋"), selected)
    }

    @Test
    fun removedCandidateOrCancelledGesture_doesNotCommitAnotherWord() {
        touch(MotionEvent.ACTION_DOWN, 30f)
        refresh(candidates.drop(1))
        touch(MotionEvent.ACTION_UP, 30f)
        idle()
        touch(MotionEvent.ACTION_DOWN, 30f)
        refresh(candidates)
        touch(MotionEvent.ACTION_CANCEL, 30f)
        idle()
        assertTrue(selected.isEmpty())
        assertEquals(candidates.first(), (container.getChildAt(0) as TextView).text.toString())
    }

    @Test
    fun horizontalSlide_scrollsWithoutCommittingAndRefreshKeepsPosition() {
        touch(MotionEvent.ACTION_DOWN, 255f)
        touch(MotionEvent.ACTION_MOVE, 190f)
        touch(MotionEvent.ACTION_MOVE, 100f)
        touch(MotionEvent.ACTION_MOVE, 50f)
        refresh(candidates.reversed())
        touch(MotionEvent.ACTION_UP, 50f)
        idle()
        assertTrue(selected.isEmpty())
        val position = scroll.scrollX
        assertTrue(position > 0)
        val first = container.getChildAt(0)
        refresh(candidates.reversed())
        idle()
        assertSame(first, container.getChildAt(0))
        assertEquals(position, scroll.scrollX)

        controller.invalidateSelection()
        refresh(candidates)
        idle()
        assertEquals(0, scroll.scrollX)
    }

    @Test
    fun keyboardSelection_revealsOnlyOffscreenItems() {
        refresh(candidates, 1)
        idle()
        assertEquals(0, scroll.scrollX)
        refresh(candidates, candidates.lastIndex)
        idle()
        assertTrue(scroll.scrollX > 0)
        assertEquals(container.getChildAt(candidates.lastIndex).right, scroll.scrollX + scroll.width)
        refresh(candidates, 0)
        idle()
        assertEquals(0, scroll.scrollX)
    }

    private fun refresh(values: List<String>, activeIndex: Int = -1) {
        controller.refresh(
            candidates = values,
            selectedIndex = activeIndex.coerceAtLeast(0),
            highlightSelection = true,
            selectionActive = activeIndex >= 0,
            onCandidateSelected = { selected += it },
        )
    }

    private fun touch(action: Int, x: Float) {
        if (action == MotionEvent.ACTION_DOWN) downTime = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, scroll.height / 2f, 0)
        try {
            scroll.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
    }
}
