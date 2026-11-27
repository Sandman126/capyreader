package com.capyreader.app.translate

import java.io.IOException

sealed class TranslationError(message: String) : IOException(message) {
    data object NotConfigured : TranslationError("Translation endpoint or model is not set")

    data class Http(val code: Int, val detail: String) :
        TranslationError("HTTP $code ${detail.take(160)}".trim())

    data object InvalidResponse : TranslationError("Unexpected response from the translation endpoint")
}
