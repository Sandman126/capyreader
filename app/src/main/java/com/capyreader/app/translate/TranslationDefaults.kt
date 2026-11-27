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

    const val NOTE_PATH = "Capy 翻译/{{date}}.md"

    const val TEMPLATE = """---
title: "{{title}}"
author: "{{author}}"
source: "{{url}}"
feed: "{{feed}}"
created: {{date}} {{time}}
tags:
  - translation
---

## {{translation}}

> {{source_text}}

— 来自 [{{title}}]({{url}})"""

    val TEMPLATE_PLACEHOLDERS = listOf(
        "{{title}}",
        "{{author}}",
        "{{url}}",
        "{{feed}}",
        "{{date}}",
        "{{time}}",
        "{{source_text}}",
        "{{translation}}",
    )
}
