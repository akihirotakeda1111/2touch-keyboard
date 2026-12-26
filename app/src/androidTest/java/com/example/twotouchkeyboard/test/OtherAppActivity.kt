package com.example.twotouchkeyboard.test

import android.app.Activity
import android.os.Bundle
import android.view.Window
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** 設定キーや補完候補の操作を、キーボードとは別のアプリで確認する。 */
class OtherAppActivity : Activity() {
    private var taps = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val input = EditText(this).apply {
            // 画面回転で Activity が作り直されても入力内容を復元できるようにする。
            id = android.R.id.edit
            hint = "入力"
            contentDescription = "別アプリ入力"
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                fitsSystemWindows = true
                addView(TextView(this@OtherAppActivity).apply { text = "別アプリ" })
                addView(input)
                // 吹き出しの左右や閉じたあとのタップが入力先まで届いたかを記録する。
                addView(TextView(this@OtherAppActivity).apply {
                    setOnClickListener { text = "タップ ${++taps}" }
                }, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            },
        )
        input.requestFocus()
        input.post {
            val imm = getSystemService(InputMethodManager::class.java)
            imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }
}
