package com.capyreader.app.translate

/**
 * Default copy for the AI translation settings. Kept in code (rather than in strings.xml)
 * because the prompt and the Obsidian template are editable data, not labels.
 */
object TranslationDefaults {
    const val PROMPT = """你是专业翻译。请把用户提供的文本翻译成简体中文。

要求：
1. 只输出译文本身，不要解释，不要重复原文，不要用 Markdown 代码块包裹。
2. 人名、专有名词、代码、链接和数字保留原文。
3. 译文通顺自然，符合中文表达习惯。"""

    /**
     * Used when the selected word or phrase has no dictionary entry. The dictionary comes
     * first, so this prompt only decides what the endpoint does with the leftover text.
     */
    const val SELECTION_PROMPT = """你是词典与翻译助手。用户会选中一个词或一小段文字。

要求：
1. 先把选中的文字翻译成简体中文，只输出译文本身。
2. 如果是一个单词，用「词性 + 释义」的简明格式给出，不要展开成长篇解释。
3. 不要重复原文，不要加 Markdown 标题或代码块。"""

    const val NOTE_PATH = "Capy 翻译/{{date}}.md"

    const val NOTE_PROMPT = """你是笔记助手。请把下面的原文与译文整理成一条 Obsidian 笔记正文。

要求：
1. 先用一句话概括这段内容（不加小标题）。
2. 再列出 3-5 个要点，使用 Markdown 无序列表。
3. 专有名词、数字、代码和链接保持原样。
4. 只输出 Markdown 正文，不要代码块包裹，不要额外说明。"""

    /**
     * Modelled on the Gloss clipper: frontmatter first, then a heading, the passage, the
     * translation and the dictionary entry. Missing parts collapse to an empty line.
     */
    const val TEMPLATE = """---
title: "{{title}}"
description: "{{description}}"
source: {{source}}
author: "{{author}}"
feed: "{{feed}}"
clipped: {{datetime}}
tags:
  - translation
---

## {{title}}

> {{source_text}}

{{translation}}

{{dictionary}}

{{note}}"""

    val TEMPLATE_PLACEHOLDERS = listOf(
        "{{title}}",
        "{{pageTitle}}",
        "{{slug}}",
        "{{author}}",
        "{{url}}",
        "{{source}}",
        "{{host}}",
        "{{feed}}",
        "{{date}}",
        "{{time}}",
        "{{datetime}}",
        "{{description}}",
        "{{source_text}}",
        "{{translation}}",
        "{{dictionary}}",
        "{{phonetic}}",
        "{{senses}}",
        "{{phrases}}",
        "{{note}}",
    )
}
