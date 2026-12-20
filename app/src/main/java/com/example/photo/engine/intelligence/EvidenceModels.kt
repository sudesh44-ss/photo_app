package com.example.photo.engine.intelligence

import com.example.photo.engine.features.ExtractedEntities
import org.json.JSONArray
import org.json.JSONObject

/**
 * Types of intelligence evidence sources supported by the unified engine.
 */
enum class EvidenceSourceType {
    VISION_AI_MODEL,          // Real LiteRT neural embeddings, visual similarity, visual prototype scoring
    OCR_TEXT_RECOGNITION,     // OCR tokens, structural layout, headings, density
    ENTITY_EXTRACTION,        // UPI, URLs, domains, emails, error codes, currencies, dates
    LIGHTWEIGHT_ALGORITHM,    // Aspect ratio, geometry, screenshot detection, duplicate detection
    IMAGE_METADATA,           // File format, dimensions, capture time, camera info
    USER_FEEDBACK             // Explicit user corrections
}

/**
 * Reliability weight levels for evidence pieces.
 */
enum class EvidenceReliability {
    HIGH,     // Explicit entity regex (UPI, URL, Error code) or high-confidence model output
    MEDIUM,   // Keyword match in context, aspect ratio indicator
    LOW,      // Ambiguous token, low-contrast text, weak visual similarity
    WEAK      // Indirect hint
}

/**
 * Atomic evidence piece used in decision reasoning.
 */
data class IntelligenceEvidence(
    val sourceType: EvidenceSourceType,
    val description: String,
    val weight: Float,
    val reliability: EvidenceReliability = EvidenceReliability.MEDIUM,
    val associatedConcept: String? = null
)

/**
 * Structural/format type of the image, distinct from its semantic topical content.
 */
enum class ImageStructuralType(val displayName: String) {
    SCREENSHOT_MOBILE("Mobile Screenshot"),
    SCREENSHOT_DESKTOP("Desktop/Web Capture"),
    DOCUMENT_RECEIPT("Document / Receipt"),
    CAMERA_PHOTO("Camera Photo"),
    WHATSAPP_MEDIA("WhatsApp Media"),
    MEME_GRAPHIC("Meme / Digital Graphic"),
    UNKNOWN("Unknown Image")
}

/**
 * Assessment of image structural type with confidence and supporting evidence.
 */
data class ImageTypeAssessment(
    val structuralType: ImageStructuralType,
    val confidence: Float,
    val evidence: List<String> = emptyList()
)

/**
 * Structured semantic concept representing image content.
 */
data class SemanticConcept(
    val name: String,
    val normalizedName: String,
    val score: Float,
    val parentConcept: String? = null,
    val relatedConcepts: List<String> = emptyList(),
    val evidenceSources: List<EvidenceSourceType> = emptyList(),
    val isPrimary: Boolean = false
)

/**
 * Comprehensive structured result produced by the Unified Image Intelligence Engine.
 */
data class ImageUnderstandingResult(
    val imageId: Long,
    val engineVersion: String = "2.0.0",
    val modelVersion: String,
    val analyzedAt: Long = System.currentTimeMillis(),

    // Structural assessment (Format)
    val structuralType: ImageTypeAssessment,

    // Semantic concepts (Content)
    val primaryConcept: SemanticConcept,
    val secondaryConcepts: List<SemanticConcept>,
    val allRankedConcepts: List<SemanticConcept>,

    // Main topic and subtopics
    val mainTopic: String,
    val subtopic: String?,

    // Purpose / Functional intent
    val detectedPurpose: String?,

    // Extracted signals
    val keywords: List<String>,
    val entities: ExtractedEntities,
    val tags: List<String>,
    val visualEmbeddingDimension: Int,

    // Calibrated confidence and uncertainty
    val confidence: Float,
    val isNeedsReview: Boolean,
    val uncertaintyReasons: List<String>,
    val confidenceLevel: String = "MEDIUM",
    val explanation: String? = null,

    // Traceable evidence list
    val evidenceList: List<IntelligenceEvidence>,
    val summary: String,

    val processingDurationMs: Long
) {
    /**
     * Serializes to JSON string for SQLite persistence.
     */
    fun toJson(): String {
        val root = JSONObject()
        root.put("imageId", imageId)
        root.put("engineVersion", engineVersion)
        root.put("modelVersion", modelVersion)
        root.put("analyzedAt", analyzedAt)
        root.put("structuralType", structuralType.structuralType.name)
        root.put("structuralConfidence", structuralType.confidence.toDouble())
        root.put("primaryConcept", primaryConcept.name)
        root.put("primaryScore", primaryConcept.score.toDouble())

        val secArr = JSONArray()
        secondaryConcepts.forEach { secArr.put(it.name) }
        root.put("secondaryConcepts", secArr)

        val allRankedArr = JSONArray()
        allRankedConcepts.forEach { c ->
            val obj = JSONObject()
            obj.put("name", c.name)
            obj.put("score", c.score.toDouble())
            obj.put("parent", c.parentConcept ?: "")
            allRankedArr.put(obj)
        }
        root.put("allRankedConcepts", allRankedArr)

        root.put("mainTopic", mainTopic)
        root.put("subtopic", subtopic ?: "")
        root.put("detectedPurpose", detectedPurpose ?: "")

        val tagsArr = JSONArray()
        tags.forEach { tagsArr.put(it) }
        root.put("tags", tagsArr)

        root.put("visualEmbeddingDimension", visualEmbeddingDimension)
        root.put("confidence", confidence.toDouble())
        root.put("confidenceLevel", confidenceLevel)
        if (explanation != null) {
            root.put("explanation", explanation)
        }
        root.put("isNeedsReview", isNeedsReview)

        val uncArr = JSONArray()
        uncertaintyReasons.forEach { uncArr.put(it) }
        root.put("uncertaintyReasons", uncArr)

        val evArr = JSONArray()
        evidenceList.forEach { ev ->
            val evObj = JSONObject()
            evObj.put("source", ev.sourceType.name)
            evObj.put("desc", ev.description)
            evObj.put("weight", ev.weight.toDouble())
            evObj.put("reliability", ev.reliability.name)
            evArr.put(evObj)
        }
        root.put("evidenceList", evArr)

        root.put("summary", summary)
        root.put("processingDurationMs", processingDurationMs)
        return root.toString()
    }

    companion object {
        fun fromJson(jsonStr: String): ImageUnderstandingResult? {
            return try {
                val root = JSONObject(jsonStr)
                val imgId = root.optLong("imageId")
                val engVer = root.optString("engineVersion", "2.0.0")
                val modVer = root.optString("modelVersion", "1.0")
                val analyzedAt = root.optLong("analyzedAt", System.currentTimeMillis())

                val structTypeName = root.optString("structuralType", ImageStructuralType.SCREENSHOT_MOBILE.name)
                val structType = try { ImageStructuralType.valueOf(structTypeName) } catch (_: Exception) { ImageStructuralType.UNKNOWN }
                val structConf = root.optDouble("structuralConfidence", 0.8).toFloat()

                val primName = root.optString("primaryConcept", "Unsorted")
                val primScore = root.optDouble("primaryScore", 0.8).toFloat()
                val primaryConcept = SemanticConcept(
                    name = primName,
                    normalizedName = primName.lowercase(),
                    score = primScore,
                    isPrimary = true
                )

                val secArr = root.optJSONArray("secondaryConcepts") ?: JSONArray()
                val secondaryConcepts = mutableListOf<SemanticConcept>()
                for (i in 0 until secArr.length()) {
                    val sName = secArr.getString(i)
                    secondaryConcepts.add(SemanticConcept(sName, sName.lowercase(), 0.5f))
                }

                val allRankedArr = root.optJSONArray("allRankedConcepts") ?: JSONArray()
                val allRankedConcepts = mutableListOf<SemanticConcept>()
                for (i in 0 until allRankedArr.length()) {
                    val cObj = allRankedArr.getJSONObject(i)
                    val cName = cObj.getString("name")
                    val cScore = cObj.optDouble("score", 0.5).toFloat()
                    val cParent = cObj.optString("parent").ifEmpty { null }
                    allRankedConcepts.add(SemanticConcept(cName, cName.lowercase(), cScore, cParent))
                }

                val mainTopic = root.optString("mainTopic", "Screenshot")
                val subtopic = root.optString("subtopic").ifEmpty { null }
                val detectedPurpose = root.optString("detectedPurpose").ifEmpty { null }

                val tagsArr = root.optJSONArray("tags") ?: JSONArray()
                val tags = mutableListOf<String>()
                for (i in 0 until tagsArr.length()) {
                    tags.add(tagsArr.getString(i))
                }

                val visDim = root.optInt("visualEmbeddingDimension", 0)
                val conf = root.optDouble("confidence", 0.5).toFloat()
                val confLevel = root.optString("confidenceLevel", "MEDIUM")
                val explanation = if (root.has("explanation")) root.optString("explanation") else null
                val isNeedsReview = root.optBoolean("isNeedsReview", false)

                val uncArr = root.optJSONArray("uncertaintyReasons") ?: JSONArray()
                val uncertaintyReasons = mutableListOf<String>()
                for (i in 0 until uncArr.length()) {
                    uncertaintyReasons.add(uncArr.getString(i))
                }

                val evArr = root.optJSONArray("evidenceList") ?: JSONArray()
                val evidenceList = mutableListOf<IntelligenceEvidence>()
                for (i in 0 until evArr.length()) {
                    val evObj = evArr.getJSONObject(i)
                    val sType = try { EvidenceSourceType.valueOf(evObj.getString("source")) } catch (_: Exception) { EvidenceSourceType.LIGHTWEIGHT_ALGORITHM }
                    val rel = try { EvidenceReliability.valueOf(evObj.optString("reliability", "MEDIUM")) } catch (_: Exception) { EvidenceReliability.MEDIUM }
                    evidenceList.add(
                        IntelligenceEvidence(
                            sourceType = sType,
                            description = evObj.optString("desc", ""),
                            weight = evObj.optDouble("weight", 0.5).toFloat(),
                            reliability = rel
                        )
                    )
                }

                val summary = root.optString("summary", "")
                val duration = root.optLong("processingDurationMs", 0L)

                ImageUnderstandingResult(
                    imageId = imgId,
                    engineVersion = engVer,
                    modelVersion = modVer,
                    analyzedAt = analyzedAt,
                    structuralType = ImageTypeAssessment(structType, structConf),
                    primaryConcept = primaryConcept,
                    secondaryConcepts = secondaryConcepts,
                    allRankedConcepts = if (allRankedConcepts.isNotEmpty()) allRankedConcepts else listOf(primaryConcept),
                    mainTopic = mainTopic,
                    subtopic = subtopic,
                    detectedPurpose = detectedPurpose,
                    keywords = emptyList(),
                    entities = ExtractedEntities(),
                    tags = tags,
                    visualEmbeddingDimension = visDim,
                    confidence = conf,
                    isNeedsReview = isNeedsReview,
                    uncertaintyReasons = uncertaintyReasons,
                    confidenceLevel = confLevel,
                    explanation = explanation,
                    evidenceList = evidenceList,
                    summary = summary,
                    processingDurationMs = duration
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
