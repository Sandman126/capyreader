package com.capyreader.app.translate

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull

/**
 * Reads the assistant message out of an OpenAI-compatible chat completion response.
 */
internal fun parseChatContent(payload: String): String {
    val root = runCatching { Json.parseToJsonElement(payload) }.getOrNull() as? JsonObject
        ?: throw TranslationError.InvalidResponse

    val choices = root["choices"] as? JsonArray
        ?: throw TranslationError.InvalidResponse

    val message = (choices.firstOrNull() as? JsonObject)?.get("message") as? JsonObject
        ?: throw TranslationError.InvalidResponse

    return (message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
}

/**
 * Reads the model ids out of an OpenAI-compatible models response.
 */
internal fun parseModels(payload: String): List<String> {
    val root = runCatching { Json.parseToJsonElement(payload) }.getOrNull() as? JsonObject
        ?: throw TranslationError.InvalidResponse

    val data = root["data"] as? JsonArray ?: return emptyList()

    return data.mapNotNull { item ->
        ((item as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull
    }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()
}

/**
 * Parses a JSON array of translations, tolerating prose or code fences around it.
 * Falls back to the whole message when a single segment was requested.
 */
internal fun parseTranslations(content: String, expectedCount: Int): List<String>? {
    if (expectedCount <= 0) {
        return emptyList()
    }

    val array = parseJsonArray(content)

    if (array != null && array.size == expectedCount) {
        return array
    }

    if (expectedCount == 1) {
        val plain = stripCodeFence(content)

        if (plain.isNotBlank()) {
            return listOf(plain)
        }
    }

    return null
}

internal fun translationRequestContent(texts: List<String>): String {
    val payload = buildJsonArray {
        texts.forEach { text -> add(JsonPrimitive(text)) }
    }

    return buildString {
        append("待翻译文本（共 ")
        append(texts.size)
        append(" 段，JSON 数组）：\n")
        append(payload.toString())
        append("\n\n请返回长度相同的 JSON 数组，每项为对应文本的译文，顺序一致。只输出这个 JSON 数组。")
    }
}

internal fun noteRequestContent(source: String, translation: String): String {
    return buildString {
        append("原文：\n")
        append(source)
        append("\n\n译文：\n")
        append(translation)
    }
}

private fun parseJsonArray(content: String): List<String>? {
    val start = content.indexOf('[')
    val end = content.lastIndexOf(']')

    if (start < 0 || end <= start) {
        return null
    }

    val element = runCatching {
        Json.parseToJsonElement(content.substring(start, end + 1))
    }.getOrNull() as? JsonArray ?: return null

    return element.map { item ->
        when (item) {
            is JsonPrimitive -> item.contentOrNull.orEmpty()
            is JsonObject -> ((item["translation"] ?: item["text"]) as? JsonPrimitive)
                ?.contentOrNull
                .orEmpty()

            else -> item.toString()
        }
    }
}

private fun stripCodeFence(content: String): String {
    return content
        .trim()
        .removePrefix("```json")
        .removePrefix("```JSON")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
}
