package com.example.photo.engine.viewer

import com.example.photo.model.ScreenshotItem

enum class SmartGalleryActionKind(val defaultLabel: String) {
    CALL_OR_COPY_PHONE("Call / Copy Number"),
    EMAIL_CONTACT("Copy Email"),
    TRACK_OR_OPEN_LINK("Track / Open Link"),
    CLEAN_AND_COPY_TEXT("Clean & Copy Text"),
    CUTOUT_STICKER("Cutout Sticker")
}

data class ResolvedSmartGalleryAction(
    val kind: SmartGalleryActionKind,
    val label: String,
    val payload: String? = null,
    val matchedEntity: DetectedSmartEntity? = null
)

/**
 * Resolves ONE primary highest-intent Smart Gallery Action Pill per image from OCR entities,
 * document traits, and selfie/portrait metadata.
 */
object SmartGalleryActionResolver {

    fun resolvePrimaryAction(
        item: ScreenshotItem,
        entities: List<DetectedSmartEntity>,
        isDocumentCandidate: Boolean,
        isCutoutEligible: Boolean
    ): ResolvedSmartGalleryAction? = resolvePrimaryActionFromSignals(
        ocrText = item.ocrText,
        isScreenshot = item.isScreenshot,
        isSelfie = item.isSelfie,
        entities = entities,
        isDocumentCandidate = isDocumentCandidate,
        isCutoutEligible = isCutoutEligible
    )

    fun resolvePrimaryActionFromSignals(
        ocrText: String?,
        isScreenshot: Boolean,
        isSelfie: Boolean,
        entities: List<DetectedSmartEntity>,
        isDocumentCandidate: Boolean,
        isCutoutEligible: Boolean
    ): ResolvedSmartGalleryAction? {
        // 1. Phone number or Email -> Call / Copy Number (or Email)
        val phoneEntity = entities.firstOrNull { it.type == SmartEntityType.PHONE }
        if (phoneEntity != null) {
            return ResolvedSmartGalleryAction(
                kind = SmartGalleryActionKind.CALL_OR_COPY_PHONE,
                label = "Call ${phoneEntity.displayValue}",
                payload = phoneEntity.rawValue,
                matchedEntity = phoneEntity
            )
        }

        // 2. Tracking ID / PNR or URL Link -> Track / Open Link
        val linkEntity = entities.firstOrNull { it.type == SmartEntityType.URL }
        if (linkEntity != null) {
            return ResolvedSmartGalleryAction(
                kind = SmartGalleryActionKind.TRACK_OR_OPEN_LINK,
                label = "Open Link • ${linkEntity.displayValue}",
                payload = linkEntity.rawValue,
                matchedEntity = linkEntity
            )
        }
        val refEntity = entities.firstOrNull { it.type == SmartEntityType.REFERENCE_ID }
        if (refEntity != null) {
            return ResolvedSmartGalleryAction(
                kind = SmartGalleryActionKind.TRACK_OR_OPEN_LINK,
                label = "Track / Copy • ${refEntity.displayValue}",
                payload = refEntity.rawValue,
                matchedEntity = refEntity
            )
        }

        val emailEntity = entities.firstOrNull { it.type == SmartEntityType.EMAIL }
        if (emailEntity != null) {
            return ResolvedSmartGalleryAction(
                kind = SmartGalleryActionKind.EMAIL_CONTACT,
                label = "Email • ${emailEntity.displayValue}",
                payload = emailEntity.rawValue,
                matchedEntity = emailEntity
            )
        }

        // 3. Skewed Document / Notes -> Clean & Copy Text
        val hasSubstantialText = (ocrText?.trim()?.length ?: 0) >= 40
        if (isDocumentCandidate || (isScreenshot && hasSubstantialText)) {
            return ResolvedSmartGalleryAction(
                kind = SmartGalleryActionKind.CLEAN_AND_COPY_TEXT,
                label = "Clean & Copy Text",
                payload = ocrText
            )
        }

        // 4. Selfie / Portrait -> Cutout Sticker
        if (isSelfie || isCutoutEligible) {
            return ResolvedSmartGalleryAction(
                kind = SmartGalleryActionKind.CUTOUT_STICKER,
                label = "Cutout Sticker"
            )
        }

        return null
    }
}
