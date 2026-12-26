package com.example.twotouchkeyboard

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.ViewFlipper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ja-rJP-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PortraitKeyboardLayoutTest {

    private lateinit var context: Context
    private lateinit var keyboard: View

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        keyboard = LayoutInflater.from(context).inflate(R.layout.keyboard_view, null)
        layout(keyboard, 360)
    }

    @Test
    fun portrait_centersThreeColumnsBetweenFunctionKeys() {
        val grid = keyboard.findViewById<GridLayout>(R.id.keyboard_grid)
        assertEquals(5, grid.columnCount)
        assertEquals(4, grid.rowCount)
        assertEquals(18, grid.childCount)
        val rows = listOf(
            listOf(R.id.key_hash, R.id.key_1, R.id.key_2, R.id.key_3, R.id.key_delete),
            listOf(R.id.key_text_modifier, R.id.key_4, R.id.key_5, R.id.key_6, R.id.key_space),
            listOf(R.id.key_star, R.id.key_7, R.id.key_8, R.id.key_9, R.id.key_enter),
            listOf(R.id.key_star, R.id.key_cursor_left, R.id.key_0, R.id.key_cursor_right, R.id.key_enter),
        )

        for (width in listOf(320, 360, 412)) {
            layout(keyboard, width)
            assertEquals(320, keyboard.height)
            assertEquals(expectedKeyboardHeight(context, rowCount = 4), keyboard.height)
            rows.forEachIndexed { row, ids ->
                val keys = ids.map { grid.findViewById<Button>(it) }
                assertEquals(54, keys.first().width)
                assertEquals(54, keys.last().width)
                assertEquals(1, keys.first().left)
                assertEquals(grid.width - 1, keys.last().right)
                keys.zipWithNext().forEach { (a, b) -> assertEquals(2, b.left - a.right) }
                val middleWidths = keys.subList(1, 4).map { it.width }
                assertTrue(middleWidths.max() - middleWidths.min() <= 1)
                keys.forEach { key ->
                    val tall = key.id == R.id.key_star || key.id == R.id.key_enter
                    assertEquals(if (tall) 126 else 62, key.height)
                    assertEquals(1 + (if (tall) 2 else row) * 64, key.top)
                }
            }
        }
    }

    @Test
    fun longToggleLabels_fitNarrowKeysAndResetForSingleCharacters() {
        layout(keyboard, 320)
        val button = keyboard.findViewById<DigitKeyButton>(R.id.key_0)
        for (label in listOf("あいうえお", "0123456789", "わ")) {
            button.text = label
            layout(keyboard, 320)
            assertTrue(button.paint.measureText(label) <= button.width)
            assertEquals(label.length, button.layout.getLineEnd(0))
        }
        assertEquals(1f, button.textScaleX, 0.001f)
    }

    @Test
    fun portrait_switchingToSymbolsKeepsKeyboardHeight() {
        val height = keyboard.height
        keyboard.findViewById<ViewFlipper>(R.id.keyboard_flipper).displayedChild = 1
        layout(keyboard, 360)
        assertEquals(height, keyboard.height)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+land")
class LandscapeKeyboardLayoutTest {

    private lateinit var context: Context
    private lateinit var keyboard: View

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        keyboard = LayoutInflater.from(context).inflate(R.layout.keyboard_view, null)
        layout(keyboard, KEYBOARD_WIDTH)
    }

    @Test
    fun landscape_usesSixByThreeWithEqualKeys() {
        val grid = keyboard.findViewById<GridLayout>(R.id.keyboard_grid)
        assertEquals(6, grid.columnCount)
        assertEquals(3, grid.rowCount)
        assertEquals(18, grid.childCount)
        assertCells(
            grid,
            mapOf(
                R.id.key_star to (0 to 0),
                R.id.key_1 to (1 to 0),
                R.id.key_2 to (2 to 0),
                R.id.key_3 to (3 to 0),
                R.id.key_0 to (4 to 0),
                R.id.key_delete to (5 to 0),
                R.id.key_hash to (0 to 1),
                R.id.key_4 to (1 to 1),
                R.id.key_5 to (2 to 1),
                R.id.key_6 to (3 to 1),
                R.id.key_cursor_left to (4 to 1),
                R.id.key_space to (5 to 1),
                R.id.key_text_modifier to (0 to 2),
                R.id.key_7 to (1 to 2),
                R.id.key_8 to (2 to 2),
                R.id.key_9 to (3 to 2),
                R.id.key_cursor_right to (4 to 2),
                R.id.key_enter to (5 to 2),
            ),
        )

        val keyHeight = context.resources.getDimensionPixelSize(R.dimen.keyboard_key_height)
        val widths = mutableListOf<Int>()
        grid.children().forEach { button ->
            assertEquals(keyHeight, button.measuredHeight)
            widths += button.measuredWidth
        }
        assertTrue(widths.max() - widths.min() <= 1)
        assertEquals(expectedKeyboardHeight(context, rowCount = 3), keyboard.measuredHeight)
    }

    @Test
    fun landscape_isOneRowShorterThanPortraitFootprint() {
        val portrait = expectedKeyboardHeight(context, rowCount = 4)
        val landscape = expectedKeyboardHeight(context, rowCount = 3)
        val rowPitch = context.resources.getDimensionPixelSize(R.dimen.keyboard_key_height) +
            context.resources.getDimensionPixelSize(R.dimen.keyboard_key_margin) * 2
        assertEquals(rowPitch, portrait - landscape)
        assertEquals(landscape, keyboard.measuredHeight)
    }

    @Test
    fun landscape_symbolPanelMatchesMainKeyboardHeight() {
        val mainGrid = keyboard.findViewById<GridLayout>(R.id.keyboard_grid)
        val symbolGrid = keyboard.findViewById<GridLayout>(R.id.symbol_keyboard_grid)
        layout(symbolGrid, KEYBOARD_WIDTH)
        assertEquals(SymbolPanel.LANDSCAPE_COLUMN_COUNT, symbolGrid.columnCount)
        assertEquals(SymbolPanel.LANDSCAPE_ROW_COUNT, symbolGrid.rowCount)
        assertEquals(mainGrid.measuredHeight, symbolGrid.measuredHeight)

        SymbolPanel.keys.forEach { key ->
            val button = symbolGrid.findViewById<Button>(key.viewId)
            assertEquals(
                key.landscapeColumn to key.landscapeRow,
                cellOf(button, symbolGrid),
            )
        }
        val close = symbolGrid.findViewById<Button>(R.id.symbol_key_close)
        assertEquals(
            SymbolPanel.LANDSCAPE_CLOSE_COLUMN to SymbolPanel.LANDSCAPE_CLOSE_ROW,
            cellOf(close, symbolGrid),
        )
    }

    @Test
    fun landscape_switchingToSymbolPanelDoesNotChangeKeyboardHeight() {
        val flipper = keyboard.findViewById<ViewFlipper>(R.id.keyboard_flipper)
        val mainHeight = keyboard.measuredHeight
        flipper.displayedChild = 1
        layout(keyboard, KEYBOARD_WIDTH)
        assertEquals(mainHeight, keyboard.measuredHeight)
    }

    @Test
    fun landscape_reservesCandidateBarHeightWhenEmpty() {
        val candidate = keyboard.findViewById<View>(R.id.candidate_scroll)
        val panel = keyboard.findViewById<View>(R.id.keyboard_panel)
        assertEquals(
            context.resources.getDimensionPixelSize(R.dimen.candidate_bar_height),
            candidate.measuredHeight,
        )
        assertEquals(candidate.bottom, panel.top)
        assertTrue(candidate.measuredHeight > 0)
    }

    private fun assertCells(grid: GridLayout, expected: Map<Int, Pair<Int, Int>>) {
        expected.forEach { (viewId, cell) ->
            assertEquals(cell, cellOf(grid.findViewById(viewId), grid))
        }
    }
}

private const val KEYBOARD_WIDTH = 1080

private fun layout(view: View, width: Int) {
    val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
    val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    view.measure(widthSpec, heightSpec)
    view.layout(0, 0, view.measuredWidth, view.measuredHeight)
}

private fun cellOf(button: View, grid: GridLayout): Pair<Int, Int> {
    val columnWidth = grid.width / grid.columnCount
    val rowHeight = grid.height / grid.rowCount
    return button.left / columnWidth to button.top / rowHeight
}

private fun expectedKeyboardHeight(context: Context, rowCount: Int): Int {
    val key = context.resources.getDimensionPixelSize(R.dimen.keyboard_key_height)
    val margin = context.resources.getDimensionPixelSize(R.dimen.keyboard_key_margin)
    val outer = context.resources.getDimensionPixelSize(R.dimen.keyboard_outer_padding)
    val candidate = context.resources.getDimensionPixelSize(R.dimen.candidate_bar_height)
    return candidate + outer * 2 + rowCount * (key + margin * 2)
}

private fun GridLayout.children(): List<View> = List(childCount) { getChildAt(it) }
