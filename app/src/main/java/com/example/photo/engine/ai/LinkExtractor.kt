package com.example.photo.engine.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.util.Locale

/**
 * Pure-Kotlin OCR URL Extractor (zero cloud, zero Android `Patterns` dependency so it is
 * directly unit-testable on the JVM).
 *
 * Detects `https://...`, `http://...`, `www....`, and clean domains (e.g., `leekduck.com/events`),
 * normalizes missing `https://`, strips trailing punctuation, and deduplicates preserving order.
 */
object LinkExtractor {

    private val URL_REGEX = Regex(
        """(?i)\b(?:https?://|www\.)[^\s<>"]+|\b(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+(?:com|org|net|io|co|in|app|dev|ai|edu|gov|me|gg|tv|info|biz|xyz|online|site|store|cloud|tech|news|blog|shop|link|ly|be|gl|uk|us|ca|au|de|fr|jp)(?:/[^\s<>"]*)?\b"""
    )

    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ')', ']', ';', ':', '!', '?', '\'', '"')

    fun extractUrls(ocrText: String?): List<String> {
        val raw = ocrText?.trim().orEmpty()
        if (raw.length < 4) return emptyList()

        val seenLower = LinkedHashSet<String>()
        val results = mutableListOf<String>()

        for (match in URL_REGEX.findAll(raw)) {
            var token = match.value.trim()
            // Ignore email addresses (preceded immediately by '@')
            val startIdx = match.range.first
            if (startIdx > 0 && raw[startIdx - 1] == '@') continue

            while (token.isNotEmpty() && token.last() in TRAILING_PUNCTUATION) {
                token = token.dropLast(1)
            }
            if (token.length < 4 || !token.contains('.')) continue

            val normalized = when {
                token.startsWith("http://", ignoreCase = true) ||
                    token.startsWith("https://", ignoreCase = true) -> token
                else -> "https://$token"
            }
            val key = normalized.lowercase(Locale.ROOT)
            if (seenLower.add(key)) {
                results.add(normalized)
            }
        }
        return results
    }

    fun openUrlInBrowser(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser app found", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show()
        }
    }
}
