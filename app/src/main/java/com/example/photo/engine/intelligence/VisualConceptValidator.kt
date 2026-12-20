package com.example.photo.engine.intelligence

import com.example.photo.model.ScreenshotItem
import java.util.Locale

enum class VisualConceptStatus {
    EMPTY,
    VALID_VISUAL,
    NON_VISUAL,
    GIBBERISH,
    UNSUPPORTED_MANUAL_ONLY
}

data class VisualConceptValidationResult(
    val status: VisualConceptStatus,
    val normalizedName: String,
    val expandedLabels: List<String> = emptyList(),
    val suggestedIconKey: String = "folder",
    val message: String = "",
    val isAutoDetectSupported: Boolean = false
)

/**
 * On-Device Visual Concept & ML Label Ontology Validator.
 *
 * Validates user-typed smart folder names against visually detectable object/scene/document
 * classes and rejects non-visual sensory/abstract concepts (`"Air"`, `"Pop Sound"`, `"Silence"`)
 * as well as gibberish (`"kocmdhdh"`) with actionable guidance.
 */
object VisualConceptValidator {

    private data class VisualCluster(
        val keywords: Set<String>,
        val expandedLabels: List<String>,
        val iconKey: String
    )

    private val VISUAL_CLUSTERS = listOf(
        VisualCluster(
            keywords = setOf("pet", "pets", "animal", "animals", "dog", "dogs", "puppy", "puppies", "cat", "cats", "kitten", "kittens", "bird", "birds", "rabbit", "hamster", "parrot", "fish", "turtle"),
            expandedLabels = listOf("Pet", "Dog", "Puppy", "Cat", "Kitten", "Animal", "Bird", "Rabbit", "Hamster"),
            iconKey = "pet"
        ),
        VisualCluster(
            keywords = setOf("water", "river", "ocean", "sea", "lake", "waterfall", "rain", "beach", "splash", "pool", "wave", "waves", "stream"),
            expandedLabels = listOf("Water", "River", "Ocean", "Sea", "Lake", "Waterfall", "Rain", "Beach", "Splash", "Pool"),
            iconKey = "water"
        ),
        VisualCluster(
            keywords = setOf("sky", "cloud", "clouds", "sunset", "sunrise", "sun", "moon", "star", "stars", "rainbow", "night sky"),
            expandedLabels = listOf("Sky", "Cloud", "Clouds", "Sunset", "Sunrise", "Sun", "Moon", "Stars", "Rainbow"),
            iconKey = "sky"
        ),
        VisualCluster(
            keywords = setOf("car", "cars", "vehicle", "vehicles", "auto", "bike", "motorcycle", "scooter", "bicycle", "bus", "train", "plane", "airplane", "flight", "ship", "boat", "traffic"),
            expandedLabels = listOf("Car", "Vehicle", "Motorcycle", "Bicycle", "Bus", "Train", "Airplane", "Boat", "Road"),
            iconKey = "travel"
        ),
        VisualCluster(
            keywords = setOf("food", "meal", "dish", "pizza", "burger", "coffee", "tea", "drink", "beverage", "cake", "dessert", "fruit", "fruits", "dinner", "lunch", "breakfast", "restaurant", "snack"),
            expandedLabels = listOf("Food", "Dish", "Meal", "Pizza", "Coffee", "Dessert", "Fruit", "Drink", "Restaurant"),
            iconKey = "food"
        ),
        VisualCluster(
            keywords = setOf("nature", "tree", "trees", "forest", "mountain", "mountains", "hill", "flower", "flowers", "plant", "plants", "garden", "leaf", "leaves", "park", "snow", "grass"),
            expandedLabels = listOf("Nature", "Tree", "Forest", "Mountain", "Flower", "Plant", "Garden", "Snow", "Landscape"),
            iconKey = "nature"
        ),
        VisualCluster(
            keywords = setOf("selfie", "selfies", "portrait", "portraits", "person", "people", "face", "faces", "family", "friends", "baby", "babies", "kid", "kids", "child", "children", "wedding", "smile"),
            expandedLabels = listOf("Portrait", "Selfie", "Face", "Person", "Family", "Friends", "Child", "Smile", "Wedding"),
            iconKey = "people"
        ),
        VisualCluster(
            keywords = setOf("code", "coding", "programming", "developer", "kotlin", "java", "python", "javascript", "terminal", "cli", "git", "github", "error", "stacktrace", "laptop", "computer", "tech", "gadget", "phone", "keyboard"),
            expandedLabels = listOf("Code", "Programming", "Kotlin", "Terminal", "Laptop", "Computer", "Software", "Keyboard", "Screen"),
            iconKey = "code"
        ),
        VisualCluster(
            keywords = setOf("fashion", "outfit", "outfits", "clothes", "clothing", "shirt", "dress", "shoes", "sneakers", "watch", "watches", "bag", "glasses", "jewelry", "ring", "wardrobe"),
            expandedLabels = listOf("Fashion", "Outfit", "Clothing", "Shirt", "Dress", "Shoes", "Watch", "Glasses", "Jewelry"),
            iconKey = "star"
        ),
        VisualCluster(
            keywords = setOf("book", "books", "study", "notes", "handwriting", "notebook", "page", "paper", "pdf", "receipt", "receipts", "invoice", "bill", "ticket", "passport", "card", "money", "cash", "currency", "upi"),
            expandedLabels = listOf("Book", "Notes", "Document", "Paper", "Receipt", "Invoice", "Ticket", "Card", "Money"),
            iconKey = "note"
        ),
        VisualCluster(
            keywords = setOf("building", "buildings", "architecture", "house", "home", "room", "interior", "furniture", "city", "street", "bridge", "temple", "church", "mandir", "shrine", "worship"),
            expandedLabels = listOf("Building", "Architecture", "Home", "Room", "Furniture", "City", "Street", "Bridge", "Temple"),
            iconKey = "folder"
        ),
        VisualCluster(
            keywords = setOf("birthday", "cake", "candles", "balloons", "celebration"),
            expandedLabels = listOf("Birthday", "Cake", "Candles", "Balloons", "Birthday Party"),
            iconKey = "star"
        ),
        VisualCluster(
            keywords = setOf("marriage", "wedding", "mandap", "bride", "groom", "lehenga", "sherwani", "varmala"),
            expandedLabels = listOf("Marriage / Wedding", "Wedding", "Marriage", "Bride", "Groom"),
            iconKey = "people"
        ),
        VisualCluster(
            keywords = setOf("party", "nightlife", "club", "disco", "dj", "dancing", "drinks"),
            expandedLabels = listOf("Party / Nightlife", "Party", "Nightlife", "Club"),
            iconKey = "star"
        ),
        VisualCluster(
            keywords = setOf("construction", "construction sand", "cement", "bricks", "concrete", "scaffolding", "building site"),
            expandedLabels = listOf("Construction Site", "Construction", "Cement", "Bricks"),
            iconKey = "folder"
        ),
        VisualCluster(
            keywords = setOf("pot", "pots", "clay pot", "terracotta", "ceramic", "pottery", "planters"),
            expandedLabels = listOf("Pots & Ceramics", "Clay Pot", "Terracotta", "Pottery"),
            iconKey = "nature"
        ),
        VisualCluster(
            keywords = setOf("trekking", "trek", "hiking", "hiker", "peak", "peaks", "trail"),
            expandedLabels = listOf("Trekking & Mountains", "Trekking", "Hiking", "Mountains"),
            iconKey = "travel"
        ),
        VisualCluster(
            keywords = setOf("robot", "robots", "android", "mecha", "cyborg", "bot"),
            expandedLabels = listOf("Robots & Mecha", "Robot", "Android", "Mecha"),
            iconKey = "code"
        ),
        VisualCluster(
            keywords = setOf("pokemon", "pokémon", "pikachu", "pokeball", "anime", "manga"),
            expandedLabels = listOf("Pokémon", "Anime", "Manga", "Pikachu"),
            iconKey = "camera"
        ),
        VisualCluster(
            keywords = setOf("sport", "sports", "cricket", "football", "soccer", "gym", "fitness", "workout", "game", "gaming", "art", "painting", "drawing", "sketch", "camera", "fire", "fireworks", "festival", "diwali"),
            expandedLabels = listOf("Sports", "Gym", "Game", "Art", "Drawing", "Camera", "Fireworks", "Festival"),
            iconKey = "camera"
        )
    )

    private val NON_VISUAL_CONCEPTS = setOf(
        "air", "wind", "breeze", "oxygen", "atmosphere", "gas", "vacuum",
        "sound", "pop sound", "noise", "audio", "voice", "echo", "silence", "quiet",
        "music", "melody", "rhythm", "song lyric", "beat", "hum", "whisper",
        "smell", "scent", "odor", "aroma", "fragrance", "stink",
        "taste", "flavor", "sweetness", "bitterness",
        "feeling", "feelings", "emotion", "emotions", "happiness", "sadness", "anger",
        "love", "hate", "fear", "anxiety", "peace", "soul", "spirit", "luck",
        "thought", "thoughts", "mind", "memory", "memories", "time", "gravity",
        "temperature", "heat", "cold", "warmth", "vibe", "vibes", "energy",
        "wifi", "bluetooth", "signal", "speed", "weight", "pressure", "pain"
    )

    private val NON_VISUAL_SINGLE_WORDS = setOf(
        "air", "wind", "breeze", "oxygen", "sound", "noise", "audio", "voice",
        "echo", "silence", "quiet", "smell", "scent", "odor", "aroma", "fragrance",
        "taste", "flavor", "feeling", "feelings", "emotion", "emotions", "thought",
        "thoughts", "luck", "soul", "vibe", "vibes", "gravity", "wifi"
    )

    private val VOWELS = setOf('a', 'e', 'i', 'o', 'u', 'y')

    fun validate(rawInput: String): VisualConceptValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return VisualConceptValidationResult(
                status = VisualConceptStatus.EMPTY,
                normalizedName = "",
                message = ""
            )
        }

        val normalizedLower = trimmed.lowercase(Locale.ROOT)
        val prettyName = trimmed.split(Regex("\\s+")).joinToString(" ") { word ->
            word.replaceFirstChar { ch -> ch.titlecase(Locale.ROOT) }
        }
        val words = normalizedLower.split(Regex("\\s+")).filter { it.isNotBlank() }

        // 1. Check non-visual sensory/abstract concepts BEFORE synonym lookup
        if (normalizedLower in NON_VISUAL_CONCEPTS ||
            words.any { it in NON_VISUAL_SINGLE_WORDS }
        ) {
            return VisualConceptValidationResult(
                status = VisualConceptStatus.NON_VISUAL,
                normalizedName = prettyName,
                isAutoDetectSupported = false,
                message = "'$prettyName' cannot be visually detected in photos. Try a visible subject like 'Sky', 'Clouds', 'Water', or 'Pets'."
            )
        }

        // 2. Direct visual ontology cluster lookup (exact phrase or token)
        val matchedClusters = VISUAL_CLUSTERS.filter { cluster ->
            normalizedLower in cluster.keywords || words.any { it in cluster.keywords }
        }
        if (matchedClusters.isNotEmpty()) {
            val labels = (listOf(prettyName) + matchedClusters.flatMap { it.expandedLabels }).distinct()
            return VisualConceptValidationResult(
                status = VisualConceptStatus.VALID_VISUAL,
                normalizedName = prettyName,
                expandedLabels = labels,
                suggestedIconKey = matchedClusters.first().iconKey,
                isAutoDetectSupported = true,
                message = "Visual concept recognized"
            )
        }

        // 3. Fallback check against ConceptTaxonomy (e.g. "Banking", "Receipts", "Kotlin", etc.)
        val taxonomyMatches = ConceptTaxonomy.matchConceptsFromText(words.toSet())
        if (taxonomyMatches.isNotEmpty()) {
            val topConcept = taxonomyMatches.first().first
            val related = ConceptTaxonomy.getRelatedConcepts(topConcept)
            val labels = (listOf(prettyName, topConcept) + related + ConceptTaxonomy.getQuerySynonymExpansions(normalizedLower)).distinct()
            return VisualConceptValidationResult(
                status = VisualConceptStatus.VALID_VISUAL,
                normalizedName = prettyName,
                expandedLabels = labels,
                suggestedIconKey = "code",
                isAutoDetectSupported = true,
                message = "Smart topic recognized"
            )
        }

        // 4. Gibberish / random consonant-mash check (e.g. "kocmdhdh", "zzzz", "xqptk")
        if (isLikelyGibberish(words, trimmed)) {
            return VisualConceptValidationResult(
                status = VisualConceptStatus.GIBBERISH,
                normalizedName = prettyName,
                isAutoDetectSupported = false,
                message = "Unrecognized name — auto-detection unavailable for random text."
            )
        }

        // 5. Readable name not in visual ontology -> manual folder option
        return VisualConceptValidationResult(
            status = VisualConceptStatus.UNSUPPORTED_MANUAL_ONLY,
            normalizedName = prettyName,
            isAutoDetectSupported = false,
            message = "No automatic visual model labels found for '$prettyName'. You can still create it as a manual folder."
        )
    }

    private fun isLikelyGibberish(words: List<String>, raw: String): Boolean {
        if (raw.length < 2) return true
        val alphaOnly = raw.filter { it.isLetter() }
        if (alphaOnly.isEmpty()) return true

        // Repeated identical character run >= 3 (e.g. "aaa", "xxxx")
        if (Regex("(.)\\1{2,}", RegexOption.IGNORE_CASE).containsMatchIn(alphaOnly)) return true

        for (word in words) {
            val letters = word.filter { it.isLetter() }
            if (letters.isEmpty()) return true
            val vowelCount = letters.count { it in VOWELS }
            if (letters.length >= 4 && vowelCount == 0) return true
            if (letters.length >= 6 && vowelCount.toFloat() / letters.length.toFloat() < 0.22f) return true

            // >= 4 consecutive consonants strongly indicates random mash like "kocmdhdh" (cmdh = 4)
            var consecutiveConsonants = 0
            for (ch in letters) {
                if (ch !in VOWELS) {
                    consecutiveConsonants++
                    if (consecutiveConsonants >= 4) return true
                } else {
                    consecutiveConsonants = 0
                }
            }
        }
        return false
    }

    /**
     * Scans active [items] against [expandedLabels] using whole-token matching so unrelated
     * substrings (like `"cat"` inside `"category"`) never pollute results.
     */
    fun findMatchingItems(
        items: List<ScreenshotItem>,
        expandedLabels: List<String>
    ): List<ScreenshotItem> {
        if (expandedLabels.isEmpty()) return emptyList()
        val labelRegexes = expandedLabels
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .distinct()
            .map { label ->
                val escaped = Regex.escape(label)
                Regex("(?<![a-z0-9])$escaped(?![a-z0-9])", RegexOption.IGNORE_CASE)
            }
        if (labelRegexes.isEmpty()) return emptyList()

        return items.filter { item ->
            val metadataBlob = buildString {
                append(item.filename).append(' ')
                item.aiTitle?.let { append(it).append(' ') }
                item.aiDescription?.let { append(it).append(' ') }
                item.topic?.let { append(it).append(' ') }
                item.subtopic?.let { append(it).append(' ') }
                item.contentType?.let { append(it).append(' ') }
                item.purpose?.let { append(it).append(' ') }
                if (item.tags.isNotEmpty()) append(item.tags.joinToString(" ")).append(' ')
                if (item.relatedConcepts.isNotEmpty()) append(item.relatedConcepts.joinToString(" ")).append(' ')
                item.ocrText?.let { append(it.take(800)) }
            }.lowercase(Locale.ROOT)

            labelRegexes.any { it.containsMatchIn(metadataBlob) }
        }
    }

    /**
     * Computes matching item IDs using pure MobileCLIP cosine similarity against stored
     * 512D image embeddings, enabling zero-OCR custom Smart Folders like "Construction Sand".
     */
    fun findSemanticMatchingIds(
        queryEmbedding: FloatArray,
        storedEmbeddings: Map<Long, FloatArray>,
        minSimilarity: Float = com.example.photo.engine.ai.SemanticVisionEngine.DEFAULT_SEMANTIC_SEARCH_THRESHOLD
    ): Set<Long> {
        if (queryEmbedding.isEmpty() || storedEmbeddings.isEmpty()) return emptySet()
        val matched = LinkedHashSet<Long>()
        for ((imageId, vec) in storedEmbeddings) {
            if (vec.size == queryEmbedding.size) {
                val sim = com.example.photo.engine.ai.SemanticVisionEngine.cosineSimilarity(queryEmbedding, vec)
                if (sim >= minSimilarity) {
                    matched.add(imageId)
                }
            }
        }
        return matched
    }
}
