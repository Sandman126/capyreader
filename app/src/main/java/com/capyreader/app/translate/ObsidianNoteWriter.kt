package com.capyreader.app.translate

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.capyreader.app.preferences.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Everything a note needs, already flattened to strings so the writer stays free of
 * app models.
 */
data class ObsidianEntry(
    val title: String = "",
    val author: String = "",
    val url: String = "",
    val feed: String = "",
    val sourceText: String = "",
    val translation: String = "",
    val note: String = "",
    val dictionary: String = "",
    val phonetic: String = "",
    val senses: String = "",
    val phrases: String = "",
    val description: String = "",
)

/**
 * Appends translated passages to a note inside an Obsidian vault the user picked with
 * the system folder picker. The note body is written by the endpoint from the user's own
 * Obsidian prompt; the path and the template are templates, see [TranslationDefaults].
 */
class ObsidianNoteWriter(
    private val context: Context,
    private val appPreferences: AppPreferences,
    private val translationService: TranslationService,
) {
    fun isConfigured(): Boolean = folderURI().isNullOrBlank().not()

    suspend fun append(entry: ObsidianEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val treeURI = folderURI()?.let(Uri::parse)
                ?: throw TranslationError.NotConfigured

            val noted = entry.withNote()
            val notePath = render(appPreferences.translationOptions.obsidianNotePath.get(), noted)
            val segments = notePath.split('/').filter { it.isNotBlank() }
            val fileName = segments.lastOrNull()?.let(::withMarkdownExtension)
                ?: "Capy.md"
            val folders = segments.dropLast(1)

            var parentID = DocumentsContract.getTreeDocumentId(treeURI)

            folders.forEach { folder ->
                parentID = ensureDirectory(treeURI, parentID, folder)
            }

            val documentID = findChild(treeURI, parentID, fileName)
                ?: DocumentsContract.createDocument(
                    context.contentResolver,
                    DocumentsContract.buildDocumentUriUsingTree(treeURI, parentID),
                    MARKDOWN_MIME_TYPE,
                    fileName,
                )?.let(DocumentsContract::getDocumentId)
                ?: throw TranslationError.InvalidResponse

            val documentURI = DocumentsContract.buildDocumentUriUsingTree(treeURI, documentID)
            val existing = context.contentResolver.openInputStream(documentURI)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }.orEmpty()

            val note = render(appPreferences.translationOptions.obsidianTemplate.get(), noted)
            val body = when {
                existing.isBlank() -> note
                existing.contains(noted.translation.trim()) && noted.translation.isNotBlank() -> return@runCatching
                else -> existing.trimEnd() + "\n\n---\n\n" + note
            }

            context.contentResolver.openOutputStream(documentURI, "wt")?.use { stream ->
                stream.write(body.toByteArray(Charsets.UTF_8))
            } ?: throw TranslationError.InvalidResponse
        }
    }

    private fun folderURI(): String? = appPreferences.translationOptions.obsidianFolder.get()

    private fun ensureDirectory(treeURI: Uri, parentID: String, name: String): String {
        findChild(treeURI, parentID, name)?.let { return it }

        return DocumentsContract.createDocument(
            context.contentResolver,
            DocumentsContract.buildDocumentUriUsingTree(treeURI, parentID),
            DocumentsContract.Document.MIME_TYPE_DIR,
            name,
        )?.let(DocumentsContract::getDocumentId) ?: throw TranslationError.InvalidResponse
    }

    private fun findChild(treeURI: Uri, parentID: String, name: String): String? {
        val childrenURI = DocumentsContract.buildChildDocumentsUriUsingTree(treeURI, parentID)

        context.contentResolver.query(
            childrenURI,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == name) {
                    return cursor.getString(0)
                }
            }
        }

        return null
    }

    private fun withMarkdownExtension(fileName: String): String {
        return if (fileName.contains('.')) fileName else "$fileName.md"
    }

    private fun render(template: String, entry: ObsidianEntry): String {
        return renderNoteTemplate(template, entry)
    }

    /**
     * Asks the endpoint for the note body described by the user's Obsidian prompt, and
     * falls back to the plain translation when the prompt is empty or the call fails.
     */
    private suspend fun ObsidianEntry.withNote(): ObsidianEntry {
        if (note.isNotBlank()) {
            return this
        }

        val prompt = appPreferences.translationOptions.obsidianPrompt.get().trim()
        val generated = prompt
            .takeIf { it.isNotEmpty() }
            ?.let { translationService.complete(it, sourceText, translation).getOrNull() }
            ?.takeIf { it.isNotBlank() }

        return copy(note = generated ?: translation.ifBlank { sourceText })
    }

    companion object {
        private const val MARKDOWN_MIME_TYPE = "text/markdown"
    }
}

/**
 * Substitutes the note placeholders. Kept separate from the writer so it can be
 * exercised without a document tree.
 */
internal fun renderNoteTemplate(
    template: String,
    entry: ObsidianEntry,
    date: LocalDate = LocalDate.now(),
    time: LocalTime = LocalTime.now(),
): String {
    val host = runCatching { URI(entry.url).host }.getOrNull().orEmpty()
    val dateText = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val timeText = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    val values = mapOf(
        "{{title}}" to entry.title,
        "{{pageTitle}}" to entry.title,
        "{{slug}}" to slugify(entry.title),
        "{{author}}" to entry.author,
        "{{url}}" to entry.url,
        "{{source}}" to entry.url,
        "{{host}}" to host,
        "{{feed}}" to entry.feed,
        "{{date}}" to dateText,
        "{{time}}" to timeText,
        "{{datetime}}" to "$dateText $timeText",
        "{{source_text}}" to entry.sourceText,
        "{{translation}}" to entry.translation,
        "{{description}}" to entry.description.ifBlank { entry.translation },
        "{{dictionary}}" to entry.dictionary,
        "{{dict}}" to entry.dictionary,
        "{{phonetic}}" to entry.phonetic,
        "{{senses}}" to entry.senses,
        "{{phrases}}" to entry.phrases,
        "{{note}}" to entry.note,
    )

    // Longest keys first so `{{source_text}}` is never eaten by `{{source}}`.
    return values.keys
        .sortedByDescending { it.length }
        .fold(template) { text, key -> text.replace(key, values.getValue(key)) }
}

internal fun slugify(title: String): String = title
    .trim()
    .map { if (it.isLetterOrDigit()) it else '-' }
    .joinToString("")
    .replace(Regex("-+"), "-")
    .trim('-')
    .lowercase()
