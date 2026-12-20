package com.example.photo.engine.diagnostics

/**
 * Translates raw JVM/Android exception names, messages, and stacktraces into
 * concise plain-English explanations for users in `Settings -> Bug Report`.
 */
object CrashReasonExplainer {

    private data class ReasonRule(
        val keywords: List<String>,
        val explanation: String
    )

    private val rules = listOf(
        ReasonRule(
            keywords = listOf("OutOfMemoryError"),
            explanation = "The phone ran low on memory while loading a large image or video frame."
        ),
        ReasonRule(
            keywords = listOf("NullPointerException", "KotlinNullPointerException"),
            explanation = "The app tried to use a piece of data that was missing or not loaded yet."
        ),
        ReasonRule(
            keywords = listOf("SecurityException", "Permission"),
            explanation = "A required permission (such as media or notification access) was denied or revoked."
        ),
        ReasonRule(
            keywords = listOf(
                "MediaCodec",
                "ExoPlaybackException",
                "DecoderInitializationException",
                "DecoderException",
                "MediaExtractor",
                "CodecException"
            ),
            explanation = "The video/audio player hit a decoding or format issue with this media file."
        ),
        ReasonRule(
            keywords = listOf(
                "SQLiteException",
                "SQLiteConstraintException",
                "SQLiteDatabase",
                "androidx.room",
                "RoomDatabase"
            ),
            explanation = "A local database read/write conflict happened while updating saved app data."
        ),
        ReasonRule(
            keywords = listOf("FileNotFoundException", "NoSuchFileException", "IOException", "ErrnoException"),
            explanation = "A file could not be read or written (it may have been moved or deleted)."
        ),
        ReasonRule(
            keywords = listOf("ActivityNotFoundException"),
            explanation = "No installed app on this device could open or handle this action."
        )
    )

    fun explain(
        exceptionName: String,
        message: String?,
        fullStackTrace: String? = null
    ): String {
        val searchBlob = buildString {
            append(exceptionName)
            if (!message.isNullOrBlank()) {
                append(' ')
                append(message)
            }
            if (!fullStackTrace.isNullOrBlank()) {
                append(' ')
                append(fullStackTrace.take(2500))
            }
        }

        for (rule in rules) {
            if (rule.keywords.any { kw -> searchBlob.contains(kw, ignoreCase = true) }) {
                return rule.explanation
            }
        }

        val simpleException = exceptionName
            .substringAfterLast('.')
            .ifBlank { "AppError" }
        val cleanMsg = message
            ?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.take(140)
            ?.takeIf { it.isNotBlank() }

        return if (cleanMsg != null) {
            "An unexpected $simpleException occurred: $cleanMsg"
        } else {
            "An unexpected $simpleException interrupted the current screen action."
        }
    }
}
