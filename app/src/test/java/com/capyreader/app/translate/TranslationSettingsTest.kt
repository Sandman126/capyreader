package com.capyreader.app.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationSettingsTest {
    @Test
    fun `appends the chat and models paths to a base url`() {
        val settings = settings(baseURL = "https://api.example.com/v1")

        assertEquals("https://api.example.com/v1/chat/completions", settings.chatURL)
        assertEquals("https://api.example.com/v1/models", settings.modelsURL)
    }

    @Test
    fun `ignores a trailing slash on the base url`() {
        val settings = settings(baseURL = "https://api.example.com/v1/")

        assertEquals("https://api.example.com/v1/chat/completions", settings.chatURL)
    }

    @Test
    fun `keeps a pasted chat completions url as is`() {
        val settings = settings(baseURL = "https://api.example.com/v1/chat/completions")

        assertEquals("https://api.example.com/v1/chat/completions", settings.chatURL)
    }

    @Test
    fun `is configured only with an endpoint and a model`() {
        assertTrue(settings(baseURL = "https://api.example.com/v1", model = "m").isConfigured)
        assertFalse(settings(baseURL = "", model = "m").isConfigured)
        assertFalse(settings(baseURL = "https://api.example.com/v1", model = " ").isConfigured)
    }

    private fun settings(
        baseURL: String,
        model: String = "gpt-4o-mini",
    ) = TranslationSettings(
        baseURL = baseURL,
        apiKey = "",
        model = model,
        prompt = TranslationDefaults.PROMPT,
    )
}
