package dev.sudopy.signalmap.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.sudopy.signalmap.R

internal enum class LanguageChoice(val tag: String, val label: Int) {
    SYSTEM("", R.string.language_automatic),
    ENGLISH("en", R.string.english),
    HEBREW("he", R.string.hebrew),
    ARABIC("ar", R.string.arabic),
    ;

    companion object {
        fun current() = when (AppCompatDelegate.getApplicationLocales()[0]?.language) {
            "en" -> ENGLISH
            "he", "iw" -> HEBREW
            "ar" -> ARABIC
            else -> SYSTEM
        }
    }
}
