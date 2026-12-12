package com.capyreader.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

data class TranslationConfig(
    val enabled: Boolean = false,
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val model: String = "deepseek-chat",
    val targetLanguage: String = "简体中文",
    val systemPrompt: String = "",
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    fun resolvedSystemPrompt(): String {
        if (systemPrompt.isNotBlank()) {
            return systemPrompt.replace(TARGET_PLACEHOLDER, targetLanguage)
        }

        return "You are a professional translator. Translate every input string into $targetLanguage. " +
            "Keep names, numbers, code, and URLs unchanged. Reply with JSON only: " +
            "{\"translations\": [\"...\"]} with exactly the same number of entries, in the same order."
    }

    companion object {
        const val TARGET_PLACEHOLDER = "{target}"
    }
}

/**
 * Minimal OpenAI-compatible translator for the desktop build. Android keeps its
 * richer implementation (Youdao dictionary, Obsidian export); this one only
 * needs to prove that the same pipeline runs off-device.
 */
class DesktopTranslator(private val configFile: File) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun config(): TranslationConfig {
        if (!configFile.exists()) {
            return TranslationConfig()
        }

        return runCatching {
            val root = json.parseToJsonElement(configFile.readText()).jsonObject
            val defaults = TranslationConfig()

            TranslationConfig(
                enabled = root["enabled"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: defaults.enabled,
                baseUrl = root["baseUrl"]?.jsonPrimitive?.content ?: defaults.baseUrl,
                apiKey = root["apiKey"]?.jsonPrimitive?.content ?: defaults.apiKey,
                model = root["model"]?.jsonPrimitive?.content ?: defaults.model,
                targetLanguage = root["targetLanguage"]?.jsonPrimitive?.content ?: defaults.targetLanguage,
                systemPrompt = root["systemPrompt"]?.jsonPrimitive?.content ?: defaults.systemPrompt,
            )
        }.getOrDefault(TranslationConfig())
    }

    fun save(config: TranslationConfig) {
        val payload = buildJsonObject {
            put("enabled", config.enabled)
            put("baseUrl", config.baseUrl)
            put("apiKey", config.apiKey)
            put("model", config.model)
            put("targetLanguage", config.targetLanguage)
            put("systemPrompt", config.systemPrompt)
        }

        configFile.parentFile?.mkdirs()
        configFile.writeText(json.encodeToString(JsonObject.serializer(), payload))
    }

    suspend fun translate(texts: List<String>): Result<List<String>> = withContext(Dispatchers.IO) {
        val config = config()

        if (!config.isConfigured) {
            return@withContext Result.failure(IllegalStateException("Translation is not configured"))
        }

        if (texts.isEmpty()) {
            return@withContext Result.success(emptyList())
        }

        runCatching {
            val body = buildJsonObject {
                put("model", config.model)
                put("temperature", 0)
                putJsonObject("response_format") { put("type", "json_object") }
                putJsonArray("messages") {
                    addJsonObject {
                        put("role", "system")
                        put("content", config.resolvedSystemPrompt())
                    }
                    addJsonObject {
                        put("role", "user")
                        put("content", JsonArray(texts.map { kotlinx.serialization.json.JsonPrimitive(it) }).toString())
                    }
                }
            }

            val request = Request.Builder()
                .url(config.baseUrl.trimEnd('/') + "/chat/completions")
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val responseBody = response.body.string()

                if (!response.isSuccessful) {
                    error("Translation request failed with HTTP ${response.code}: ${responseBody.take(300)}")
                }

                val content = json.parseToJsonElement(responseBody)
                    .jsonObject["choices"]!!.jsonArray[0]
                    .jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content

                parseTranslations(content, expected = texts.size)
            }
        }
    }

    private fun parseTranslations(content: String, expected: Int): List<String> {
        val trimmed = content.trim()
        val payload = trimmed.substringAfter('{', "").let { if (it.isEmpty()) trimmed else "{$it" }

        val array = runCatching {
            json.parseToJsonElement(payload).jsonObject["translations"]?.jsonArray
        }.getOrNull() ?: runCatching {
            json.parseToJsonElement(trimmed).jsonArray
        }.getOrNull() ?: error("Model did not return a translations array")

        val values = array.map { it.jsonPrimitive.content }

        require(values.size == expected) {
            "Expected $expected translations but received ${values.size}"
        }

        return values
    }
}
