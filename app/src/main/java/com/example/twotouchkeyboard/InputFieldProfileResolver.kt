package com.example.twotouchkeyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * [EditorInfo.inputType] から入力欄プロファイルを決定する。
 */
object InputFieldProfileResolver {

    fun resolve(info: EditorInfo?): InputFieldProfile {
        if (info == null) return InputFieldProfile.DEFAULT

        val inputType = info.inputType
        val typeClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        if (isPasswordInputType(inputType, variation)) {
            val mode = if (typeClass == InputType.TYPE_CLASS_NUMBER) InputMode.NUMBER else InputMode.ALPHABET
            return passwordProfile(preferredMode = mode)
        }

        when (typeClass) {
            InputType.TYPE_CLASS_NUMBER -> return fieldProfile(InputMode.NUMBER)
            InputType.TYPE_CLASS_PHONE -> return fieldProfile(InputMode.NUMBER)
        }

        if (isAlphabetFieldInputType(variation)) {
            return fieldProfile(InputMode.ALPHABET)
        }

        return InputFieldProfile.DEFAULT
    }

    private fun isPasswordInputType(inputType: Int, variation: Int): Boolean {
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun isAlphabetFieldInputType(variation: Int): Boolean {
        return variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI
    }

    private fun passwordProfile(preferredMode: InputMode): InputFieldProfile {
        return InputFieldProfile(
            preferredMode = preferredMode,
            conversionEnabled = false,
            passthroughEnabled = true,
            modeSwitchEnabled = true,
        )
    }

    private fun fieldProfile(preferredMode: InputMode): InputFieldProfile {
        return InputFieldProfile(
            preferredMode = preferredMode,
            conversionEnabled = true,
            passthroughEnabled = false,
            modeSwitchEnabled = true,
        )
    }
}
