package com.example.photo.engine.ai

/**
 * Strict Activation & Privacy Guard for the **`ViewerScreen` Triple-Tap (`3-Tap`) Quick-Send Shortcut**
 * to **Prompt Studio**.
 *
 * Prevents accidental or silent cloud uploads by enforcing:
 * 1. User has explicitly visited Prompt Studio onboarding (`hasSeenPromptStudioIntro == true`).
 * 2. Setting toggle (`Settings -> Accessibility -> Gestures & Quick Actions`) is ON.
 * 3. A valid local Google AI Studio API key is saved in [AiStudioKeyStore].
 * 4. Viewer is unlocked (`!isSafeViewLocked`), and item is an active photo (`!isVideo && !isRecycled`).
 */
object TripleTapPromptDispatcher {

    fun isTripleTapAllowed(
        hasSeenPromptStudioIntro: Boolean,
        isTripleTapSettingEnabled: Boolean,
        hasConfiguredApiKey: Boolean,
        isSafeViewLocked: Boolean,
        isVideo: Boolean = false,
        isRecycled: Boolean = false
    ): Boolean {
        if (!hasSeenPromptStudioIntro) return false
        if (!isTripleTapSettingEnabled) return false
        if (!hasConfiguredApiKey) return false
        if (isSafeViewLocked) return false
        if (isVideo || isRecycled) return false
        return true
    }

    fun evaluateAndDispatch(
        hasSeenPromptStudioIntro: Boolean,
        isTripleTapSettingEnabled: Boolean,
        keyStore: AiStudioKeyStore,
        isSafeViewLocked: Boolean,
        isVideo: Boolean = false,
        isRecycled: Boolean = false,
        onAllowed: () -> Unit
    ): Boolean {
        val allowed = isTripleTapAllowed(
            hasSeenPromptStudioIntro = hasSeenPromptStudioIntro,
            isTripleTapSettingEnabled = isTripleTapSettingEnabled,
            hasConfiguredApiKey = keyStore.hasApiKey(),
            isSafeViewLocked = isSafeViewLocked,
            isVideo = isVideo,
            isRecycled = isRecycled
        )
        if (allowed) {
            onAllowed()
        }
        return allowed
    }
}
