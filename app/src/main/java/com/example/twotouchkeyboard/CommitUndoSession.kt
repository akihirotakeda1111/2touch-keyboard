package com.example.twotouchkeyboard

import android.os.Build
import android.view.inputmethod.InputConnection
import com.example.twotouchkeyboard.candidate.CandidateUsageContext

/** 全文変換の直後だけ、読みと確定位置を1件保持する。取り消した候補は学習に渡さない。 */
internal class CommitUndoSession(
    private val recordUsage: (CandidateUsageContext) -> Unit,
) {
    private class Pending(
        val usage: CandidateUsageContext,
        val connection: InputConnection,
        val sessionId: Long,
        val cursor: Int,
        val learningEnabled: Boolean,
    )

    private var pending: Pending? = null
    val isAvailable: Boolean get() = pending != null

    fun remember(
        usage: CandidateUsageContext,
        connection: InputConnection,
        sessionId: Long,
        learningEnabled: Boolean,
    ) {
        finish()
        val cursor = cursorAfter(connection, usage.candidate)
        if (cursor != null) {
            pending = Pending(usage, connection, sessionId, cursor, learningEnabled)
        } else if (learningEnabled) {
            recordUsage(usage)
        }
    }

    fun matchesSelection(start: Int, end: Int): Boolean =
        start == end && start == pending?.cursor

    fun finish() {
        val commit = pending ?: return
        pending = null
        if (commit.learningEnabled) recordUsage(commit.usage)
    }

    fun undo(connection: InputConnection?, sessionId: Long): String? {
        val commit = pending ?: return null
        pending = null
        if (connection === commit.connection && sessionId == commit.sessionId &&
            cursorAfter(commit.connection, commit.usage.candidate) == commit.cursor &&
            replaceWithReading(commit)
        ) {
            return commit.usage.contextKey
        }
        if (commit.learningEnabled) recordUsage(commit.usage)
        return null
    }

    private fun replaceWithReading(commit: Pending): Boolean {
        val connection = commit.connection
        val candidate = commit.usage.candidate
        // 先に削除すると、読みの挿入が拒否されたときに元の文字を失う。
        connection.beginBatchEdit()
        try {
            if (!connection.setSelection(commit.cursor - candidate.length, commit.cursor)) return false
            if (connection.getSelectedText(0)?.toString() == candidate &&
                connection.setComposingText(commit.usage.contextKey, 1)
            ) return true
            connection.setSelection(commit.cursor, commit.cursor)
            return false
        } finally {
            connection.endBatchEdit()
        }
    }

    private fun cursorAfter(connection: InputConnection, candidate: String): Int? {
        if (candidate.isEmpty()) return null
        // 長文でも確定した文字数だけを問い合わせる。絶対位置を取得できない場合は推測しない。
        if (Build.VERSION.SDK_INT >= 31) {
            val surrounding = connection.getSurroundingText(candidate.length, 0, 0)
            if (surrounding != null && surrounding.offset >= 0) {
                val end = surrounding.selectionEnd
                if (surrounding.selectionStart != end || end !in candidate.length..surrounding.text.length ||
                    !surrounding.text.regionMatches(end - candidate.length, candidate, 0, candidate.length)
                ) return null
                return surrounding.offset + end
            }
        }
        val field = ComposingSpanRestore.observe(connection)
        if (!field.hasCollapsedSelection || field.composingStart >= 0 || field.composingEnd >= 0) return null
        val start = field.selectionEnd - candidate.length
        if (start < 0 || !field.fullText.startsWith(candidate, start)) return null
        return field.selectionEnd
    }
}
