package com.example.photo.engine.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.ui.components.GlimpseAlertDialog
import com.example.photo.ui.theme.LocalAppColors
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Offline-first SharedPreferences backing store for Playful Reminders & Glimpse Special Mode.
 */
object PlayfulNotificationPrefs {
    private const val PREFS_NAME = "glimpse_playful_notifications_prefs"
    private const val KEY_PLAYFUL_ENABLED = "playful_reminders_enabled"
    private const val KEY_SPECIAL_MODE = "special_mode_enabled"
    private const val KEY_LAST_POPUP_MS = "last_special_popup_timestamp"
    private const val KEY_POPUP_DISMISS_COUNT = "special_popup_dismiss_count"
    private const val KEY_LAST_NOTIF_MS = "last_notification_timestamp"
    private const val KEY_LAST_NOTIF_ID = "last_notification_message_id"
    private const val KEY_LAST_APP_OPEN_MS = "last_app_open_timestamp"
    private const val KEY_LAST_FESTIVAL_YEAR = "last_festival_sent_"

    const val POPUP_COOLDOWN_MS = 4L * 24L * 60L * 60L * 1000L // 4 days (1–2x/week max)
    const val MAX_POPUP_DISMISSALS = 3
    const val NORMAL_MIN_INTERVAL_MS = 2L * 24L * 60L * 60L * 1000L // 2 days
    const val SPECIAL_MIN_INTERVAL_MS = 22L * 60L * 60L * 1000L // ~1/day

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPlayfulEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PLAYFUL_ENABLED, true)

    fun setPlayfulEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PLAYFUL_ENABLED, enabled).apply()
    }

    fun isSpecialModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPECIAL_MODE, false)

    fun setSpecialModeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPECIAL_MODE, enabled).apply()
    }

    fun recordAppOpen(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_APP_OPEN_MS, nowMs).apply()
    }

    fun lastAppOpenMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_APP_OPEN_MS, 0L)

    fun lastNotificationMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_NOTIF_MS, 0L)

    fun lastNotificationId(context: Context): String =
        prefs(context).getString(KEY_LAST_NOTIF_ID, "").orEmpty()

    fun recordNotificationSent(context: Context, messageId: String, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putLong(KEY_LAST_NOTIF_MS, nowMs)
            .putString(KEY_LAST_NOTIF_ID, messageId)
            .apply()
    }

    fun wasFestivalSentThisYear(context: Context, festivalId: String, year: Int): Boolean =
        prefs(context).getInt("$KEY_LAST_FESTIVAL_YEAR$festivalId", -1) == year

    fun markFestivalSent(context: Context, festivalId: String, year: Int) {
        prefs(context).edit().putInt("$KEY_LAST_FESTIVAL_YEAR$festivalId", year).apply()
    }

    fun shouldShowSpecialModePopup(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val p = prefs(context)
        if (!p.getBoolean(KEY_PLAYFUL_ENABLED, true)) return false
        if (p.getBoolean(KEY_SPECIAL_MODE, false)) return false
        if (p.getInt(KEY_POPUP_DISMISS_COUNT, 0) >= MAX_POPUP_DISMISSALS) return false
        val lastShown = p.getLong(KEY_LAST_POPUP_MS, 0L)
        return lastShown <= 0L || (nowMs - lastShown) >= POPUP_COOLDOWN_MS
    }

    fun onSpecialPopupDismissed(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        val count = p.getInt(KEY_POPUP_DISMISS_COUNT, 0) + 1
        p.edit()
            .putInt(KEY_POPUP_DISMISS_COUNT, count)
            .putLong(KEY_LAST_POPUP_MS, nowMs)
            .apply()
    }

    fun onSpecialPopupAccepted(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putBoolean(KEY_SPECIAL_MODE, true)
            .putLong(KEY_LAST_POPUP_MS, nowMs)
            .apply()
    }
}

data class PlayfulMessage(
    val id: String,
    val line: String,
    val specialOnly: Boolean = false
)

/**
 * Single-line playful notification repository synced with root `NOTIFICATIONS.md`.
 */
object PlayfulNotificationRepository {
    private val FLIRT_ALLOWLIST = setOf(
        "night", "party", "club", "neon", "dress", "suit", "jacket", "sunglasses", "denim"
    )
    private val FLIRT_BLOCKLIST = setOf(
        "diya", "rangoli", "fireworks", "sari", "kurta", "lehenga", "ethnic",
        "temple", "puja", "family", "document", "text", "child", "baby", "elderly"
    )

    val normalIdleMessages: List<PlayfulMessage> = listOf(
        PlayfulMessage("idle_01", "Aaj Glimpse par tumhari ek bhi glimpse nahi mili 👉🏻👈🏻"),
        PlayfulMessage("idle_02", "Kuchu puchu, tum kahan gaye? 🥺 Tumhare screenshots tumhara wait kar rahe hain!"),
        PlayfulMessage("idle_03", "Sabki photos toh aa gayi, bas tumhari ek glimpse missing hai 👉🏻👈🏻"),
        PlayfulMessage("idle_04", "Glimpse khali sa lag raha hai... shayad tumhari ek glimpse ki kami hai 🥺"),
        PlayfulMessage("idle_05", "Lagta hai aaj tumne Glimpse se chhutti le li... ek glimpse toh de jao! 😅"),
        PlayfulMessage("idle_06", "Oye! Aaj Glimpse ko tumhari glimpse kyun nahi mili? 👉🏻👈🏻"),
        PlayfulMessage("idle_07", "Ek glimpse hi de jao yaar 🥺 Tumhari gallery tumhein yaad kar rahi hai."),
        PlayfulMessage("idle_08", "Zero glimpses of you today on Glimpse 👀 Aao, zara haal-chaal le lete hain!"),
        PlayfulMessage("idle_09", "Gallery ka haal dekh kar lagta hai tum sirf screenshots lete ho, padhte nahi? 😅"),
        PlayfulMessage("idle_10", "Phone ki memory full hone wali hai, aur tum chill kar rahe ho? 🫠"),
        PlayfulMessage("idle_11", "Kabhi apni gallery se bhi mil liya karo, woh tumhara hi wait kar rahi hai 👀"),
        PlayfulMessage("idle_12", "Aaj koi mast meme mila kya? Save kiya ho toh sort bhi kar dein 😉"),
        PlayfulMessage("idle_13", "Ek scroll apni purani photos par bhi maar lo, mood fresh ho jayega ✨"),
        PlayfulMessage("idle_14", "Screenshot lekar bhool jana — national hobby ban chuki hai na? 😂"),
        PlayfulMessage("idle_15", "Duplicate photos ki party chal rahi hai phone mein, khatam karein? 🎉"),
        PlayfulMessage("idle_16", "Bina Wi-Fi, bina tension — chalo gallery thodi halka kar lete hain 🚀"),
        PlayfulMessage("idle_17", "Thodi der reels chhod kar apni asli memories dekh lo 📸"),
        PlayfulMessage("idle_18", "Arre yaar, 2 minute mein saare extra screenshots gayab ho jayenge! 🧹"),
        PlayfulMessage("idle_19", "No drama, no pushy reminders… bas ek chhota sa 'Hi' bolne aaya tha 👋")
    )

    val specialExtraMessages: List<PlayfulMessage> = listOf(
        PlayfulMessage("sp_roast_01", "Tumhari gallery dekh kar lagta hai tumhara 'Delete' button toot gaya hai 💀", true),
        PlayfulMessage("sp_roast_06", "Gallery mein itne screenshots pade hain, UPSC nikal jayega inse 📚", true),
        PlayfulMessage("sp_roast_07", "Blur photo ko 'Aesthetic' bol kar kab tak save rakhoge? 👀", true),
        PlayfulMessage("sp_roast_08", "Storage full hone wali hai, aur tum abhi bhi memes download kar rahe ho? Legend. 😂", true),
        PlayfulMessage("sp_vid_01", "4GB ka video record karke bologe — 'Memory full kaise ho gayi?' Nice. 💀", true),
        PlayfulMessage("sp_vid_06", "Woh 'baad mein dekhunga' wale downloaded videos ab retire hone ko ready hain 🪦", true),
        PlayfulMessage("sp_stu_01", "Jaise syllabus bacha hua hai, waise hi purani videos bhi bacha kar rakhi hain… waah! 📚💀", true),
        PlayfulMessage("sp_stu_02", "Syllabus toh pending hai hi, purani videos ka backlog bhi ban gaya hai 🫡", true),
        PlayfulMessage("sp_dark_01", "Tumhari gallery dekh kar phone khud reset hone ki soch raha hai 💀", true),
        PlayfulMessage("sp_dark_05", "Woh 'temporary' photo jo 2 saal se padi hai — tumhare commitment se zyada loyal hai 😭", true),
        PlayfulMessage("sp_dark_09", "Storage full ho gayi hai, bilkul tumhare patience ki tarah. Khali karein? ⚡", true),
        PlayfulMessage("sp_nrz_01", "Bas ab bohot ho gaya! 2 minute mein aake apni photos check karo warna… kuch nahi, bas bura lagega 👉🏻👈🏻😤", true),
        PlayfulMessage("sp_nrz_02", "Accha thik hai, ignore kar lo… main bhi ab notification bhejne mein nakhre karunga 👉🏻👈🏻😤", true),
        PlayfulMessage("sp_nrz_03", "Seedha bolo na, koi aur gallery app pasand aa gaya hai kya? 😒", true),
        PlayfulMessage("sp_nrz_04", "Haan haan, bade log ho gaye ho… ab Glimpse se milne ka time kahan hai! 😤", true),
        PlayfulMessage("sp_nrz_05", "Aise hi rooth ke rahoge toh tumhare screenshots khud hi dharna de denge 👉🏻👈🏻", true),
        PlayfulMessage("sp_nrz_08", "Jao, nahi bolna mujhse… bas 10 second ke liye open karke chale jao na 👉🏻👈🏻", true),
        PlayfulMessage("sp_nrz_11", "Ek baar 'Hi' toh bol do, itna bhi kya gussa… hum dono ek hi phone mein rehte hain! 👉🏻👈🏻", true)
    )

    fun isQuietHours(calendar: Calendar = Calendar.getInstance()): Boolean {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 9
    }

    fun isFlirtyContextAllowed(
        isCameraFolder: Boolean,
        faceCount: Int,
        labels: Set<String>
    ): Boolean {
        if (!isCameraFolder || faceCount != 1) return false
        val lower = labels.map { it.lowercase(Locale.ROOT) }.toSet()
        if (lower.any { it in FLIRT_BLOCKLIST }) return false
        return lower.any { it in FLIRT_ALLOWLIST }
    }

    fun pickFestivalMessage(calendar: Calendar = Calendar.getInstance()): PlayfulMessage? {
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return when {
            (month == 12 && day == 31) || (month == 1 && day == 1) ->
                PlayfulMessage("fest_ny", "Naya saal aa gaya, par gallery mein wahi purane screenshots? 😅 Fresh start karein?")
            month == 1 && day == 26 ->
                PlayfulMessage("fest_rd", "Aazadi sirf desh ko nahi, phone ki storage ko bhi milni chahiye! 🇮🇳")
            else -> null
        }
    }

    fun pickNextMessage(
        specialModeEnabled: Boolean,
        lastMessageId: String,
        random: Random = Random.Default
    ): PlayfulMessage {
        val pool = if (specialModeEnabled) normalIdleMessages + specialExtraMessages else normalIdleMessages
        val filtered = pool.filter { it.id != lastMessageId }.ifEmpty { pool }
        return filtered[random.nextInt(filtered.size)]
    }
}

/**
 * Offline periodic `WorkManager` worker delivering clean single-line playful reminders.
 */
class PlayfulReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!PlayfulNotificationPrefs.isPlayfulEnabled(applicationContext)) return Result.success()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val nowCal = Calendar.getInstance()
        if (PlayfulNotificationRepository.isQuietHours(nowCal)) return Result.success()

        val nowMs = nowCal.timeInMillis
        val year = nowCal.get(Calendar.YEAR)

        // Priority 1: Fixed calendar festival (once per event/year)
        val festival = PlayfulNotificationRepository.pickFestivalMessage(nowCal)
        if (festival != null && !PlayfulNotificationPrefs.wasFestivalSentThisYear(applicationContext, festival.id, year)) {
            showSingleLineNotification(applicationContext, festival)
            PlayfulNotificationPrefs.markFestivalSent(applicationContext, festival.id, year)
            PlayfulNotificationPrefs.recordNotificationSent(applicationContext, festival.id, nowMs)
            return Result.success()
        }

        // Priority 2: Idle reminder respecting mode frequency cap
        val specialMode = PlayfulNotificationPrefs.isSpecialModeEnabled(applicationContext)
        val minInterval = if (specialMode) {
            PlayfulNotificationPrefs.SPECIAL_MIN_INTERVAL_MS
        } else {
            PlayfulNotificationPrefs.NORMAL_MIN_INTERVAL_MS
        }
        val lastSent = PlayfulNotificationPrefs.lastNotificationMs(applicationContext)
        val lastOpen = PlayfulNotificationPrefs.lastAppOpenMs(applicationContext)
        val idleRequiredMs = if (specialMode) 18L * 60L * 60L * 1000L else 24L * 60L * 60L * 1000L

        if (lastSent > 0L && (nowMs - lastSent) < minInterval) return Result.success()
        if (lastOpen > 0L && (nowMs - lastOpen) < idleRequiredMs) return Result.success()

        val next = PlayfulNotificationRepository.pickNextMessage(
            specialModeEnabled = specialMode,
            lastMessageId = PlayfulNotificationPrefs.lastNotificationId(applicationContext)
        )
        showSingleLineNotification(applicationContext, next)
        PlayfulNotificationPrefs.recordNotificationSent(applicationContext, next.id, nowMs)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "glimpse_playful_reminders"
        const val NOTIFICATION_ID = 7401
        private const val WORK_NAME = "glimpse_playful_reminder_work"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PlayfulReminderWorker>(6, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun showSingleLineNotification(context: Context, message: PlayfulMessage) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Playful Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Friendly single-line reminders from Glimpse"
                }
                nm.createNotificationChannel(channel)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_scan_notification)
                .setContentTitle(message.line)
                .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(message.line))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            nm.notify(NOTIFICATION_ID, notification)
        }
    }
}

/**
 * Tasteful weekly opt-in dialog inviting Normal Mode users to unlock Glimpse Special Mode.
 */
@Composable
fun SpecialModeOptInDialog(
    onTurnOn: () -> Unit,
    onMaybeLater: () -> Unit
) {
    val colors = LocalAppColors.current
    GlimpseAlertDialog(
        onDismissRequest = onMaybeLater,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Glimpse Special Mode unlock karein? ✨",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Thode zyada witty, naraz aur filmy notifications — sirf tab jab aap chaho. Kabhi bhi band kar sakte ho.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = colors.textSecondary
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onTurnOn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Turn On", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onMaybeLater) {
                Text("Maybe Later", color = colors.textSecondary)
            }
        }
    )
}
