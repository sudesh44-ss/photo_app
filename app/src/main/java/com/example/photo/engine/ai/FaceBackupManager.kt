package com.example.photo.engine.ai

import android.content.Context
import android.net.Uri
import com.example.photo.engine.db.dao.PersonDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class FaceBackupAnchorRecord(
    val poseBucket: FacePoseBucket,
    val yawDeg: Float,
    val qualityScore: Float,
    val embedding: FloatArray
)

data class FaceBackupProfileRecord(
    val clusterId: Long,
    val displayName: String? = null,
    val genderLock: FaceGender = FaceGender.UNKNOWN,
    val adaptiveThreshold: Float = FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD,
    val globalModelVersion: Int = FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION,
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
    val updatedAt: Long = System.currentTimeMillis(),
    val anchors: List<FaceBackupAnchorRecord> = emptyList()
)

data class FaceBackupFeedbackRecord(
    val pairHash: String,
    val label: FeedbackLabel,
    val rawCosineSimilarity: Float,
    val qualityScoreA: Float,
    val qualityScoreB: Float,
    val reasonTag: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
    val sourceDeviceTag: String = ""
)

data class FaceBackupPayload(
    val schemaVersion: Int = FaceBackupManager.SCHEMA_VERSION,
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
    val globalModelVersion: Int = FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<FaceBackupProfileRecord> = emptyList(),
    val feedbackPairs: List<FaceBackupFeedbackRecord> = emptyList()
)

data class AnonymizedPairRecord(
    val label: FeedbackLabel,
    val rawCosineSimilarity: Float,
    val qualityScoreA: Float,
    val qualityScoreB: Float,
    val reasonTag: String = "",
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE
)

data class FeedbackMergeOutcome(
    val mergedPairs: List<FaceFeedbackPair>,
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedDuplicates: Int
)

data class FaceBackupRestoreSummary(
    val success: Boolean,
    val restoredProfiles: Int = 0,
    val insertedCorrections: Int = 0,
    val updatedCorrections: Int = 0,
    val skippedDuplicates: Int = 0,
    val requiresBackgroundReembed: Boolean = false,
    val errorMessage: String? = null
) {
    fun toUserMessage(): String = when {
        !success -> errorMessage ?: "Failed to restore face learning backup."
        requiresBackgroundReembed ->
            "Restored $restoredProfiles people & ${insertedCorrections + updatedCorrections} corrections ($skippedDuplicates duplicates skipped). Model version differs — background re-embedding queued."
        else ->
            "Restored $restoredProfiles people & ${insertedCorrections + updatedCorrections} corrections, skipped $skippedDuplicates duplicates."
    }
}

/**
 * Standalone, conflict-free **Local Face Learning Backup & Restore** + **Opt-In Anonymized Dataset Export**
 * tailored for **GhostFaceNetV2 (512D INT8)** and Glimpse's existing **4-bucket Pose Anchor Bank**
 * (`FRONT`, `LEFT_ANGLE`, `RIGHT_ANGLE`, `ALT_LOOK`).
 *
 * Guarantees:
 * - Zero photos, URIs, file paths, or real device IDs in local backup files.
 * - Zero `displayName`, `faceId`, `clusterId`, or `sourceDeviceTag` in anonymized opt-in exports.
 * - Append-only deduplication by `pairHash` + latest-`updatedAt` conflict resolution.
 * - Independent per-bucket anchor merging dropping near-duplicates (`cosine > 0.96f`) & low quality (`< 0.35f`).
 * - Global vs local threshold separation (`globalDefaultThreshold` never overwrites `adaptiveThreshold`).
 */
object FaceBackupManager {

    const val SCHEMA_VERSION = 1
    const val NEAR_DUPLICATE_COSINE_THRESHOLD = 0.96f
    const val MAX_ANCHORS_PER_BUCKET = 2
    private const val DEVICE_TAG_PREFS = "glimpse_face_backup_prefs"
    private const val KEY_ANON_DEVICE_TAG = "key_anon_source_device_tag"

    fun suggestedBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
        return "glimpse_face_backup_${date}.json"
    }

    fun suggestedAnonymizedFileName(nowMs: Long = System.currentTimeMillis()): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
        return "glimpse_face_dataset_anon_${date}.json"
    }

    fun getOrCreateAnonymousDeviceTag(context: Context): String {
        val prefs = context.getSharedPreferences(DEVICE_TAG_PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_ANON_DEVICE_TAG, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString().replace("-", "").take(16)
        prefs.edit().putString(KEY_ANON_DEVICE_TAG, generated).apply()
        return generated
    }

    /**
     * Rule 1 (Model Signature Check): raw 512D embeddings may only merge directly when
     * `incomingSignature == currentSignature`.
     */
    fun isModelSignatureCompatible(
        incomingSignature: String,
        currentSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE
    ): Boolean = incomingSignature.trim() == currentSignature.trim()

    /**
     * Rules 2 & 3 (Deduplication + Latest-Decision-Wins Conflict Resolution):
     * - Same `pairHash` + same `label` -> skip duplicate.
     * - Same `pairHash` + different `label` -> keep whichever has the higher `updatedAt`.
     */
    fun mergeFeedbackPairs(
        existingPairs: List<FaceFeedbackPair>,
        incomingRecords: List<FaceBackupFeedbackRecord>
    ): FeedbackMergeOutcome {
        val byHash = LinkedHashMap<String, FaceFeedbackPair>()
        for (pair in existingPairs) {
            val hash = pair.pairHash.ifBlank {
                FaceAdaptiveLearningEngine.computePairHash(pair.faceIdA, pair.faceIdB)
            }
            byHash[hash] = pair.copy(pairHash = hash)
        }
        var inserted = 0
        var updated = 0
        var skipped = 0

        for (inc in incomingRecords) {
            if (inc.pairHash.isBlank()) {
                skipped++
                continue
            }
            val current = byHash[inc.pairHash]
            if (current == null) {
                byHash[inc.pairHash] = FaceFeedbackPair(
                    faceIdA = "backup:${inc.pairHash.take(12)}:a",
                    faceIdB = "backup:${inc.pairHash.take(12)}:b",
                    clusterIdA = 0L,
                    clusterIdB = 0L,
                    label = inc.label,
                    rawCosineSimilarity = inc.rawCosineSimilarity,
                    qualityScoreA = inc.qualityScoreA,
                    qualityScoreB = inc.qualityScoreB,
                    reasonTag = inc.reasonTag,
                    timestamp = inc.updatedAt,
                    pairHash = inc.pairHash,
                    updatedAt = inc.updatedAt,
                    modelSignature = inc.modelSignature.ifBlank { FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE },
                    sourceDeviceTag = inc.sourceDeviceTag
                )
                inserted++
            } else if (current.label == inc.label) {
                skipped++
            } else if (inc.updatedAt > current.updatedAt) {
                byHash[inc.pairHash] = current.copy(
                    label = inc.label,
                    rawCosineSimilarity = inc.rawCosineSimilarity,
                    qualityScoreA = inc.qualityScoreA,
                    qualityScoreB = inc.qualityScoreB,
                    reasonTag = inc.reasonTag,
                    updatedAt = inc.updatedAt,
                    modelSignature = inc.modelSignature.ifBlank { current.modelSignature },
                    sourceDeviceTag = inc.sourceDeviceTag.ifBlank { current.sourceDeviceTag }
                )
                updated++
            } else {
                skipped++
            }
        }
        return FeedbackMergeOutcome(
            mergedPairs = byHash.values.toList(),
            insertedCount = inserted,
            updatedCount = updated,
            skippedDuplicates = skipped
        )
    }

    /**
     * Rule 4 (4-Bucket Pose Anchor Merge):
     * Merges `FRONT`, `LEFT_ANGLE`, `RIGHT_ANGLE`, `ALT_LOOK` independently, prioritizing
     * `10,000x` user-verified & higher-quality anchors, dropping low quality (`< 0.35f`)
     * and near-duplicates (`cosine > 0.96f`).
     */
    fun mergePoseAnchorsByBucket(
        existingAnchors: List<PoseAnchor>,
        incomingAnchors: List<FaceBackupAnchorRecord>,
        maxPerBucket: Int = MAX_ANCHORS_PER_BUCKET,
        nearDuplicateCosine: Float = NEAR_DUPLICATE_COSINE_THRESHOLD,
        minQuality: Float = FaceAdaptiveLearningEngine.MIN_FEEDBACK_QUALITY
    ): List<PoseAnchor> {
        val combined = buildList {
            existingAnchors.forEach { add(it) }
            incomingAnchors.forEach {
                add(
                    PoseAnchor(
                        embedding = it.embedding,
                        poseBucket = it.poseBucket,
                        yawDeg = it.yawDeg,
                        qualityScore = it.qualityScore
                    )
                )
            }
        }.filter { it.embedding.isNotEmpty() && it.qualityScore >= minQuality }

        val merged = mutableListOf<PoseAnchor>()
        for (bucket in FacePoseBucket.entries) {
            val candidates = combined
                .filter { it.poseBucket == bucket }
                .sortedByDescending { it.qualityScore }
            val kept = mutableListOf<PoseAnchor>()
            for (cand in candidates) {
                if (kept.size >= maxPerBucket) break
                val isDup = kept.any { existing ->
                    existing.embedding.size == cand.embedding.size &&
                        FaceAdaptiveLearningEngine.cosineSimilarity(existing.embedding, cand.embedding) > nearDuplicateCosine
                }
                if (!isDup) {
                    kept.add(cand)
                }
            }
            merged.addAll(kept)
        }
        return merged
    }

    /**
     * Builds the strict anonymized opt-in dataset from validated feedback pairs:
     * strips `displayName`, `faceId`, `clusterId`, and `sourceDeviceTag`, and filters out
     * low-quality pairs (`< 0.35f`).
     */
    fun buildAnonymizedDataset(
        pairs: List<FaceFeedbackPair>,
        minQuality: Float = FaceAdaptiveLearningEngine.MIN_FEEDBACK_QUALITY
    ): List<AnonymizedPairRecord> = pairs
        .filter { minOf(it.qualityScoreA, it.qualityScoreB) >= minQuality }
        .map {
            AnonymizedPairRecord(
                label = it.label,
                rawCosineSimilarity = it.rawCosineSimilarity,
                qualityScoreA = it.qualityScoreA,
                qualityScoreB = it.qualityScoreB,
                reasonTag = it.reasonTag,
                modelSignature = it.modelSignature.ifBlank { FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE }
            )
        }

    fun exportAnonymizedDatasetJson(
        pairs: List<FaceFeedbackPair>,
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val anon = buildAnonymizedDataset(pairs)
        val sb = StringBuilder()
        sb.append("{\"schemaVersion\":").append(SCHEMA_VERSION)
        sb.append(",\"anonymized\":true")
        sb.append(",\"modelSignature\":\"").append(escapeJson(FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE)).append('"')
        sb.append(",\"exportedAt\":").append(exportedAt)
        sb.append(",\"pairs\":[")
        anon.forEachIndexed { i, p ->
            if (i > 0) sb.append(',')
            sb.append("{\"label\":\"").append(p.label.name).append('"')
            sb.append(",\"rawCosineSimilarity\":").append(p.rawCosineSimilarity)
            sb.append(",\"qualityScoreA\":").append(p.qualityScoreA)
            sb.append(",\"qualityScoreB\":").append(p.qualityScoreB)
            sb.append(",\"reasonTag\":\"").append(escapeJson(p.reasonTag)).append('"')
            sb.append(",\"modelSignature\":\"").append(escapeJson(p.modelSignature)).append('"')
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    fun exportLocalBackupJson(payload: FaceBackupPayload): String {
        val sb = StringBuilder()
        sb.append("{\"schemaVersion\":").append(payload.schemaVersion)
        sb.append(",\"modelSignature\":\"").append(escapeJson(payload.modelSignature)).append('"')
        sb.append(",\"globalModelVersion\":").append(payload.globalModelVersion)
        sb.append(",\"exportedAt\":").append(payload.exportedAt)
        sb.append(",\"profiles\":[")
        payload.profiles.forEachIndexed { i, prof ->
            if (i > 0) sb.append(',')
            sb.append("{\"clusterId\":").append(prof.clusterId)
            if (!prof.displayName.isNullOrBlank()) {
                sb.append(",\"displayName\":\"").append(escapeJson(prof.displayName)).append('"')
            } else {
                sb.append(",\"displayName\":null")
            }
            sb.append(",\"genderLock\":\"").append(prof.genderLock.name).append('"')
            sb.append(",\"adaptiveThreshold\":").append(FaceAdaptiveLearningEngine.clampThreshold(prof.adaptiveThreshold))
            sb.append(",\"globalModelVersion\":").append(prof.globalModelVersion)
            sb.append(",\"modelSignature\":\"").append(escapeJson(prof.modelSignature)).append('"')
            sb.append(",\"updatedAt\":").append(prof.updatedAt)
            sb.append(",\"anchors\":[")
            prof.anchors.forEachIndexed { j, a ->
                if (j > 0) sb.append(',')
                sb.append("{\"poseBucket\":\"").append(a.poseBucket.name).append('"')
                sb.append(",\"yawDeg\":").append(a.yawDeg)
                sb.append(",\"qualityScore\":").append(a.qualityScore)
                sb.append(",\"embedding\":[")
                a.embedding.forEachIndexed { k, v ->
                    if (k > 0) sb.append(',')
                    sb.append(if (v.isFinite()) v else 0f)
                }
                sb.append("]}")
            }
            sb.append("]}")
        }
        sb.append("],\"feedbackPairs\":[")
        payload.feedbackPairs.forEachIndexed { i, fp ->
            if (i > 0) sb.append(',')
            sb.append("{\"pairHash\":\"").append(escapeJson(fp.pairHash)).append('"')
            sb.append(",\"label\":\"").append(fp.label.name).append('"')
            sb.append(",\"rawCosineSimilarity\":").append(fp.rawCosineSimilarity)
            sb.append(",\"qualityScoreA\":").append(fp.qualityScoreA)
            sb.append(",\"qualityScoreB\":").append(fp.qualityScoreB)
            sb.append(",\"reasonTag\":\"").append(escapeJson(fp.reasonTag)).append('"')
            sb.append(",\"updatedAt\":").append(fp.updatedAt)
            sb.append(",\"modelSignature\":\"").append(escapeJson(fp.modelSignature)).append('"')
            sb.append(",\"sourceDeviceTag\":\"").append(escapeJson(fp.sourceDeviceTag)).append('"')
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    /**
     * Parses a versioned local backup JSON produced by [exportLocalBackupJson].
     */
    fun parseLocalBackupJson(json: String): FaceBackupPayload? {
        return try {
            val root = MiniJsonParser(json).parseObject() ?: return null
            val schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: return null
            val modelSignature = (root["modelSignature"] as? String).orEmpty()
                .ifBlank { FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE }
            val globalModelVersion = (root["globalModelVersion"] as? Number)?.toInt()
                ?: FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION
            val exportedAt = (root["exportedAt"] as? Number)?.toLong() ?: 0L

            @Suppress("UNCHECKED_CAST")
            val rawProfiles = root["profiles"] as? List<Map<String, Any?>> ?: emptyList()
            val profiles = rawProfiles.mapNotNull { pm ->
                val cid = (pm["clusterId"] as? Number)?.toLong() ?: return@mapNotNull null
                @Suppress("UNCHECKED_CAST")
                val rawAnchors = pm["anchors"] as? List<Map<String, Any?>> ?: emptyList()
                val anchors = rawAnchors.mapNotNull { am ->
                    @Suppress("UNCHECKED_CAST")
                    val embList = am["embedding"] as? List<Number> ?: return@mapNotNull null
                    val emb = FloatArray(embList.size) { idx -> embList[idx].toFloat() }
                    FaceBackupAnchorRecord(
                        poseBucket = FacePoseBucket.fromRaw(am["poseBucket"] as? String),
                        yawDeg = (am["yawDeg"] as? Number)?.toFloat() ?: 0f,
                        qualityScore = (am["qualityScore"] as? Number)?.toFloat() ?: 0f,
                        embedding = emb
                    )
                }
                FaceBackupProfileRecord(
                    clusterId = cid,
                    displayName = pm["displayName"] as? String,
                    genderLock = FaceGender.fromRaw(pm["genderLock"] as? String),
                    adaptiveThreshold = FaceAdaptiveLearningEngine.clampThreshold(
                        (pm["adaptiveThreshold"] as? Number)?.toFloat()
                            ?: FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD
                    ),
                    globalModelVersion = (pm["globalModelVersion"] as? Number)?.toInt()
                        ?: globalModelVersion,
                    modelSignature = (pm["modelSignature"] as? String).orEmpty().ifBlank { modelSignature },
                    updatedAt = (pm["updatedAt"] as? Number)?.toLong() ?: exportedAt,
                    anchors = anchors
                )
            }

            @Suppress("UNCHECKED_CAST")
            val rawPairs = root["feedbackPairs"] as? List<Map<String, Any?>> ?: emptyList()
            val pairs = rawPairs.mapNotNull { fm ->
                val hash = (fm["pairHash"] as? String)?.trim().orEmpty()
                if (hash.isEmpty()) return@mapNotNull null
                FaceBackupFeedbackRecord(
                    pairHash = hash,
                    label = FeedbackLabel.fromRaw(fm["label"] as? String),
                    rawCosineSimilarity = (fm["rawCosineSimilarity"] as? Number)?.toFloat() ?: 0f,
                    qualityScoreA = (fm["qualityScoreA"] as? Number)?.toFloat() ?: 0f,
                    qualityScoreB = (fm["qualityScoreB"] as? Number)?.toFloat() ?: 0f,
                    reasonTag = (fm["reasonTag"] as? String).orEmpty(),
                    updatedAt = (fm["updatedAt"] as? Number)?.toLong() ?: exportedAt,
                    modelSignature = (fm["modelSignature"] as? String).orEmpty().ifBlank { modelSignature },
                    sourceDeviceTag = (fm["sourceDeviceTag"] as? String).orEmpty()
                )
            }

            FaceBackupPayload(
                schemaVersion = schemaVersion,
                modelSignature = modelSignature,
                globalModelVersion = globalModelVersion,
                exportedAt = exportedAt,
                profiles = profiles,
                feedbackPairs = pairs
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * SAF Export: writes a local versioned JSON backup (zero photos, URIs, file paths, or real device IDs).
     */
    suspend fun exportLocalBackup(
        context: Context,
        uri: Uri,
        personDao: PersonDao
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val deviceTag = getOrCreateAnonymousDeviceTag(context)
            val allPeople = personDao.getAllPeopleForMatching()
            val anchorsByPerson = personDao.getTopPoseAnchorsByPerson(HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON)
            val storedProfiles = personDao.getAllPersonClusterProfiles()

            val profileRecords = allPeople.map { person ->
                val stored = storedProfiles[person.personId]
                val anchors = anchorsByPerson[person.personId].orEmpty().map { a ->
                    FaceBackupAnchorRecord(
                        poseBucket = a.poseBucket,
                        yawDeg = a.yawDeg,
                        qualityScore = a.qualityScore,
                        embedding = a.embedding
                    )
                }
                FaceBackupProfileRecord(
                    clusterId = person.personId,
                    displayName = person.name ?: stored?.displayName,
                    genderLock = person.gender,
                    adaptiveThreshold = stored?.adaptiveThreshold ?: FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD,
                    globalModelVersion = stored?.globalModelVersion ?: FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION,
                    modelSignature = stored?.modelSignature ?: FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
                    updatedAt = stored?.updatedAt ?: person.updatedAt,
                    anchors = anchors
                )
            }

            val pairRecords = personDao.getAllFaceFeedbackPairs().map { p ->
                val hash = p.pairHash.ifBlank { FaceAdaptiveLearningEngine.computePairHash(p.faceIdA, p.faceIdB) }
                FaceBackupFeedbackRecord(
                    pairHash = hash,
                    label = p.label,
                    rawCosineSimilarity = p.rawCosineSimilarity,
                    qualityScoreA = p.qualityScoreA,
                    qualityScoreB = p.qualityScoreB,
                    reasonTag = p.reasonTag,
                    updatedAt = if (p.updatedAt > 0L) p.updatedAt else p.timestamp,
                    modelSignature = p.modelSignature.ifBlank { FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE },
                    sourceDeviceTag = p.sourceDeviceTag.ifBlank { deviceTag }
                )
            }

            val json = exportLocalBackupJson(
                FaceBackupPayload(
                    schemaVersion = SCHEMA_VERSION,
                    modelSignature = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
                    globalModelVersion = FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION,
                    exportedAt = System.currentTimeMillis(),
                    profiles = profileRecords,
                    feedbackPairs = pairRecords
                )
            )
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * SAF Restore: parses JSON and applies all conflict-free merge rules safely on `Dispatchers.IO`.
     */
    suspend fun importLocalBackup(
        context: Context,
        uri: Uri,
        personDao: PersonDao
    ): FaceBackupRestoreSummary = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return@withContext FaceBackupRestoreSummary(
                success = false,
                errorMessage = "Could not open backup file."
            )
            val payload = parseLocalBackupJson(raw)
                ?: return@withContext FaceBackupRestoreSummary(
                    success = false,
                    errorMessage = "Invalid Glimpse face backup file."
                )

            val compatibleModel = isModelSignatureCompatible(payload.modelSignature)
            val existingPairs = personDao.getAllFaceFeedbackPairs()
            val existingByHash = existingPairs.associateBy {
                it.pairHash.ifBlank { FaceAdaptiveLearningEngine.computePairHash(it.faceIdA, it.faceIdB) }
            }
            val mergeOutcome = mergeFeedbackPairs(existingPairs, payload.feedbackPairs)

            for (pair in mergeOutcome.mergedPairs) {
                val existing = existingByHash[pair.pairHash]
                if (existing == null) {
                    personDao.insertFaceFeedbackPair(pair)
                } else if (existing.label != pair.label && pair.updatedAt > existing.updatedAt) {
                    personDao.updateFaceFeedbackPair(pair)
                }
            }

            var restoredProfiles = 0
            if (compatibleModel) {
                val existingPeopleByName = personDao.getAllPeopleForMatching()
                    .filter { !it.name.isNullOrBlank() }
                    .associateBy { it.name!!.trim().lowercase(Locale.ROOT) }
                val existingAnchorsMap = personDao.getTopPoseAnchorsByPerson(HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON)

                for (prof in payload.profiles) {
                    val matchedPerson = prof.displayName
                        ?.trim()
                        ?.lowercase(Locale.ROOT)
                        ?.let { existingPeopleByName[it] }
                        ?: personDao.getPersonById(prof.clusterId)
                    val targetId = matchedPerson?.personId ?: continue
                    val mergedAnchors = mergePoseAnchorsByBucket(
                        existingAnchors = existingAnchorsMap[targetId].orEmpty(),
                        incomingAnchors = prof.anchors
                    )
                    for (anchor in mergedAnchors) {
                        personDao.upsertFaceExemplar(
                            personId = targetId,
                            imageId = -1L,
                            embedding = anchor.embedding,
                            qualityScore = anchor.qualityScore,
                            poseBucket = anchor.poseBucket,
                            yawDeg = anchor.yawDeg,
                            maxExemplarsPerPerson = HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON,
                            isUserVerified = anchor.qualityScore >= FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY
                        )
                    }
                    val existingProfile = personDao.getPersonClusterProfile(targetId)
                    personDao.upsertPersonClusterProfile(
                        PersonClusterProfile(
                            clusterId = targetId,
                            prototypes = mergedAnchors.map { it.embedding }.take(FaceAdaptiveLearningEngine.MAX_PROTOTYPES_PER_CLUSTER),
                            adaptiveThreshold = existingProfile?.adaptiveThreshold ?: prof.adaptiveThreshold,
                            updatedAt = maxOf(existingProfile?.updatedAt ?: 0L, prof.updatedAt),
                            globalModelVersion = existingProfile?.globalModelVersion ?: prof.globalModelVersion,
                            displayName = matchedPerson.name ?: prof.displayName,
                            modelSignature = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE
                        )
                    )
                    restoredProfiles++
                }
            } else {
                // Model signature mismatch: preserve displayName + adaptiveThreshold without comparing incompatible vectors
                for (prof in payload.profiles) {
                    if (!prof.displayName.isNullOrBlank()) {
                        val existing = personDao.getPersonClusterProfile(prof.clusterId)
                        personDao.upsertPersonClusterProfile(
                            PersonClusterProfile(
                                clusterId = prof.clusterId,
                                prototypes = existing?.prototypes ?: emptyList(),
                                adaptiveThreshold = existing?.adaptiveThreshold ?: prof.adaptiveThreshold,
                                updatedAt = maxOf(existing?.updatedAt ?: 0L, prof.updatedAt),
                                globalModelVersion = prof.globalModelVersion,
                                displayName = prof.displayName,
                                modelSignature = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE
                            )
                        )
                        restoredProfiles++
                    }
                }
            }

            FaceBackupRestoreSummary(
                success = true,
                restoredProfiles = restoredProfiles,
                insertedCorrections = mergeOutcome.insertedCount,
                updatedCorrections = mergeOutcome.updatedCount,
                skippedDuplicates = mergeOutcome.skippedDuplicates,
                requiresBackgroundReembed = !compatibleModel
            )
        } catch (e: Exception) {
            FaceBackupRestoreSummary(
                success = false,
                errorMessage = "Restore failed: ${e.message ?: "unknown error"}"
            )
        }
    }

    /**
     * SAF Anonymized Dataset Export (only callable when user enables `"Help Improve Face Accuracy"`).
     * Strips `displayName`, `faceId`, `clusterId`, and `sourceDeviceTag`.
     */
    suspend fun exportAnonymizedDataset(
        context: Context,
        uri: Uri,
        personDao: PersonDao
    ): Int = withContext(Dispatchers.IO) {
        try {
            val allPairs = personDao.getAllFaceFeedbackPairs()
            val anonCount = buildAnonymizedDataset(allPairs).size
            val json = exportAnonymizedDatasetJson(allPairs)
            val written = context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
                true
            } ?: false
            if (written) anonCount else -1
        } catch (_: Exception) {
            -1
        }
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    /**
     * Minimal zero-dependency recursive JSON parser so backup parsing works identically on Android & JVM tests.
     */
    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?>? {
            skipWs()
            if (pos >= src.length || src[pos] != '{') return null
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                val key = parseString() ?: return null
                skipWs()
                if (pos >= src.length || src[pos] != ':') return null
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos >= src.length) return null
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> return null
                }
            }
            return null
        }

        private fun parseArray(): List<Any?>? {
            skipWs()
            if (pos >= src.length || src[pos] != '[') return null
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWs()
                if (pos >= src.length) return null
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> return null
                }
            }
            return null
        }

        private fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> if (src.startsWith("true", pos)) { pos += 4; true } else null
                'f' -> if (src.startsWith("false", pos)) { pos += 5; false } else null
                'n' -> if (src.startsWith("null", pos)) { pos += 4; null } else null
                else -> parseNumber()
            }
        }

        private fun parseString(): String? {
            skipWs()
            if (pos >= src.length || src[pos] != '"') return null
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return null
        }

        private fun parseNumber(): Number? {
            val start = pos
            if (pos < src.length && (src[pos] == '-' || src[pos] == '+')) pos++
            var isFloat = false
            while (pos < src.length) {
                val c = src[pos]
                if (c in '0'..'9') {
                    pos++
                } else if (c == '.' || c == 'e' || c == 'E' || c == '-' || c == '+') {
                    isFloat = true
                    pos++
                } else {
                    break
                }
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDoubleOrNull() else token.toLongOrNull() ?: token.toDoubleOrNull()
        }

        private fun skipWs() {
            while (pos < src.length && (src[pos] == ' ' || src[pos] == '\n' || src[pos] == '\r' || src[pos] == '\t')) {
                pos++
            }
        }
    }
}
