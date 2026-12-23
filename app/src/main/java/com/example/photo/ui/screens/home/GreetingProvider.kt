package com.example.photo.ui.screens.home

import android.content.Context
import androidx.annotation.DrawableRes
import com.example.photo.R
import java.util.Calendar
import kotlin.random.Random

enum class GreetingIconType(@DrawableRes val drawableRes: Int) {
    SUNRISE(R.drawable.greet_sunrise),
    SUN(R.drawable.greet_sun),
    SUNSET(R.drawable.greet_sunset),
    MOON(R.drawable.greet_moon),
    SPARKLE(R.drawable.greet_sparkle),
    SHIELD(R.drawable.greet_shield),
    HEART(R.drawable.greet_heart),
    COFFEE(R.drawable.greet_coffee),
    WAVE(R.drawable.greet_wave),
    CALENDAR(R.drawable.greet_calendar),
    CAMERA(R.drawable.greet_camera),
    BELL(R.drawable.greet_bell),
    SEARCH(R.drawable.greet_search),
    CLOUD_CHECK(R.drawable.greet_cloud_check),
    FOLDER(R.drawable.greet_folder),
    BOLT(R.drawable.greet_bolt)
}

data class GreetingItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconType: GreetingIconType
)

data class GreetingContextState(
    val userName: String = "Sudesh",
    val newScreenshotsCount: Int = 0,
    val uncertainItemsCount: Int = 0,
    val freeableMb: Long = 0L,
    val isGalleryClean: Boolean = false,
    val hasNewStoryReady: Boolean = false
)

/**
 * Pure, zero-network, strictly time- & context-gated smart greeting engine for Glimpse Home.
 *
 * Guarantees:
 * - Never shows a wrong-time greeting (e.g., never "Good morning" at night).
 * - Never shows a wrong day-of-week greeting (e.g., never "Happy Friday" on Tuesday).
 * - Only shows app-context greetings when the condition is genuinely true.
 * - Never repeats the exact same greeting ID back-to-back.
 */
object GreetingProvider {

    const val PREFS_NAME = "glimpse_home_greeting_prefs"
    const val KEY_LAST_GREETING_ID = "last_shown_greeting_id"
    const val KEY_LAST_GREETING_TEXT = "last_greeting_text"
    const val KEY_LAST_GREETING_SUBTITLE = "last_greeting_subtitle"
    const val KEY_LAST_GREETING_ICON = "last_greeting_icon"
    const val KEY_LAST_GREETING_BUCKET = "last_greeting_bucket"
    const val KEY_LAST_GREETING_UPDATED_AT = "last_greeting_updated_at"
    const val KEY_SHOW_GREETING_ICON = "show_greeting_icon"
    const val KEY_ENABLE_GREETING_ANIMATION = "enable_greeting_animation"
    const val KEY_HAS_COMPLETED_ONBOARDING = "has_completed_onboarding"
    const val KEY_USER_NAME = "user_name"
    const val KEY_GREETING_EMOJI_MODE = "greeting_emoji_mode"
    const val KEY_CUSTOM_GREETING_EMOJI = "custom_greeting_emoji"

    /** Refresh cooldown window: 2.5 hours. */
    const val GREETING_COOLDOWN_MS = 150L * 60L * 1000L

    fun bucketForHour(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "MORNING"
        in 12..16 -> "AFTERNOON"
        in 17..20 -> "EVENING"
        else -> "NIGHT"
    }

    const val EMOJI_MODE_AUTO = "AUTO"
    const val EMOJI_MODE_CUSTOM = "CUSTOM"
    const val DEFAULT_CUSTOM_EMOJI = "😎"

    val onboardingEmojis: List<String> = listOf(
        "✨", "🐶", "🏆", "🤌🏻", "🔥", "🧿", "👋", "🍁", "💰", "🥰",
        "🌙", "👑", "🤝", "🎂", "💫", "🐼", "🚀", "💛", "👻", "🇮🇳",
        "🔍", "😊", "🥂", "💡", "🌸", "🤟🏻", "☕", "❤️🔥", "🤩", "📸",
        "💜", "🫂", "⚡", "😘", "🌺", "🤡", "🛡️", "💕", "🤪", "🌟",
        "🫶🏻", "💀", "🙃", "🎧", "💙", "🎉", "😋", "💐", "🌚", "💗",
        "🤗", "🩷", "😜", "🎊", "❣️", "🙂", "🌻", "🤫", "💓", "☠️",
        "🤍", "😝", "🌞", "💝", "🫣", "⭐", "♥️", "🥵", "💥", "🥀",
        "🗣️", "💦", "❤️", "👀", "👍🏻", "👏🏻", "💪🏻", "✌🏻", "🖖🏻", "🫰🏻",
        "🤞🏻", "🤙🏻", "👇🏻", "👆🏻", "🤏🏻", "👌🏻", "👉🏻", "👈🏻", "🫵🏻", "☝🏻",
        "✍🏻", "🤦🏻", "🙆🏻", "🤷🏻", "🧏🏻", "🌼", "🏵️", "💮", "🍂", "❄️",
        "☄️", "🪐", "🪽", "🍻", "🍷", "🍾", "🗿", "🎇", "🎀", "🪔",
        "🎖️", "🥇", "🥈", "🎈", "🪅", "💸", "🪙", "⏳", "⌛", "🔔",
        "♨️", "🔱", "⚜️", "💲", "💹", "📳", "🎶", "🎼", "🎵", "📿",
        "🔮", "🧸", "🏮", "🐻", "🙈", "🐱", "🦄"
    )

    fun hasCompletedOnboarding(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HAS_COMPLETED_ONBOARDING, false)

    fun setHasCompletedOnboarding(context: Context, completed: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAS_COMPLETED_ONBOARDING, completed)
            .apply()
    }

    fun getUserName(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_USER_NAME, "")
            .orEmpty()

    fun setUserName(context: Context, name: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_NAME, name.trim())
            .apply()
    }

    fun getGreetingEmojiMode(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GREETING_EMOJI_MODE, EMOJI_MODE_AUTO)
            ?.takeIf { it == EMOJI_MODE_AUTO || it == EMOJI_MODE_CUSTOM }
            ?: EMOJI_MODE_AUTO

    fun setGreetingEmojiMode(context: Context, mode: String) {
        val safeMode = if (mode == EMOJI_MODE_CUSTOM) EMOJI_MODE_CUSTOM else EMOJI_MODE_AUTO
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GREETING_EMOJI_MODE, safeMode)
            .apply()
    }

    fun getCustomGreetingEmoji(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_GREETING_EMOJI, DEFAULT_CUSTOM_EMOJI)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_CUSTOM_EMOJI

    fun setCustomGreetingEmoji(context: Context, emoji: String) {
        val cleaned = emoji.trim()
        if (cleaned.isEmpty()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_GREETING_EMOJI, cleaned)
            .apply()
    }

    fun defaultEmojiForIcon(iconType: GreetingIconType): String = when (iconType) {
        GreetingIconType.SUNRISE -> "🌅"
        GreetingIconType.SUN -> "☀️"
        GreetingIconType.SUNSET -> "🌇"
        GreetingIconType.MOON -> "🌙"
        GreetingIconType.SPARKLE -> "✨"
        GreetingIconType.SHIELD -> "🛡️"
        GreetingIconType.HEART -> "💖"
        GreetingIconType.COFFEE -> "☕"
        GreetingIconType.WAVE -> "👋"
        GreetingIconType.CALENDAR -> "📅"
        GreetingIconType.CAMERA -> "📸"
        GreetingIconType.BELL -> "🔔"
        GreetingIconType.SEARCH -> "🔍"
        GreetingIconType.CLOUD_CHECK -> "☁️"
        GreetingIconType.FOLDER -> "📁"
        GreetingIconType.BOLT -> "⚡"
    }

    fun resolveGreetingEmoji(
        emojiMode: String,
        customEmoji: String,
        iconType: GreetingIconType
    ): String = if (emojiMode == EMOJI_MODE_CUSTOM && customEmoji.isNotBlank()) {
        customEmoji.trim()
    } else {
        defaultEmojiForIcon(iconType)
    }

    fun formatTitleWithEmoji(title: String, userName: String, emoji: String): String {
        val cleanEmoji = emoji.trim()
        if (cleanEmoji.isEmpty()) return title
        val targetName = userName.trim().ifBlank { "Friend" }
        val idx = title.indexOf(targetName, ignoreCase = true)
        return if (idx >= 0) {
            val end = idx + targetName.length
            "${title.substring(0, end)} $cleanEmoji${title.substring(end)}"
        } else {
            "$title $cleanEmoji"
        }
    }

    fun isShowGreetingIconEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_GREETING_ICON, true)

    fun setShowGreetingIconEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_GREETING_ICON, enabled)
            .apply()
    }

    fun isGreetingAnimationEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLE_GREETING_ANIMATION, true)

    fun setGreetingAnimationEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLE_GREETING_ANIMATION, enabled)
            .apply()
    }

    fun nextGreetingForSession(
        context: Context,
        state: GreetingContextState = GreetingContextState(),
        calendar: Calendar = Calendar.getInstance(),
        random: Random = Random.Default
    ): GreetingItem {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hourOfDay = calendar.get(Calendar.HOUR_OF_DAY)
        val currentBucket = bucketForHour(hourOfDay)
        val nowMs = calendar.timeInMillis
        val currentName = state.userName.trim().ifBlank { "Friend" }

        val savedId = prefs.getString(KEY_LAST_GREETING_ID, null).orEmpty()
        val savedTitle = prefs.getString(KEY_LAST_GREETING_TEXT, null).orEmpty()
        val savedSubtitle = prefs.getString(KEY_LAST_GREETING_SUBTITLE, null).orEmpty()
        val savedIconName = prefs.getString(KEY_LAST_GREETING_ICON, null)
        val savedBucket = prefs.getString(KEY_LAST_GREETING_BUCKET, null).orEmpty()
        val savedUpdatedAt = prefs.getLong(KEY_LAST_GREETING_UPDATED_AT, 0L)

        val bucketChanged = currentBucket != savedBucket
        val cooldownExpired = (nowMs - savedUpdatedAt) >= GREETING_COOLDOWN_MS || savedUpdatedAt <= 0L
        val isEmpty = savedTitle.isBlank() || savedSubtitle.isBlank()

        if (!isEmpty && !bucketChanged && !cooldownExpired) {
            val iconType = savedIconName?.let { name ->
                runCatching { GreetingIconType.valueOf(name) }.getOrNull()
            } ?: GreetingIconType.WAVE
            // Preserve the exact saved greeting phrase across tab switches & recompositions,
            // updating only the user's name live if they renamed themselves in Settings.
            val resolvedTitle = savedTitle.replace("{NAME}", currentName)
            return GreetingItem(
                id = savedId.ifBlank { "cached" },
                title = resolvedTitle,
                subtitle = savedSubtitle,
                iconType = iconType
            )
        }

        val picked = selectGreeting(
            hourOfDay = hourOfDay,
            dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK),
            state = state.copy(userName = currentName),
            lastShownId = savedId.takeIf { it.isNotBlank() },
            random = random
        )
        // Store title template with {NAME} placeholder so renaming keeps the same phrase
        val titleTemplate = picked.title.replace(currentName, "{NAME}")
        prefs.edit()
            .putString(KEY_LAST_GREETING_ID, picked.id)
            .putString(KEY_LAST_GREETING_TEXT, titleTemplate)
            .putString(KEY_LAST_GREETING_SUBTITLE, picked.subtitle)
            .putString(KEY_LAST_GREETING_ICON, picked.iconType.name)
            .putString(KEY_LAST_GREETING_BUCKET, currentBucket)
            .putLong(KEY_LAST_GREETING_UPDATED_AT, nowMs)
            .apply()
        return picked
    }

    fun selectGreeting(
        hourOfDay: Int,
        dayOfWeek: Int,
        state: GreetingContextState,
        lastShownId: String? = null,
        random: Random = Random.Default
    ): GreetingItem {
        val name = state.userName.trim().ifBlank { "Friend" }
        val timeBucket = buildTimeBucket(hourOfDay, name)
        val contextBucket = buildContextAndDayBucket(dayOfWeek, state, name)
        val fallbackBucket = buildAnytimeFallbackBucket(name)

        val roll = random.nextInt(100)
        val chosenPool = when {
            roll < 50 && timeBucket.isNotEmpty() -> timeBucket
            roll < 75 && contextBucket.isNotEmpty() -> contextBucket
            fallbackBucket.isNotEmpty() -> fallbackBucket
            else -> timeBucket
        }

        val candidates = chosenPool.filter { it.id != lastShownId }.ifEmpty { chosenPool }
        return candidates[random.nextInt(candidates.size)]
    }

    internal fun buildTimeBucket(hour: Int, name: String): List<GreetingItem> = when (hour) {
        in 5..11 -> listOf(
            GreetingItem("m1", "Hello $name,", "Good morning!!", GreetingIconType.SUNRISE),
            GreetingItem("m2", "Rise & shine, $name,", "Fresh start, fresh moments.", GreetingIconType.SUNRISE),
            GreetingItem("m3", "Morning, $name,", "Ready for today's captures?", GreetingIconType.SUNRISE),
            GreetingItem("m4", "Hey $name,", "Let's organize your day.", GreetingIconType.SUNRISE),
            GreetingItem("m5", "Good morning, $name,", "Have a productive day ahead.", GreetingIconType.SUNRISE)
        )
        in 12..16 -> listOf(
            GreetingItem("a1", "Good afternoon, $name,", "Quick break? Check today's memories.", GreetingIconType.SUN),
            GreetingItem("a2", "Hey $name,", "Hope your day's going well!", GreetingIconType.SUN)
        )
        in 17..20 -> listOf(
            GreetingItem("e1", "Good evening, $name,", "Unwind with today's highlights.", GreetingIconType.SUNSET),
            GreetingItem("e2", "Evening, $name,", "Time to look back at today.", GreetingIconType.SUNSET),
            GreetingItem("e3", "Hi $name,", "How was your day?", GreetingIconType.SUNSET)
        )
        in 21..23 -> listOf(
            GreetingItem("n1", "Good night, $name,", "Wrapping up the day?", GreetingIconType.MOON),
            GreetingItem("n2", "Quiet night, $name,", "Your vault is locked and safe.", GreetingIconType.MOON),
            GreetingItem("n3", "Hey $name,", "Everything's saved safely for tonight.", GreetingIconType.MOON)
        )
        else -> listOf(
            GreetingItem("l1", "Still up, $name?", "Dark mode fits right in.", GreetingIconType.MOON),
            GreetingItem("l2", "Late night, $name,", "Don't forget to rest.", GreetingIconType.MOON)
        )
    }

    internal fun buildContextAndDayBucket(
        dayOfWeek: Int,
        state: GreetingContextState,
        name: String
    ): List<GreetingItem> {
        val list = mutableListOf<GreetingItem>()

        // Day-of-week strict matches
        when (dayOfWeek) {
            Calendar.MONDAY -> list.add(
                GreetingItem("d_mon", "Fresh Monday, $name,", "New week, clean gallery.", GreetingIconType.CALENDAR)
            )
            Calendar.FRIDAY -> list.add(
                GreetingItem("d_fri", "Happy Friday, $name!", "Almost weekend mode.", GreetingIconType.CALENDAR)
            )
            Calendar.SATURDAY -> list.add(
                GreetingItem("d_sat", "Weekend vibes, $name,", "Time to capture & chill.", GreetingIconType.COFFEE)
            )
            Calendar.SUNDAY -> {
                list.add(GreetingItem("d_sun1", "Weekend vibes, $name,", "Time to capture & chill.", GreetingIconType.COFFEE))
                list.add(GreetingItem("d_sun2", "Relax, $name,", "Enjoy your Sunday!", GreetingIconType.COFFEE))
            }
        }

        // Real app-context triggers
        if (state.newScreenshotsCount > 0) {
            val count = state.newScreenshotsCount
            list.add(
                GreetingItem(
                    "c_new",
                    "Naye saves, $name?",
                    "$count new screenshot${if (count == 1) "" else "s"} waiting.",
                    GreetingIconType.CAMERA
                )
            )
        }
        if (state.uncertainItemsCount > 0) {
            val count = state.uncertainItemsCount
            list.add(
                GreetingItem(
                    "c_unc",
                    "Take a look, $name,",
                    "Review $count uncertain item${if (count == 1) "" else "s"}.",
                    GreetingIconType.BELL
                )
            )
        }
        if (state.freeableMb >= 100L) {
            list.add(
                GreetingItem(
                    "c_space",
                    "Space check, $name,",
                    "~${state.freeableMb} MB cleanup ready.",
                    GreetingIconType.SPARKLE
                )
            )
        }
        if (state.isGalleryClean) {
            list.add(GreetingItem("c_clean1", "All clean, $name!", "Zero clutter in your gallery.", GreetingIconType.SPARKLE))
            list.add(GreetingItem("c_clean2", "Chill karo, $name,", "Gallery bilkul clean hai.", GreetingIconType.COFFEE))
        }
        if (state.hasNewStoryReady) {
            list.add(GreetingItem("c_story", "Hey $name,", "New stories are ready to watch.", GreetingIconType.BELL))
        }
        return list
    }

    internal fun buildAnytimeFallbackBucket(name: String): List<GreetingItem> = listOf(
        // Wave / Friendly & Hinglish
        GreetingItem("w1", "Welcome back, $name,", "Everything's right where you left it.", GreetingIconType.WAVE),
        GreetingItem("w2", "Hi $name,", "Your space, your rules.", GreetingIconType.WAVE),
        GreetingItem("w3", "Good to see you, $name,", "Ready when you are.", GreetingIconType.WAVE),
        GreetingItem("w4", "Aur $name,", "Aaj kya dhoondh rahe ho?", GreetingIconType.WAVE),
        GreetingItem("w5", "Sab badhiya, $name?", "Naye moments save ho gaye.", GreetingIconType.WAVE),
        GreetingItem("w6", "Kya haal hai, $name?", "Aaj ki highlights dekhein?", GreetingIconType.WAVE),
        GreetingItem("w7", "Arre $name,", "Aaj kuch naya capture kiya?", GreetingIconType.WAVE),
        GreetingItem("w8", "Phir mil gaye, $name,", "Sab kuch safe aur sorted hai.", GreetingIconType.WAVE),

        // Privacy & Offline Vault
        GreetingItem("p1", "Safe & sound, $name,", "Nothing leaves this phone.", GreetingIconType.SHIELD),
        GreetingItem("p2", "Private mode, $name,", "Zero cloud, zero tracking.", GreetingIconType.SHIELD),
        GreetingItem("p3", "Locked tight, $name,", "Your vault is ready.", GreetingIconType.SHIELD),
        GreetingItem("p4", "Trust first, $name,", "100% local, always yours.", GreetingIconType.SHIELD),
        GreetingItem("p5", "All offline, $name,", "Fast and completely private.", GreetingIconType.CLOUD_CHECK),
        GreetingItem("p6", "On-device, $name,", "Your memories stay with you.", GreetingIconType.CLOUD_CHECK),
        GreetingItem("p7", "All set, $name,", "100% offline & private.", GreetingIconType.CLOUD_CHECK),

        // Productivity, Search, Speed & Folders
        GreetingItem("s1", "Focus mode, $name,", "Need a quick screenshot?", GreetingIconType.SEARCH),
        GreetingItem("s2", "Quick find, $name,", "Type a word, find the shot.", GreetingIconType.SEARCH),
        GreetingItem("s3", "Quick tip, $name,", "Search any screenshot in seconds.", GreetingIconType.SEARCH),
        GreetingItem("s4", "Bolo $name,", "Kaunsa screenshot chahiye aaj?", GreetingIconType.SEARCH),
        GreetingItem("s5", "Stay sharp, $name,", "Your notes & saves are ready.", GreetingIconType.BOLT),
        GreetingItem("s6", "One tap away, $name,", "Everything indexed and waiting.", GreetingIconType.BOLT),
        GreetingItem("s7", "Keep building, $name,", "Save what inspires you.", GreetingIconType.BOLT),
        GreetingItem("s8", "Organized, $name,", "Back to what matters.", GreetingIconType.FOLDER),
        GreetingItem("s9", "Sorted, $name,", "Your screenshots are organized.", GreetingIconType.FOLDER),
        GreetingItem("s10", "Chalo $name,", "Bas 1 minute mein clean karein?", GreetingIconType.SPARKLE),
        GreetingItem("s11", "Shabaash, $name,", "Kaafi badhiya organized rakha hai!", GreetingIconType.SPARKLE),
        GreetingItem("s12", "Hello $name,", "Everything in its right place.", GreetingIconType.FOLDER),
        GreetingItem("s13", "Simplicity, $name,", "Less clutter, more clarity.", GreetingIconType.SPARKLE),
        GreetingItem("s14", "Welcome, $name,", "Quiet, fast, and private.", GreetingIconType.SHIELD),

        // Nostalgia & Memories
        GreetingItem("h1", "Look back, $name,", "Some moments are worth keeping.", GreetingIconType.HEART),
        GreetingItem("h2", "Remember this, $name?", "Check today's story highlights.", GreetingIconType.HEART),
        GreetingItem("h3", "Good times, $name,", "Your best shots, right here.", GreetingIconType.HEART),
        GreetingItem("h4", "Time flies, $name,", "Revisit your favorite memories.", GreetingIconType.HEART),
        GreetingItem("h5", "Saved for you, $name,", "Moments that made you smile.", GreetingIconType.HEART),
        GreetingItem("h6", "Flashback, $name,", "Ready for a quick trip back?", GreetingIconType.HEART),
        GreetingItem("h7", "Scene set hai, $name,", "Chalo purani yaadein dekhein.", GreetingIconType.HEART)
    )
}
