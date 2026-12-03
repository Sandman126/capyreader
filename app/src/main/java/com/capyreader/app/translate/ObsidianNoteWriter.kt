package com.capyreader.app.translate

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.capyreader.app.preferences.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Appends one clip to a note inside an Obsidian vault the user picked with the system
 * folder picker. The note body is rendered from the user's template, the same variables
 * Gloss exposes, so a template written there works here.
 */
class ObsidianNoteWriter(
    private val context: Context,
    private val appPreferences: AppPreferences,
    private val translationService: TranslationService,
) {
    fun isConfigured(): Boolean = folderURI().isNullOrBlank().not()

    /**
     * [vars] comes from [buildClipVars]; `note` is filled in from the AI prompt when the
     * template asks for it and nothing was supplied.
     */
    suspend fun append(vars: Map<String, String>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val treeURI = folderURI()?.let(Uri::parse)
                ?: throw TranslationError.NotConfigured

            val bodyTemplate = appPreferences.translationOptions.obsidianTemplate.get()
            val filled = withNote(vars, bodyTemplate)
            val notePath = renderNoteTemplate(appPreferences.translationOptions.obsidianNotePath.get(), filled)
            val segments = notePath.split('/').map { it.safeFileName() }.filter { it.isNotBlank() }
            val fileName = segments.lastOrNull()?.let(::withMarkdownExtension) ?: "Capy.md"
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

            val note = renderNoteTemplate(bodyTemplate, filled)
            val translation = filled["translation"].orEmpty()
            val body = when {
                existing.isBlank() -> note
                existing.contains(translation.trim()) && translation.isNotBlank() -> return@runCatching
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

    /**
     * Asks the endpoint for the note body described by the user's Obsidian prompt, and
     * falls back to the plain translation when the prompt is empty or the call fails.
     */
    private suspend fun withNote(vars: Map<String, String>, template: String): Map<String, String> {
        if (!template.contains("{{note}}") || vars["note"].isNullOrBlank().not()) {
            return vars
        }

        val prompt = appPreferences.translationOptions.obsidianPrompt.get().trim()

        val generated = prompt
            .takeIf { it.isNotEmpty() }
            ?.let {
                translationService.complete(
                    prompt = it,
                    source = vars["source"].orEmpty(),
                    translation = vars["translation"].orEmpty(),
                ).getOrNull()
            }
            ?.takeIf { it.isNotBlank() }

        return vars + ("note" to (generated ?: vars["translation"].orEmpty()))
    }

    companion object {
        private const val MARKDOWN_MIME_TYPE = "text/markdown"
    }
}
