package com.example.photo.engine.learning

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.util.Locale

/**
 * Provenance / authority tier of an image-category assignment.
 * Distinguishes automated predictions from explicit user overrides.
 */
enum class CategoryProvenance(val displayName: String) {
    AI_GENERATED("AI Generated"),
    ALGORITHMIC("Algorithmic"),
    AUTOMATIC_DISCOVERY("Auto Discovered"),
    USER_CONFIRMED("User Confirmed"),
    USER_ASSIGNED("User Assigned"),
    USER_CORRECTED("User Corrected"),
    LEARNED_ASSOCIATION("Learned Association");

    val isUserExplicit: Boolean
        get() = this in setOf(USER_CONFIRMED, USER_ASSIGNED, USER_CORRECTED)

    companion object {
        fun fromString(value: String?): CategoryProvenance {
            if (value == null) return AI_GENERATED
            return try {
                valueOf(value.uppercase(Locale.ROOT))
            } catch (_: Exception) {
                AI_GENERATED
            }
        }
    }
}

/**
 * Action types for user feedback.
 */
enum class FeedbackType {
    CATEGORY_CONFIRMED,
    CATEGORY_REJECTED,
    CATEGORY_ADDED,
    CATEGORY_REMOVED,
    CATEGORY_REPLACED,
    SUGGESTION_ACCEPTED,
    SUGGESTION_REJECTED,
    MARKED_UNCERTAIN;

    companion object {
        fun fromString(value: String?): FeedbackType {
            if (value == null) return CATEGORY_CONFIRMED
            return try {
                valueOf(value.uppercase(Locale.ROOT))
            } catch (_: Exception) {
                CATEGORY_CONFIRMED
            }
        }
    }
}

/**
 * Grounded classification confidence level based on multi-source agreement and uncertainty.
 */
enum class ConfidenceLevel(val displayName: String) {
    HIGH("High Confidence"),
    MEDIUM("Medium Confidence"),
    LOW("Low Confidence"),
    UNCERTAIN("Uncertain"),
    CONFLICTING("Conflicting Evidence"),
    NEEDS_REVIEW("Needs Review");

    companion object {
        fun fromScoreAndUncertainty(score: Float, reasons: List<String>): ConfidenceLevel {
            return when {
                reasons.any { it.contains("Ambiguous", ignoreCase = true) || it.contains("conflict", ignoreCase = true) } -> CONFLICTING
                score < 0.35f || reasons.any { it.contains("absent", ignoreCase = true) } -> UNCERTAIN
                score < 0.50f || reasons.isNotEmpty() -> NEEDS_REVIEW
                score < 0.75f -> MEDIUM
                else -> HIGH
            }
        }

        fun fromString(value: String?): ConfidenceLevel {
            if (value == null) return MEDIUM
            return try {
                valueOf(value.uppercase(Locale.ROOT))
            } catch (_: Exception) {
                MEDIUM
            }
        }
    }
}

/**
 * Audit log entry of a persistent user feedback interaction.
 */
data class UserFeedbackRecord(
    val id: Long = 0L,
    val imageId: Long,
    val categoryId: String?,
    val categoryName: String,
    val feedbackType: FeedbackType,
    val previousCategory: String? = null,
    val correctedCategory: String? = null,
    val provenance: String = "USER",
    val timestamp: Long = System.currentTimeMillis(),
    val modelVersion: String? = null,
    val confidenceScore: Float? = null,
    val notes: String? = null,
    val learningApplied: Boolean = false
)

/**
 * Persisted local learning rule mapping recurrent concepts to user-preferred categories.
 */
data class AdaptiveLearningRule(
    val ruleId: String,
    val ruleType: String = "CONCEPT_CATEGORY",
    val sourceConcept: String,
    val targetCategoryId: String,
    val targetCategoryName: String,
    val confidenceWeight: Float = 1.0f,
    val supportCount: Int = 1,
    val rejectionCount: Int = 0,
    val lastAppliedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isActive: Boolean = true
)

/**
 * Objective evaluation metrics measuring classification accuracy and learning progress.
 */
data class AccuracyMetrics(
    val totalClassified: Int,
    val userConfirmedCount: Int,
    val userCorrectedCount: Int,
    val aiOnlyCount: Int,
    val learnedCount: Int,
    val accuracyRate: Float,
    val userCorrectionRate: Float,
    val confirmedRate: Float,
    val lowConfidenceCount: Int,
    val uncertainCount: Int,
    val activeRulesCount: Int,
    val averageRuleWeight: Float = 1.0f,
    val lowConfidenceRate: Float = if (totalClassified > 0) lowConfidenceCount.toFloat() / totalClassified else 0.0f,
    val userConfirmedRate: Float = confirmedRate,
    val overallAccuracyRate: Float = accuracyRate
)

/**
 * Engine managing local adaptive learning, feedback persistence, negative feedback enforcement,
 * and user correction protection completely on-device without cloud telemetry.
 */
class AdaptiveLearningEngine(private val db: SQLiteDatabase) {

    /**
     * Records a feedback action and generates or adjusts local adaptive learning rules.
     */
    fun recordFeedback(record: UserFeedbackRecord): Long {
        val cv = ContentValues().apply {
            put("image_id", record.imageId)
            put("category_id", record.categoryId)
            put("category_name", record.categoryName)
            put("feedback_type", record.feedbackType.name)
            put("previous_category", record.previousCategory)
            put("corrected_category", record.correctedCategory)
            put("provenance", record.provenance)
            put("timestamp", record.timestamp)
            put("model_version", record.modelVersion)
            put("confidence_score", record.confidenceScore)
            put("notes", record.notes)
            put("learning_applied", if (record.learningApplied) 1 else 0)
        }
        return db.insert("user_feedback", null, cv)
    }

    /**
     * Explicit user confirmation of an AI-assigned category.
     */
    fun recordCategoryConfirmed(
        imageId: Long,
        categoryId: String,
        categoryName: String,
        modelVersion: String? = null,
        confidence: Float? = null
    ) {
        recordFeedback(
            UserFeedbackRecord(
                imageId = imageId,
                categoryId = categoryId,
                categoryName = categoryName,
                feedbackType = FeedbackType.CATEGORY_CONFIRMED,
                provenance = CategoryProvenance.USER_CONFIRMED.name,
                modelVersion = modelVersion,
                confidenceScore = confidence
            )
        )
    }

    /**
     * Explicit user correction: replaces or modifies the assigned category.
     */
    fun recordCategoryCorrected(
        imageId: Long,
        oldCategoryId: String?,
        oldCategoryName: String?,
        newCategoryId: String,
        newCategoryName: String,
        notes: String? = null,
        extractedConcepts: List<String> = emptyList()
    ) {
        db.beginTransaction()
        try {
            // 1. Log feedback record
            recordFeedback(
                UserFeedbackRecord(
                    imageId = imageId,
                    categoryId = newCategoryId,
                    categoryName = newCategoryName,
                    feedbackType = FeedbackType.CATEGORY_REPLACED,
                    previousCategory = oldCategoryName,
                    correctedCategory = newCategoryName,
                    provenance = CategoryProvenance.USER_CORRECTED.name,
                    notes = notes
                )
            )

            // 2. If an old category was replaced, register negative feedback for it
            if (!oldCategoryId.isNullOrBlank() && !oldCategoryName.isNullOrBlank()) {
                recordCategoryRejected(imageId, oldCategoryId, oldCategoryName)
            }

            // 3. Learn concept-to-category associations
            if (extractedConcepts.isNotEmpty()) {
                learnFromCorrection(extractedConcepts, newCategoryId, newCategoryName)
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Registers a category rejection for an image so it is never re-assigned.
     */
    fun recordCategoryRejected(imageId: Long, categoryId: String, categoryName: String) {
        val cv = ContentValues().apply {
            put("image_id", imageId)
            put("category_id", categoryId)
            put("category_name", categoryName)
            put("rejected_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("rejected_categories", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Checks whether a category was explicitly rejected for an image.
     */
    fun isCategoryRejectedForImage(imageId: Long, categoryId: String): Boolean {
        val cursor = db.rawQuery(
            "SELECT 1 FROM rejected_categories WHERE image_id = ? AND category_id = ?",
            arrayOf(imageId.toString(), categoryId)
        )
        return cursor.use { it.moveToFirst() }
    }

    /**
     * Returns the set of all category IDs rejected for a given image.
     */
    fun getRejectedCategoryIds(imageId: Long): Set<String> {
        val set = mutableSetOf<String>()
        val cursor = db.rawQuery(
            "SELECT category_id FROM rejected_categories WHERE image_id = ?",
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                set.add(c.getString(0))
            }
        }
        return set
    }

    /**
     * Formulates or updates concept-to-category adaptive learning rules based on user corrections.
     */
    fun learnFromCorrection(
        sourceConcepts: List<String>,
        targetCategoryId: String,
        targetCategoryName: String
    ) {
        val now = System.currentTimeMillis()
        for (rawConcept in sourceConcepts) {
            val concept = rawConcept.trim().lowercase(Locale.ROOT)
            if (concept.length < 3) continue

            val ruleId = "rule_concept_${concept.replace(' ', '_')}_to_${targetCategoryId}"
            val existingCursor = db.rawQuery(
                "SELECT support_count, confidence_weight FROM adaptive_learning_rules WHERE rule_id = ?",
                arrayOf(ruleId)
            )

            if (existingCursor.moveToFirst()) {
                val currentSupport = existingCursor.getInt(0)
                val newSupport = currentSupport + 1
                // Gradually increase weight with repeated reinforcement up to 1.35x
                val newWeight = (1.0f + (newSupport * 0.1f)).coerceAtMost(1.35f)
                val updateCv = ContentValues().apply {
                    put("support_count", newSupport)
                    put("confidence_weight", newWeight)
                    put("last_applied_at", now)
                    put("updated_at", now)
                    put("is_active", 1)
                }
                db.update("adaptive_learning_rules", updateCv, "rule_id = ?", arrayOf(ruleId))
            } else {
                val insertCv = ContentValues().apply {
                    put("rule_id", ruleId)
                    put("rule_type", "CONCEPT_CATEGORY")
                    put("source_concept", concept)
                    put("target_category_id", targetCategoryId)
                    put("target_category_name", targetCategoryName)
                    put("confidence_weight", 1.10f)
                    put("support_count", 1)
                    put("rejection_count", 0)
                    put("last_applied_at", now)
                    put("created_at", now)
                    put("updated_at", now)
                    put("is_active", 1)
                }
                db.insert("adaptive_learning_rules", null, insertCv)
            }
            existingCursor.close()
        }
    }

    /**
     * Queries applicable learned confidence boosts for candidate categories based on active concepts.
     */
    fun getLearnedConceptBoosts(concepts: Collection<String>): Map<String, Float> {
        if (concepts.isEmpty()) return emptyMap()
        val normalized = concepts.map { it.trim().lowercase(Locale.ROOT) }
        val inClause = normalized.joinToString(",") { "'$it'" }

        val boosts = mutableMapOf<String, Float>()
        val cursor = db.rawQuery(
            """
            SELECT target_category_name, MAX(confidence_weight) FROM adaptive_learning_rules
            WHERE is_active = 1 AND source_concept IN ($inClause)
            GROUP BY target_category_name
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val catName = c.getString(0)
                val weight = c.getFloat(1)
                // Convert weight multiplier (e.g. 1.20) into additive boost (e.g. +0.20)
                val boost = (weight - 1.0f).coerceIn(0.05f, 0.35f)
                boosts[catName] = boost
            }
        }
        return boosts
    }

    /**
     * Computes holistic classification accuracy and user feedback metrics.
     */
    fun evaluateAccuracyMetrics(): AccuracyMetrics {
        var totalClassified = 0
        var userConfirmed = 0
        var userCorrected = 0
        var aiOnly = 0
        var learned = 0

        val provCursor = db.rawQuery(
            "SELECT provenance, COUNT(*) FROM image_categories GROUP BY provenance",
            null
        )
        provCursor.use { c ->
            while (c.moveToNext()) {
                val prov = CategoryProvenance.fromString(c.getString(0))
                val count = c.getInt(1)
                totalClassified += count
                when (prov) {
                    CategoryProvenance.USER_CONFIRMED -> userConfirmed += count
                    CategoryProvenance.USER_ASSIGNED, CategoryProvenance.USER_CORRECTED -> userCorrected += count
                    CategoryProvenance.AI_GENERATED, CategoryProvenance.AUTOMATIC_DISCOVERY, CategoryProvenance.ALGORITHMIC -> aiOnly += count
                    CategoryProvenance.LEARNED_ASSOCIATION -> learned += count
                }
            }
        }

        var lowConf = 0
        var uncertain = 0
        val confCursor = db.rawQuery(
            "SELECT confidence_level, COUNT(*) FROM analysis_metadata GROUP BY confidence_level",
            null
        )
        confCursor.use { c ->
            while (c.moveToNext()) {
                val level = ConfidenceLevel.fromString(c.getString(0))
                val count = c.getInt(1)
                if (level == ConfidenceLevel.LOW) lowConf += count
                if (level == ConfidenceLevel.UNCERTAIN || level == ConfidenceLevel.CONFLICTING || level == ConfidenceLevel.NEEDS_REVIEW) {
                    uncertain += count
                }
            }
        }

        var activeRules = 0
        val ruleCursor = db.rawQuery(
            "SELECT COUNT(*) FROM adaptive_learning_rules WHERE is_active = 1",
            null
        )
        ruleCursor.use { c ->
            if (c.moveToFirst()) activeRules = c.getInt(0)
        }

        var avgWeight = 1.0f
        val avgCursor = db.rawQuery("SELECT AVG(confidence_weight) FROM adaptive_learning_rules WHERE is_active = 1", null)
        avgCursor.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) avgWeight = c.getFloat(0)
        }

        val totalSafe = if (totalClassified > 0) totalClassified.toFloat() else 1f
        val accuracyRate = if (totalClassified > 0) (totalClassified - userCorrected).toFloat() / totalSafe else 1.0f
        val correctionRate = if (totalClassified > 0) userCorrected.toFloat() / totalSafe else 0.0f
        val confirmedRate = if (totalClassified > 0) userConfirmed.toFloat() / totalSafe else 0.0f

        return AccuracyMetrics(
            totalClassified = totalClassified,
            userConfirmedCount = userConfirmed,
            userCorrectedCount = userCorrected,
            aiOnlyCount = aiOnly,
            learnedCount = learned,
            accuracyRate = accuracyRate.coerceIn(0f, 1f),
            userCorrectionRate = correctionRate.coerceIn(0f, 1f),
            confirmedRate = confirmedRate.coerceIn(0f, 1f),
            lowConfidenceCount = lowConf,
            uncertainCount = uncertain,
            activeRulesCount = activeRules,
            averageRuleWeight = avgWeight
        )
    }

    /**
     * Retrieves feedback history for an image.
     */
    fun getFeedbackHistory(imageId: Long): List<UserFeedbackRecord> {
        val list = mutableListOf<UserFeedbackRecord>()
        val cursor = db.rawQuery(
            "SELECT * FROM user_feedback WHERE image_id = ? ORDER BY timestamp DESC",
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(parseFeedbackRecord(c))
            }
        }
        return list
    }

    /**
     * Clears all feedback and learning rules completely.
     */
    fun clearAllLearningAndFeedback() {
        db.beginTransaction()
        try {
            db.delete("user_feedback", null, null)
            db.delete("rejected_categories", null, null)
            db.delete("adaptive_learning_rules", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun parseFeedbackRecord(c: Cursor): UserFeedbackRecord {
        return UserFeedbackRecord(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            imageId = c.getLong(c.getColumnIndexOrThrow("image_id")),
            categoryId = if (!c.isNull(c.getColumnIndexOrThrow("category_id"))) c.getString(c.getColumnIndexOrThrow("category_id")) else null,
            categoryName = c.getString(c.getColumnIndexOrThrow("category_name")),
            feedbackType = FeedbackType.fromString(c.getString(c.getColumnIndexOrThrow("feedback_type"))),
            previousCategory = if (!c.isNull(c.getColumnIndexOrThrow("previous_category"))) c.getString(c.getColumnIndexOrThrow("previous_category")) else null,
            correctedCategory = if (!c.isNull(c.getColumnIndexOrThrow("corrected_category"))) c.getString(c.getColumnIndexOrThrow("corrected_category")) else null,
            provenance = c.getString(c.getColumnIndexOrThrow("provenance")),
            timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
            modelVersion = if (!c.isNull(c.getColumnIndexOrThrow("model_version"))) c.getString(c.getColumnIndexOrThrow("model_version")) else null,
            confidenceScore = if (!c.isNull(c.getColumnIndexOrThrow("confidence_score"))) c.getFloat(c.getColumnIndexOrThrow("confidence_score")) else null,
            notes = if (!c.isNull(c.getColumnIndexOrThrow("notes"))) c.getString(c.getColumnIndexOrThrow("notes")) else null,
            learningApplied = c.getInt(c.getColumnIndexOrThrow("learning_applied")) == 1
        )
    }
}
