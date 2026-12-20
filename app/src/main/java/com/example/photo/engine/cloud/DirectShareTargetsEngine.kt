package com.example.photo.engine.cloud

import android.Manifest
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ShortcutManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.photo.engine.db.dao.DetectedPersonInImage
import com.example.photo.engine.db.dao.PersonDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactLookupEntry(
    val displayName: String,
    val photoThumbnailUri: String? = null
)

data class DirectPersonTarget(
    val id: String,
    val displayName: String,
    val badgeAppLabel: String,
    val packageName: String,
    val activityName: String? = null,
    val shortcutId: String? = null,
    val faceAvatarPath: String? = null,
    val contactPhotoUri: String? = null,
    val appIcon: Drawable? = null,
    val isAiFaceMatch: Boolean = false
)

/**
 * Resolves Row 1 Direct Person Targets for `GlimpseShareSheet`:
 * 1. AI Face-to-Contact Smart Match (`PersonCluster` names detected in selected photos matched
 *    against `ContactsContract` when `READ_CONTACTS` is granted, falling back cleanly to face crops).
 * 2. Android System Direct Share Shortcuts (`ShortcutManager.getShareTargets` on API 29+).
 * 3. Top installed messaging quick-launchers (`WhatsApp`, `Telegram`, `Instagram`, `Gmail`, `Quick Share`, `NEXA`).
 */
object DirectShareTargetsEngine {

    private val PREFERRED_MESSAGING_PACKAGES = listOf(
        "com.whatsapp",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.google.android.apps.messaging",
        "com.google.android.gm"
    )

    suspend fun loadDirectTargets(
        context: Context,
        personDao: PersonDao?,
        imageIds: List<Long>,
        mimeType: String,
        rankedApps: List<ShareAppGroup>
    ): List<DirectPersonTarget> = withContext(Dispatchers.IO) {
        val result = mutableListOf<DirectPersonTarget>()
        val seenKeys = mutableSetOf<String>()

        // 1. AI Face-to-Contact Smart Match from named faces inside selected images
        val primaryApp = rankedApps.firstOrNull { it.packageName in PREFERRED_MESSAGING_PACKAGES }
            ?: rankedApps.firstOrNull { "nexa" in it.appLabel.lowercase() }
            ?: rankedApps.firstOrNull()

        if (personDao != null && imageIds.isNotEmpty() && primaryApp != null) {
            val detectedPeople = imageIds.take(10)
                .flatMap { id -> runCatching { personDao.getPeopleInImage(id) }.getOrDefault(emptyList()) }
            val contacts = queryContactsIfPermitted(context)
            val aiMatches = matchAiFaceNamesToContacts(
                namedPeople = detectedPeople,
                contacts = contacts,
                defaultMessagingApp = primaryApp
            )
            aiMatches.forEach { target ->
                if (seenKeys.add("ai:${target.displayName.lowercase()}")) {
                    result.add(target)
                }
            }
        }

        // 2. Frequent / Starred Contacts + Reflection-safe Direct Share Shortcuts (when available)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val appByPkg = rankedApps.associateBy { it.packageName }
            val shortcutTargets = queryShortcutShareTargets(context, mimeType, appByPkg)
            shortcutTargets.forEach { target ->
                val key = "sc:${target.packageName}:${target.displayName.lowercase()}"
                if (seenKeys.add(key)) {
                    result.add(target)
                }
            }
        }
        if (primaryApp != null) {
            queryStarredContactsIfPermitted(context).forEach { contact ->
                val key = "ct:${contact.displayName.lowercase()}"
                if (seenKeys.add(key)) {
                    result.add(
                        DirectPersonTarget(
                            id = key,
                            displayName = contact.displayName,
                            badgeAppLabel = primaryApp.appLabel,
                            packageName = primaryApp.packageName,
                            activityName = primaryApp.primaryTarget.activityName,
                            contactPhotoUri = contact.photoThumbnailUri,
                            appIcon = primaryApp.primaryIcon,
                            isAiFaceMatch = false
                        )
                    )
                }
            }
        }

        // 3. Ensure popular messaging & Quick Share targets remain quickly reachable in Row 1
        rankedApps.filter { app ->
            app.packageName in PREFERRED_MESSAGING_PACKAGES ||
                "quick share" in app.appLabel.lowercase() ||
                "nearby" in app.appLabel.lowercase() ||
                "nexa" in app.appLabel.lowercase()
        }.take(6).forEach { app ->
            val key = "app:${app.packageName}"
            if (seenKeys.add(key)) {
                result.add(
                    DirectPersonTarget(
                        id = key,
                        displayName = app.appLabel,
                        badgeAppLabel = app.appLabel,
                        packageName = app.packageName,
                        activityName = app.primaryTarget.activityName,
                        appIcon = app.primaryIcon,
                        isAiFaceMatch = false
                    )
                )
            }
        }

        result.take(14)
    }

    fun matchAiFaceNamesToContacts(
        namedPeople: List<DetectedPersonInImage>,
        contacts: List<ContactLookupEntry>,
        defaultMessagingApp: ShareAppGroup
    ): List<DirectPersonTarget> {
        val uniqueNamed = namedPeople
            .filter { !it.name.isNullOrBlank() }
            .distinctBy { it.name!!.trim().lowercase() }
        if (uniqueNamed.isEmpty()) return emptyList()

        return uniqueNamed.map { person ->
            val cleanName = person.name!!.trim()
            val matchedContact = contacts.firstOrNull { c ->
                val cn = c.displayName.trim()
                cn.equals(cleanName, ignoreCase = true) ||
                    cn.split(' ').firstOrNull().equals(cleanName, ignoreCase = true) ||
                    cn.contains(cleanName, ignoreCase = true)
            }
            DirectPersonTarget(
                id = "ai_person_${person.personId}",
                displayName = matchedContact?.displayName ?: cleanName,
                badgeAppLabel = defaultMessagingApp.appLabel,
                packageName = defaultMessagingApp.packageName,
                activityName = defaultMessagingApp.primaryTarget.activityName,
                faceAvatarPath = person.avatarPath.takeIf { it.isNotBlank() },
                contactPhotoUri = matchedContact?.photoThumbnailUri,
                appIcon = defaultMessagingApp.primaryIcon,
                isAiFaceMatch = true
            )
        }
    }

    private fun queryContactsIfPermitted(context: Context): List<ContactLookupEntry> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        return runCatching {
            val entries = mutableListOf<ContactLookupEntry>()
            val projection = arrayOf(
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI
            )
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                val photoCol = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
                while (cursor.moveToNext() && entries.size < 400) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val photo = if (photoCol >= 0) cursor.getString(photoCol) else null
                    if (!name.isNullOrBlank()) {
                        entries.add(ContactLookupEntry(displayName = name, photoThumbnailUri = photo))
                    }
                }
            }
            entries
        }.getOrDefault(emptyList())
    }

    private fun queryStarredContactsIfPermitted(context: Context): List<ContactLookupEntry> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        return runCatching {
            val entries = mutableListOf<ContactLookupEntry>()
            val projection = arrayOf(
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI
            )
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                "${ContactsContract.Contacts.STARRED} = 1",
                null,
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                val photoCol = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
                while (cursor.moveToNext() && entries.size < 8) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val photo = if (photoCol >= 0) cursor.getString(photoCol) else null
                    if (!name.isNullOrBlank()) {
                        entries.add(ContactLookupEntry(displayName = name, photoThumbnailUri = photo))
                    }
                }
            }
            entries
        }.getOrDefault(emptyList())
    }

    private fun queryShortcutShareTargets(
        context: Context,
        mimeType: String,
        appByPkg: Map<String, ShareAppGroup>
    ): List<DirectPersonTarget> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        return runCatching<List<DirectPersonTarget>> {
            val sm = context.getSystemService(ShortcutManager::class.java) ?: return@runCatching emptyList()
            val filter = IntentFilter(android.content.Intent.ACTION_SEND).apply {
                runCatching { addDataType(mimeType.ifBlank { "*/*" }) }
            }
            val method = ShortcutManager::class.java.methods.firstOrNull {
                it.name == "getShareTargets" && it.parameterTypes.size == 1
            } ?: return@runCatching emptyList()
            val rawList = method.invoke(sm, filter) as? List<*> ?: return@runCatching emptyList()
            rawList.take(8).mapNotNull { res ->
                if (res == null) return@mapNotNull null
                val cls = res.javaClass
                val comp = cls.getMethod("getTargetComponent").invoke(res) as? android.content.ComponentName
                    ?: return@mapNotNull null
                val info = cls.getMethod("getTargetShortcutInfo").invoke(res) as? android.content.pm.ShortcutInfo
                    ?: return@mapNotNull null
                val label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: info.longLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val pkg = comp.packageName
                val group = appByPkg[pkg]
                DirectPersonTarget(
                    id = "shortcut_${pkg}_${info.id}",
                    displayName = label,
                    badgeAppLabel = group?.appLabel ?: pkg.substringAfterLast('.'),
                    packageName = pkg,
                    activityName = comp.className,
                    shortcutId = info.id,
                    appIcon = group?.primaryIcon,
                    isAiFaceMatch = false
                )
            }
        }.getOrDefault(emptyList())
    }
}
