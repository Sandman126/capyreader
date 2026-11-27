package com.capyreader.app.translate

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Minimal OpenAI-compatible chat completions client used for translation.
 */
class TranslationClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    suspend fun listModels(settings: TranslationSettings): Result<List<String>> =
        attempt {
            if (settings.baseURL.isBlank()) {
                throw TranslationError.NotConfigured
            }

            val request = Request.Builder()
                .url(settings.modelsURL)
                .authorize(settings.apiKey)
                .get()
                .build()

            parseModels(execute(request))
        }

    suspend fun translate(settings: TranslationSettings, texts: List<String>): Result<List<String>> =
        attempt {
            if (!settings.isConfigured) {
                throw TranslationError.NotConfigured
            }

            val payload = buildJsonObject {
                put("model", settings.model)
                put("temperature", 0)
                put("stream", false)
                putJsonArray("messages") {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", settings.prompt)
                        }
                    )
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", translationRequestContent(texts))
                        }
                    )
                }
            }.toString()

            val request = Request.Builder()
                .url(settings.chatURL)
                .authorize(settings.apiKey)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val content = parseChatContent(execute(request))

            parseTranslations(content, texts.size)
                ?: throw TranslationError.InvalidResponse
        }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body.string()

            if (!response.isSuccessful) {
                throw TranslationError.Http(code = response.code, detail = body)
            }

            body
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: TranslationError) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: Throwable) {
            Result.failure(TranslationError.InvalidResponse)
        }
    }

    private fun Request.Builder.authorize(apiKey: String): Request.Builder {
        if (apiKey.isNotBlank()) {
            header("Authorization", "Bearer $apiKey")
        }

        return this
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
