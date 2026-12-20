package com.example.photo.engine.ai

import java.util.Locale

data class ConceptPrototypeCluster(
    val conceptId: String,
    val displayTitle: String,
    val categoryHint: String? = null,
    val visualPrompts: List<String>,
    val ocrSynonyms: List<String>,
    val queryTriggers: List<String>
)

/**
 * Multi-Prototype Concept & Query Expansion Bank (100% On-Device).
 *
 * Bridges visual icons/scenes lacking explicit text (e.g., GitHub Octocat dark UI /
 * contribution graphs, evening birthday parties, festive weddings) AND multilingual/informal
 * OCR queries (e.g., "paise" / "upi" -> "paid", "debited", "gpay", "phonepe", "₹").
 */
object ConceptAnchorBank {

    val CONCEPT_CLUSTERS: List<ConceptPrototypeCluster> = listOf(
        ConceptPrototypeCluster(
            conceptId = "github_coding",
            displayTitle = "GitHub & Coding",
            categoryHint = "Development",
            visualPrompts = listOf(
                "github octocat cat mascot logo on dark or light screen",
                "github repository pull request branch commit code diff interface",
                "github green contribution activity graph grid squares",
                "dark mode code editor IDE terminal with syntax highlighted source code",
                "software developer readme markdown repository stars and forks page"
            ),
            ocrSynonyms = listOf(
                "github", "octocat", "pull request", "merge", "commit", "branch",
                "repository", "repo", "fork", "stargazers", "git", "diff", "issues",
                "markdown", "readme", "kotlin", "python", "gradle"
            ),
            queryTriggers = listOf(
                "github", "git", "octocat", "repo", "repository", "commit", "pr",
                "pull request", "coding", "code", "programming", "developer", "contribution"
            )
        ),
        ConceptPrototypeCluster(
            conceptId = "party_celebration",
            displayTitle = "Party & Celebration",
            categoryHint = "Events",
            visualPrompts = listOf(
                "people smiling celebrating at an indoor or night party with warm lights",
                "birthday celebration with glowing candles, cake, balloons, and confetti",
                "friends group selfie smiling together at evening celebration event",
                "festive disco party dance floor music lights and celebration drinks"
            ),
            ocrSynonyms = listOf(
                "party", "birthday", "bday", "hbd", "celebration", "cheers",
                "happy birthday", "congrats", "anniversary", "cake", "invite"
            ),
            queryTriggers = listOf(
                "party", "parties", "celebration", "celebrate", "birthday", "bday",
                "nightlife", "club", "bash", "hangout", "cheers"
            )
        ),
        ConceptPrototypeCluster(
            conceptId = "wedding_festive",
            displayTitle = "Wedding & Festive",
            categoryHint = "Events",
            visualPrompts = listOf(
                "traditional indian wedding bride and groom ceremony with garlands",
                "wedding stage mandap decorative flowers marigold lights and guests",
                "festive diwali or family celebration in traditional ethnic clothing"
            ),
            ocrSynonyms = listOf(
                "wedding", "marriage", "shaadi", "nikah", "bride", "groom",
                "sangeet", "mehndi", "haldi", "reception", "rsvp", "engagement"
            ),
            queryTriggers = listOf(
                "wedding", "marriage", "shaadi", "bride", "groom", "festive",
                "festival", "ceremony", "reception", "ethnic"
            )
        ),
        ConceptPrototypeCluster(
            conceptId = "receipts_upi",
            displayTitle = "Receipts & UPI",
            categoryHint = "Finance",
            visualPrompts = listOf(
                "mobile upi payment confirmation checkmark screen with rupee amount",
                "paper shopping bill receipt or printed GST tax invoice",
                "bank account debit transfer transaction details screen"
            ),
            ocrSynonyms = listOf(
                "paid", "debited", "credited", "gpay", "google pay", "phonepe",
                "paytm", "bhim", "upi", "utr", "rupees", "rs", "₹", "inr",
                "invoice", "receipt", "gst", "bill", "transaction", "payment",
                "paise", "paisa", "amount", "total", "balance", "successful"
            ),
            queryTriggers = listOf(
                "paise", "paisa", "upi", "payment", "pay", "paid", "gpay",
                "phonepe", "paytm", "receipt", "receipts", "bill", "bills",
                "invoice", "money", "transaction", "rupee", "rupees", "finance"
            )
        ),
        ConceptPrototypeCluster(
            conceptId = "study_notes",
            displayTitle = "Study & Notes",
            categoryHint = "Study Notes",
            visualPrompts = listOf(
                "handwritten notebook page textbook study notes with pen or highlighter",
                "classroom blackboard whiteboard lecture presentation slides and formulas",
                "educational diagram math physics flowchart study material"
            ),
            ocrSynonyms = listOf(
                "notes", "chapter", "exam", "syllabus", "lecture", "formula",
                "theorem", "definition", "homework", "assignment", "study",
                "university", "college", "question", "answer", "pdf"
            ),
            queryTriggers = listOf(
                "study", "notes", "exam", "homework", "assignment", "lecture",
                "book", "notebook", "syllabus", "padhai", "college", "class"
            )
        ),
        ConceptPrototypeCluster(
            conceptId = "travel_nature",
            displayTitle = "Travel & Nature",
            categoryHint = "Travel",
            visualPrompts = listOf(
                "scenic mountain valley hiking nature landscape with open sky",
                "sunny beach ocean waves coastline vacation scenic view",
                "outdoor road trip highway monument landmark tourist travel photo"
            ),
            ocrSynonyms = listOf(
                "boarding pass", "flight", "pnr", "train", "irctc", "ticket",
                "hotel", "booking", "itinerary", "trip", "vacation", "airport"
            ),
            queryTriggers = listOf(
                "trip", "travel", "vacation", "holiday", "tour", "nature",
                "mountain", "mountains", "beach", "sunset", "trek", "journey"
            )
        ),
        ConceptPrototypeCluster(
            conceptId = "anime_characters",
            displayTitle = "Anime & Characters",
            categoryHint = "Entertainment",
            visualPrompts = listOf(
                "2d japanese anime manga cel shaded cartoon illustration character",
                "3d cgi pixar disney animated character or video game hero portrait"
            ),
            ocrSynonyms = listOf(
                "anime", "manga", "pokemon", "episode", "chibi", "cosplay", "game"
            ),
            queryTriggers = listOf(
                "anime", "manga", "cartoon", "pokemon", "character", "cgi", "3d", "illustration"
            )
        )
    )

    /**
     * Expands a raw search query into multi-prototype visual description prompts for
     * MobileCLIP zero-shot scoring (always preserving the raw query as anchor 0).
     */
    fun expandVisualQueryPrompts(rawQuery: String): List<String> {
        val clean = rawQuery.trim()
        if (clean.isBlank()) return emptyList()
        val lower = clean.lowercase(Locale.ROOT)
        val tokens = lower.split(Regex("\\s+")).filter { it.length >= 2 }

        val expanded = LinkedHashSet<String>()
        expanded += clean

        for (cluster in CONCEPT_CLUSTERS) {
            val matched = cluster.queryTriggers.any { trig ->
                lower.contains(trig) || tokens.any { tok -> trig == tok || (tok.length >= 3 && trig.contains(tok)) }
            }
            if (matched) {
                expanded.addAll(cluster.visualPrompts)
            }
        }
        return expanded.toList()
    }

    /**
     * Expands informal/multilingual or visual queries (e.g., `"paise"`, `"github"`, `"party"`)
     * into high-precision OCR keyword synonyms.
     */
    fun expandOcrSynonyms(rawQuery: String): List<String> {
        val lower = rawQuery.trim().lowercase(Locale.ROOT)
        if (lower.isBlank()) return emptyList()
        val tokens = lower.split(Regex("\\s+")).filter { it.length >= 2 }

        val out = LinkedHashSet<String>()
        for (cluster in CONCEPT_CLUSTERS) {
            val hit = cluster.queryTriggers.any { trig ->
                lower.contains(trig) || tokens.any { tok -> tok == trig || (tok.length >= 3 && trig.contains(tok)) }
            } || cluster.ocrSynonyms.any { syn ->
                lower == syn || tokens.contains(syn)
            }
            if (hit) {
                out.addAll(cluster.ocrSynonyms)
            }
        }
        return out.toList()
    }

    /**
     * Computes combined visual concept similarity against a stored 512-D image vector
     * using max similarity over multi-prototype prompts weighted with direct text match.
     */
    fun scoreConceptPrototypes(
        imageEmbedding: FloatArray,
        prototypeEmbeddings: List<FloatArray>,
        directTextEmbedding: FloatArray? = null
    ): Float {
        if (imageEmbedding.isEmpty()) return 0f
        var bestProto = 0f
        var sumTop2 = 0f
        var secondProto = 0f
        for (proto in prototypeEmbeddings) {
            if (proto.size != imageEmbedding.size) continue
            val sim = SemanticVisionEngine.cosineSimilarity(imageEmbedding, proto)
            if (sim > bestProto) {
                secondProto = bestProto
                bestProto = sim
            } else if (sim > secondProto) {
                secondProto = sim
            }
        }
        sumTop2 = if (secondProto > 0f) (bestProto * 0.72f + secondProto * 0.28f) else bestProto

        val direct = if (directTextEmbedding != null && directTextEmbedding.size == imageEmbedding.size) {
            SemanticVisionEngine.cosineSimilarity(imageEmbedding, directTextEmbedding)
        } else {
            0f
        }
        return maxOf(sumTop2, direct).coerceIn(0f, 1f)
    }
}
