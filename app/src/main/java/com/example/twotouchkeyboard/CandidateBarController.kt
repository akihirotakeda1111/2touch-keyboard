package com.example.twotouchkeyboard

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.doOnLayout

enum class CandidateBarAction {
    OPEN_SETTINGS,
    PASTE,
    SELECT_ALL,
    COPY,
    CUT,
}

data class CandidateBarActionSpec(
    val action: CandidateBarAction,
    val labelRes: Int,
)

object CandidateBarActions {
    /** 変換候補がないときに候補バーへ並べる機能キー。 */
    val idle: List<CandidateBarActionSpec> = listOf(
        CandidateBarActionSpec(CandidateBarAction.SELECT_ALL, R.string.key_select_all),
        CandidateBarActionSpec(CandidateBarAction.COPY, R.string.key_copy),
        CandidateBarActionSpec(CandidateBarAction.CUT, R.string.key_cut),
        CandidateBarActionSpec(CandidateBarAction.PASTE, R.string.key_paste),
        CandidateBarActionSpec(CandidateBarAction.OPEN_SETTINGS, R.string.key_settings),
    )
}

/**
 * 候補の有無で候補バーの中身を切り替える。
 * 候補があるときは変換候補のみ、ないときは機能キーのみを描画する。
 */
class CandidateBarController(
    private val container: LinearLayout,
    private val scrollView: CandidateScrollView,
    private val onAction: (CandidateBarAction) -> Unit,
) {
    private var displayedCandidates: List<String> = emptyList()
    private var displayedActions: List<CandidateBarActionSpec>? = null
    private var highlightedIndex = -1
    private var selectCandidate: ((String) -> Unit)? = null
    private var availableCandidates: List<String> = emptyList()

    var selectionActionsEnabled = true
        set(value) {
            if (field == value) return
            field = value
            updateSelectionActions()
        }

    /** 読みや変換範囲が変わったら、押下中の古い候補も確定させない。 */
    fun invalidateSelection() {
        selectCandidate = null
        scrollView.cancelPendingRender()
    }

    fun refresh(
        candidates: List<String>,
        selectedIndex: Int,
        highlightSelection: Boolean,
        selectionActive: Boolean,
        onCandidateSelected: (String) -> Unit,
        actions: List<CandidateBarActionSpec> = CandidateBarActions.idle,
    ) {
        availableCandidates = candidates
        if (candidates.isEmpty()) selectCandidate = null
        scrollView.renderWhenIdle {
            if (candidates.isEmpty()) {
                if (displayedActions != actions) renderFunctionActions(actions)
            } else {
                // 新しい読みでは先頭へ戻し、同じ読みの再取得では横スライド位置を保つ。
                if (selectCandidate == null) scrollView.scrollTo(0, 0)
                selectCandidate = onCandidateSelected
                val index = if (highlightSelection && selectionActive) selectedIndex else -1
                renderCandidates(candidates, index)
            }
        }
    }

    private fun renderCandidates(candidates: List<String>, index: Int) {
        if (displayedCandidates != candidates) {
            displayedCandidates = candidates
            displayedActions = null
            highlightedIndex = -1
            container.removeAllViews()
            val inflater = LayoutInflater.from(container.context)
            candidates.forEach { candidate ->
                val item = inflater.inflate(R.layout.suggest_item, container, false) as TextView
                item.text = candidate
                item.setOnClickListener {
                    if (it.parent === container && candidate in availableCandidates) {
                        selectCandidate?.invoke(candidate)
                    }
                }
                addItem(item)
            }
        }

        // プレビューの再通知では手動でスライドした位置を変えない。
        if (highlightedIndex == index) return
        if (highlightedIndex >= 0) setHighlighted(highlightedIndex, false)
        highlightedIndex = index
        if (index < 0) return
        setHighlighted(index, true)
        container.doOnLayout {
            if (highlightedIndex != index || scrollView.touching) return@doOnLayout
            val child = container.getChildAt(index) ?: return@doOnLayout
            val left = scrollView.scrollX
            val width = scrollView.width
            when {
                child.left < left || child.width >= width -> scrollView.scrollTo(child.left, 0)
                child.right > left + width -> scrollView.scrollTo(child.right - width, 0)
            }
        }
    }

    private fun setHighlighted(index: Int, highlighted: Boolean) {
        val item = container.getChildAt(index) as? TextView ?: return
        item.isSelected = highlighted
        val color = if (highlighted) R.color.candidate_selected_text else R.color.candidate_text
        item.setTextColor(item.context.getColor(color))
    }

    private fun renderFunctionActions(actions: List<CandidateBarActionSpec>) {
        displayedActions = actions
        displayedCandidates = emptyList()
        highlightedIndex = -1
        container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)
        actions.forEach { spec ->
            val item = if (spec.action == CandidateBarAction.OPEN_SETTINGS) {
                inflater.inflate(R.layout.candidate_bar_settings_item, container, false).apply {
                    contentDescription = context.getString(spec.labelRes)
                }
            } else {
                val button = inflater.inflate(R.layout.candidate_bar_action_item, container, false) as TextView
                button.setText(spec.labelRes)
                button
            }
            item.tag = spec.action
            item.setOnClickListener {
                if (it.isEnabled && it.parent === container && availableCandidates.isEmpty()) onAction(spec.action)
            }
            addItem(item)
        }
        updateSelectionActions()
        scrollView.scrollTo(0, 0)
    }

    private fun updateSelectionActions() {
        displayedActions?.forEachIndexed { index, spec ->
            if (spec.action == CandidateBarAction.COPY || spec.action == CandidateBarAction.CUT) {
                container.getChildAt(index).isEnabled = selectionActionsEnabled
            }
        }
    }

    private fun addItem(item: View) {
        // 区切り線をタップできない隙間にせず、項目の内側に描く。
        if (container.childCount > 0) {
            item.foreground = AppCompatResources.getDrawable(item.context, R.drawable.candidate_divider)
        }
        container.addView(item)
    }
}

internal fun settingsActivityIntent(context: Context): Intent {
    return Intent(context, SettingsActivity::class.java).apply {
        // IME は Activity 以外から起動する。NEW_TASK だけだと、同じタスクの最前面が
        // InputTryActivity のときその画面が復帰する。CLEAR_TOP と SINGLE_TOP で
        // 既存の SettingsActivity を前面に戻し、その上の画面だけを閉じる。
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
    }
}
