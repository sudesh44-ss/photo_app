package com.example.photo.engine.learning

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/**
 * Record of an explicit user correction.
 */
data class UserCorrection(
    val id: Long,
    val imageId: Long,
    val fieldName: String,
    val originalValue: String?,
    val correctedValue: String,
    val timestamp: Long
)

/**
 * Manages local user corrections and feedback signals.
 * Personalizes classification weights without cloud telemetry or expensive on-device fine-tuning.
 */
class UserFeedbackEngine(private val db: SQLiteDatabase) {

    /**
     * Records a user correction for an image attribute (e.g. "category", "topic").
     */
    fun recordCorrection(
        imageId: Long,
        fieldName: String,
        originalValue: String?,
        correctedValue: String
    ) {
        val cv = ContentValues().apply {
            put("image_id", imageId)
            put("field_name", fieldName)
            put("original_value", originalValue)
            put("corrected_value", correctedValue.trim())
            put("timestamp", System.currentTimeMillis())
        }
        db.insert("user_corrections", null, cv)
    }

    /**
     * Retrieves all corrections applied to a specific image.
     */
    fun getCorrectionsForImage(imageId: Long): List<UserCorrection> {
        val list = mutableListOf<UserCorrection>()
        val cursor = db.rawQuery(
            "SELECT id, image_id, field_name, original_value, corrected_value, timestamp FROM user_corrections WHERE image_id = ? ORDER BY timestamp DESC",
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val imgCol = c.getColumnIndexOrThrow("image_id")
            val fieldCol = c.getColumnIndexOrThrow("field_name")
            val origCol = c.getColumnIndexOrThrow("original_value")
            val corrCol = c.getColumnIndexOrThrow("corrected_value")
            val timeCol = c.getColumnIndexOrThrow("timestamp")

            while (c.moveToNext()) {
                list.add(
                    UserCorrection(
                        id = c.getLong(idCol),
                        imageId = c.getLong(imgCol),
                        fieldName = c.getString(fieldCol),
                        originalValue = if (!c.isNull(origCol)) c.getString(origCol) else null,
                        correctedValue = c.getString(corrCol),
                        timestamp = c.getLong(timeCol)
                    )
                )
            }
        }
        return list
    }

    /**
     * Retrieves the latest corrected category for an image, if one exists.
     */
    fun getCorrectedCategory(imageId: Long): String? {
        val cursor = db.rawQuery(
            "SELECT corrected_value FROM user_corrections WHERE image_id = ? AND field_name = 'category' ORDER BY timestamp DESC LIMIT 1",
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            if (c.moveToNext()) {
                return c.getString(0)
            }
        }
        return null
    }

    /**
     * Computes category frequency preferences from user corrections to adjust local classification weights.
     */
    fun getPreferredCategoryBiases(): Map<String, Float> {
        val biasMap = mutableMapOf<String, Int>()
        val cursor = db.rawQuery(
            "SELECT corrected_value, COUNT(*) as cnt FROM user_corrections WHERE field_name = 'category' GROUP BY corrected_value",
            null
        )
        cursor.use { c ->
            val valCol = c.getColumnIndexOrThrow("corrected_value")
            val cntCol = c.getColumnIndexOrThrow("cnt")
            while (c.moveToNext()) {
                val cat = c.getString(valCol)
                val count = c.getInt(cntCol)
                biasMap[cat] = count
            }
        }

        val total = biasMap.values.sum().toFloat()
        if (total == 0f) return emptyMap()

        // Normalize bias: up to +0.15 weight boost for frequently chosen categories
        return biasMap.mapValues { (_, count) ->
            (count / total * 0.15f).coerceAtMost(0.15f)
        }
    }

    /**
     * Clears all recorded user corrections and learning history (e.g. on settings reset).
     */
    fun clearAllFeedback() {
        db.delete("user_corrections", null, null)
    }
}
