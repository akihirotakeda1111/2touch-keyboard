package com.example.twotouchkeyboard

import android.text.InputType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation

/**
 * お試し入力画面で利用する入力欄シナリオ定義。
 */
object InputTryScenarios {

    data class Scenario(
        val title: String,
        val hint: String,
        val inputType: Int,
        val keyboardOptions: KeyboardOptions,
        val visualTransformation: VisualTransformation = VisualTransformation.None,
    )

    val all: List<Scenario> = listOf(
        Scenario(
            title = "通常テキスト",
            hint = "例　がっこう",
            inputType = InputType.TYPE_CLASS_TEXT,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                autoCorrectEnabled = true,
            ),
        ),
        Scenario(
            title = "パスワード",
            hint = "テスト用の文字列",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
        ),
        Scenario(
            title = "数字パスワード（PIN）",
            hint = "テスト用の数字",
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
        ),
        Scenario(
            title = "数値",
            hint = "例　12345",
            inputType = InputType.TYPE_CLASS_NUMBER,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        ),
        Scenario(
            title = "電話番号",
            hint = "例　09012345678",
            inputType = InputType.TYPE_CLASS_PHONE,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        ),
        Scenario(
            title = "メールアドレス",
            hint = "例　user@example.com",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        ),
        Scenario(
            title = "URL",
            hint = "例　https://example.com",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        ),
    )
}
