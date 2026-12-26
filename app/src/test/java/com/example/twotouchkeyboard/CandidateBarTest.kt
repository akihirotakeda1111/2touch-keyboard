package com.example.twotouchkeyboard

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class CandidateBarControllerTest {

    private lateinit var context: Context
    private lateinit var keyboardView: View
    private lateinit var candidateContainer: LinearLayout
    private lateinit var controller: CandidateBarController
    private var performedAction: CandidateBarAction? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        keyboardView = LayoutInflater.from(context).inflate(R.layout.keyboard_view, null)
        bind(keyboardView)
    }

    @Test
    fun idleActions_showEditingCommandsBeforeSettings() {
        assertEquals(
            listOf(CandidateBarAction.SELECT_ALL, CandidateBarAction.COPY,
                CandidateBarAction.CUT, CandidateBarAction.PASTE,
                CandidateBarAction.OPEN_SETTINGS),
            CandidateBarActions.idle.map { it.action },
        )
    }

    @Test
    fun noCandidates_showsJapaneseEditingLabelsAndSettingsIcon() {
        refresh()

        assertEquals(5, candidateContainer.childCount)
        assertEquals(
            listOf("全選択", "コピー", "切り取り", "貼り付け"),
            (0..3).map { (actionViewAt(it) as TextView).text.toString() },
        )
        val action = actionViewAt(0) as TextView
        assertEquals(CandidateBarAction.SELECT_ALL, action.tag)
        assertEquals(1f, (action.layoutParams as LinearLayout.LayoutParams).weight, 0f)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, action.layoutParams.height)
        assertEquals(Gravity.CENTER, action.gravity)
        val settings = actionViewAt(4) as ImageButton
        assertTrue(settings.drawable != null)
        assertEquals("設定", settings.contentDescription)
        assertNull(candidateContainer.findViewById(R.id.candidate_text))
    }

    @Test
    @Config(qualifiers = "ja-rJP-port-mdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun editingKeys_shareAvailableWidthAndKeepSettingsAtTheRightEdge() {
        refresh()
        for (width in listOf(320, 360, 411, 720)) {
            measure(keyboardView, width)
            layout(keyboardView)
            assertEquals(width, candidateContainer.width)
            val settings = actionViewAt(4)
            assertEquals(48, settings.width)
            assertEquals(48, settings.height)
            assertEquals(width, settings.right)
            val buttons = (0..3).map { actionViewAt(it) as TextView }
            val widths = buttons.map { it.width }
            assertEquals(width - 48, widths.sum())
            assertTrue(widths.max() - widths.min() <= 1)
            buttons.forEach {
                assertEquals(1, it.lineCount)
                assertEquals(it.text.length, it.layout.getLineEnd(0))
                assertEquals(0, it.layout.getEllipsisCount(0))
            }
        }
    }

    @Test
    fun selectionChanges_disableOnlyCopyAndCutWithoutReplacingKeys() {
        refresh()
        measure(keyboardView)
        layout(keyboardView)
        val keys = (0..4).map { actionViewAt(it) }
        val positions = keys.map { it.left to it.right }
        controller.selectionActionsEnabled = false
        measure(keyboardView)
        layout(keyboardView)
        assertEquals(listOf(true, false, false, true, true), keys.map { it.isEnabled })
        keys.forEachIndexed { index, key ->
            assertSame(key, actionViewAt(index))
            assertEquals(positions[index], key.left to key.right)
        }
        for (index in 1..2) {
            val key = keys[index] as TextView
            assertEquals(context.getColor(R.color.candidate_action_disabled_text), key.currentTextColor)
            key.performClick()
            assertNull(performedAction)
        }
        controller.selectionActionsEnabled = true
        assertTrue(keys.all { it.isEnabled })
        assertEquals(context.getColor(R.color.candidate_text), (keys[1] as TextView).currentTextColor)
        keys[1].performClick()
        assertEquals(CandidateBarAction.COPY, performedAction)
        keys[2].performClick()
        assertEquals(CandidateBarAction.CUT, performedAction)
    }

    @Test
    fun candidates_replaceFunctionActions() {
        refresh(candidates = listOf("東京", "とうきょう"))

        assertEquals(2, candidateContainer.childCount)
        assertEquals("東京", candidateTextAt(0))
        assertEquals("とうきょう", candidateTextAt(1))
        assertNull(candidateContainer.findViewById(R.id.candidate_bar_action_text))
        assertTrue((0 until candidateContainer.childCount).all { candidateContainer.getChildAt(it).tag == null })
    }

    @Test
    fun clearingCandidates_restoresFunctionActions() {
        refresh(candidates = listOf("あ"))
        assertEquals("あ", candidateTextAt(0))

        refresh()

        assertEquals(5, candidateContainer.childCount)
        assertEquals(context.getString(R.string.key_select_all), (actionViewAt(0) as TextView).text.toString())
        assertEquals(CandidateBarAction.SELECT_ALL, actionViewAt(0).tag)
    }

    @Test
    fun switchingToFunctionActions_scrollsBackToStart() {
        val scrollView = keyboardView.findViewById<HorizontalScrollView>(R.id.candidate_scroll)
        refresh(
            candidates = List(20) { index -> "長い変換候補$index" },
            highlightSelection = false,
        )
        measure(keyboardView, width = 480)
        layout(keyboardView)
        assertTrue(candidateContainer.width > scrollView.width)
        scrollView.scrollTo(candidateContainer.width, 0)
        assertTrue(scrollView.scrollX > 0)

        refresh(
            actions = List(20) {
                CandidateBarActionSpec(CandidateBarAction.OPEN_SETTINGS, R.string.key_settings)
            },
        )
        measure(keyboardView, width = 480)
        layout(keyboardView)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(candidateContainer.width > scrollView.width)
        assertEquals(0, scrollView.scrollX)
        assertEquals(context.getString(R.string.key_settings), actionViewAt(0).contentDescription)
        assertEquals(0, actionViewAt(0).left)
        assertTrue(actionViewAt(0).right > scrollView.scrollX)
        assertTrue(actionViewAt(0).left < scrollView.scrollX + scrollView.width)
    }

    @Test
    fun multipleFunctionActions_areAddedToTheSameContainer() {
        val actions = listOf(
            CandidateBarActionSpec(CandidateBarAction.OPEN_SETTINGS, R.string.key_settings),
            CandidateBarActionSpec(CandidateBarAction.OPEN_SETTINGS, R.string.key_symbols),
        )

        refresh(actions = actions)

        assertEquals(2, candidateContainer.childCount)
        assertSame(candidateContainer, actionViewAt(0).parent)
        assertSame(candidateContainer, actionViewAt(1).parent)
        assertEquals(context.getString(R.string.key_settings), actionViewAt(0).contentDescription)
        assertEquals(context.getString(R.string.key_symbols), actionViewAt(1).contentDescription)
        assertEquals(CandidateBarAction.OPEN_SETTINGS, actionViewAt(0).tag)
        assertEquals(CandidateBarAction.OPEN_SETTINGS, actionViewAt(1).tag)
    }

    @Test
    fun settingsAction_invokesCallback() {
        refresh()

        actionViewAt(4).performClick()

        assertEquals(CandidateBarAction.OPEN_SETTINGS, performedAction)
    }

    @Test
    fun candidateClick_invokesSelectionWithoutAction() {
        var selected: String? = null
        refresh(candidates = listOf("東京"), onCandidateSelected = { selected = it })

        candidateContainer.getChildAt(0).performClick()

        assertEquals("東京", selected)
        assertNull(performedAction)
    }

    @Test
    fun activeSelection_highlightsOnlyTheSelectedCandidate() {
        refresh(candidates = listOf("あ", "い"), selectedIndex = 1, selectionActive = true)

        val expected = ContextCompat.getColor(context, R.color.candidate_selected_background)
        val selected = candidateContainer.getChildAt(1)
        assertTrue(selected.isSelected)
        assertEquals(expected, (selected.background.current as ColorDrawable).color)
        assertFalse(candidateContainer.getChildAt(0).isSelected)
    }

    @Test
    fun previewCandidates_areNotHighlighted() {
        refresh(candidates = listOf("あ"), selectedIndex = 0, highlightSelection = true, selectionActive = false)

        assertFalse(candidateContainer.getChildAt(0).isSelected)
    }

    @Test
    fun keyboardHeight_doesNotChangeBetweenActionsAndCandidates() {
        assertKeyboardHeightStable(keyboardView)
    }

    @Test
    fun landscapeKeyboardHeight_doesNotChangeBetweenActionsAndCandidates() {
        val config = android.content.res.Configuration(context.resources.configuration)
        config.orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val landContext = context.createConfigurationContext(config)
        val landscape = LayoutInflater.from(landContext).inflate(R.layout.keyboard_view, null)
        val grid = landscape.findViewById<GridLayout>(R.id.keyboard_grid)
        assertEquals(6, grid.columnCount)
        assertKeyboardHeightStable(landscape)
    }

    private fun assertKeyboardHeightStable(root: View) {
        val scroll = root.findViewById<View>(R.id.candidate_scroll)
        val panel = root.findViewById<View>(R.id.keyboard_panel)
        val container = root.findViewById<LinearLayout>(R.id.candidate_container)
        val bar = CandidateBarController(
            container = container,
            scrollView = root.findViewById(R.id.candidate_scroll),
            onAction = {},
        )

        measure(root)
        val emptyHeight = root.measuredHeight
        val emptyScrollHeight = scroll.measuredHeight
        assertTrue(emptyScrollHeight > 0)

        bar.refresh(
            candidates = emptyList(),
            selectedIndex = -1,
            highlightSelection = false,
            selectionActive = false,
            onCandidateSelected = {},
        )
        measure(root)
        layout(root)
        assertEquals(emptyHeight, root.measuredHeight)
        assertEquals(emptyScrollHeight, scroll.measuredHeight)
        assertTrue(container.getChildAt(0).height > 0)
        assertEquals(scroll.height, container.getChildAt(0).height)
        assertEquals(scroll.bottom, panel.top)

        bar.refresh(
            candidates = listOf("候補", "変換"),
            selectedIndex = 0,
            highlightSelection = true,
            selectionActive = false,
            onCandidateSelected = {},
        )
        measure(root)
        layout(root)
        assertEquals(emptyHeight, root.measuredHeight)
        assertEquals(emptyScrollHeight, scroll.measuredHeight)
        assertEquals(scroll.bottom, panel.top)

        bar.refresh(
            candidates = emptyList(),
            selectedIndex = -1,
            highlightSelection = false,
            selectionActive = false,
            onCandidateSelected = {},
        )
        measure(root)
        assertEquals(emptyHeight, root.measuredHeight)
        assertEquals(emptyScrollHeight, scroll.measuredHeight)
    }

    private fun bind(root: View) {
        keyboardView = root
        candidateContainer = root.findViewById(R.id.candidate_container)
        performedAction = null
        controller = CandidateBarController(
            container = candidateContainer,
            scrollView = root.findViewById(R.id.candidate_scroll),
            onAction = { performedAction = it },
        )
    }

    private fun refresh(
        candidates: List<String> = emptyList(),
        selectedIndex: Int = if (candidates.isEmpty()) -1 else 0,
        highlightSelection: Boolean = candidates.isNotEmpty(),
        selectionActive: Boolean = false,
        onCandidateSelected: (String) -> Unit = {},
        actions: List<CandidateBarActionSpec> = CandidateBarActions.idle,
    ) {
        controller.refresh(
            candidates = candidates,
            selectedIndex = selectedIndex,
            highlightSelection = highlightSelection,
            selectionActive = selectionActive,
            onCandidateSelected = onCandidateSelected,
            actions = actions,
        )
    }

    private fun actionViewAt(index: Int): View = candidateContainer.getChildAt(index)

    private fun candidateTextAt(index: Int): String {
        return candidateContainer.getChildAt(index).findViewById<TextView>(R.id.candidate_text).text.toString()
    }

    private fun measure(view: View, width: Int = 1080) {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        view.measure(widthSpec, heightSpec)
    }

    private fun layout(view: View) {
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
    }
}

@RunWith(RobolectricTestRunner::class)
class CandidateBarServiceTest {

    @Test
    fun selectionUpdates_followEditorAndSurviveCandidateVisibilityChanges() {
        val service = Robolectric.buildService(TwoTouchKeyboardService::class.java).create().get()
        try {
            val info = EditorInfo().apply {
                initialSelStart = 2
                initialSelEnd = 2
            }
            service.onStartInput(info, false)
            val keyboard = service.onCreateInputView()
            val container = keyboard.findViewById<LinearLayout>(R.id.candidate_container)
            fun assertSelectionActions(enabled: Boolean) {
                assertEquals(enabled, container.findViewWithTag<View>(CandidateBarAction.COPY).isEnabled)
                assertEquals(enabled, container.findViewWithTag<View>(CandidateBarAction.CUT).isEnabled)
            }
            assertSelectionActions(false)
            service.onUpdateSelection(2, 2, 5, 1, -1, -1)
            service.onStartInputView(info, false)
            assertSelectionActions(true)

            val session = conversionSession(service)
            session.setCandidates(listOf("箸", "橋"))
            refreshConversionUi(service)
            service.onUpdateSelection(5, 1, 3, 3, 1, 3)
            assertEquals(2, container.childCount)
            assertTrue(container.getChildAt(1).isEnabled)
            session.clear()
            refreshConversionUi(service)
            assertSelectionActions(false)

            // 選択位置を提供しない入力先に移っても、前の無効状態を引き継がない。
            service.onStartInput(EditorInfo(), false)
            assertSelectionActions(true)
            service.onUpdateSelection(-1, -1, 0, 0, -1, -1)
            assertSelectionActions(false)
            service.onUpdateSelection(0, 0, -1, -1, -1, -1)
            assertSelectionActions(true)
        } finally {
            service.onDestroy()
        }
    }

    @Test
    fun idleKeyboard_showsEditingActionsDirectly() {
        val service = Robolectric.buildService(TwoTouchKeyboardService::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        val keyboard = service.onCreateInputView()
        val container = keyboard.findViewById<LinearLayout>(R.id.candidate_container)
        assertEquals(CandidateBarActions.idle.map { it.action },
            (0 until container.childCount).map { container.getChildAt(it).tag })
        service.onDestroy()
    }

    @Test
    fun settingsIntent_setsNewTaskClearTopAndSingleTop() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = settingsActivityIntent(context)

        assertSettingsLaunchFlags(intent)
    }

    @Test
    fun idleKeyboard_showsSettingsAndLaunchesSettingsActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val service = Robolectric.buildService(TwoTouchKeyboardService::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        val keyboard = service.onCreateInputView()
        val container = keyboard.findViewById<LinearLayout>(R.id.candidate_container)

        assertEquals(5, container.childCount)
        val settingsKey = container.findViewWithTag<ImageButton>(CandidateBarAction.OPEN_SETTINGS)
        assertEquals(context.getString(R.string.key_settings), settingsKey.contentDescription)
        assertEquals(CandidateBarAction.OPEN_SETTINGS, settingsKey.tag)

        settingsKey.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(service).nextStartedActivity
        assertSettingsLaunchFlags(started)
    }

    private fun assertSettingsLaunchFlags(intent: Intent) {
        val expected = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(SettingsActivity::class.java.name, intent.component?.className)
        assertEquals(expected, intent.flags and expected)
        assertEquals(expected, intent.flags)
    }

    @Test
    fun candidatePresence_switchesBetweenCandidatesAndSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val service = Robolectric.buildService(TwoTouchKeyboardService::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        val keyboard = service.onCreateInputView()
        val container = keyboard.findViewById<LinearLayout>(R.id.candidate_container)
        val session = conversionSession(service)

        session.setCandidates(listOf("漢字", "かんじ"))
        refreshConversionUi(service)

        assertEquals(2, container.childCount)
        assertEquals("漢字", container.getChildAt(0).findViewById<TextView>(R.id.candidate_text).text.toString())
        assertNull(container.findViewById<TextView>(R.id.candidate_bar_action_text))

        session.clear()
        refreshConversionUi(service)

        assertEquals(5, container.childCount)
        val settingsKey = container.findViewWithTag<ImageButton>(CandidateBarAction.OPEN_SETTINGS)
        assertEquals(context.getString(R.string.key_settings), settingsKey.contentDescription)
        assertEquals(CandidateBarAction.OPEN_SETTINGS, settingsKey.tag)
    }

    private fun conversionSession(service: TwoTouchKeyboardService): ConversionSession {
        val field = TwoTouchKeyboardService::class.java.getDeclaredField("conversionSession")
        field.isAccessible = true
        return field.get(service) as ConversionSession
    }

    private fun refreshConversionUi(service: TwoTouchKeyboardService) {
        val method = TwoTouchKeyboardService::class.java.getDeclaredMethod("refreshConversionUi")
        method.isAccessible = true
        method.invoke(service)
    }
}
