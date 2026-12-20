package com.example.photo.engine.cloud

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.Keep
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.ConnectedGoogleAccountEntity
import com.example.photo.engine.db.dao.GoogleCloudAccountDao
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

@Keep
sealed class OAuthLaunchStep {
    data class NeedResolution(val intentSenderRequest: IntentSenderRequest) : OAuthLaunchStep()
    data class Authorized(val account: ConnectedGoogleAccountEntity) : OAuthLaunchStep()
    data class Error(val message: String) : OAuthLaunchStep()
}

/**
 * Coordinates isolated multi-account Google OAuth 2.0 consent, account switching,
 * profile metadata lookup, encrypted token refresh, and per-account unlinking.
 */
class GoogleAccountManager(
    context: Context,
    private val accountDao: GoogleCloudAccountDao,
    private val cloudMediaDao: CloudMediaDao,
    val tokenVault: GoogleAccountTokenVault = GoogleAccountTokenVault(context)
) {
    private val appContext = context.applicationContext ?: context
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _accounts = MutableStateFlow<List<ConnectedGoogleAccountEntity>>(emptyList())
    val accounts: StateFlow<List<ConnectedGoogleAccountEntity>> = _accounts.asStateFlow()

    private val _activeAccount = MutableStateFlow<ConnectedGoogleAccountEntity?>(null)
    val activeAccount: StateFlow<ConnectedGoogleAccountEntity?> = _activeAccount.asStateFlow()

    private val _customClientId = MutableStateFlow(tokenVault.getCustomOAuthClientId())
    val customClientId: StateFlow<String?> = _customClientId.asStateFlow()

    init {
        reloadAccountsFromDb()
    }

    fun reloadAccountsFromDb() {
        runCatching {
            val all = accountDao.getAllAccounts()
            _accounts.value = all
            val savedActive = tokenVault.getActiveAccountSubId()
            val chosen = all.find { it.subId == savedActive } ?: all.firstOrNull()
            _activeAccount.value = chosen
            tokenVault.setActiveAccountSubId(chosen?.subId)
        }
    }

    fun switchActiveAccount(subId: String) {
        val found = _accounts.value.find { it.subId == subId } ?: return
        _activeAccount.value = found
        tokenVault.setActiveAccountSubId(found.subId)
    }

    fun saveCustomCredentials(clientId: String): Boolean {
        if (!GoogleAccountTokenVault.isValidOAuthClientId(clientId)) return false
        tokenVault.saveCustomOAuthClientId(clientId)
        _customClientId.value = tokenVault.getCustomOAuthClientId()
        return true
    }

    fun clearCustomCredentials() {
        tokenVault.clearCustomCredentials()
        _customClientId.value = null
    }

    fun hasCustomCredentialsConfigured(): Boolean = tokenVault.hasValidCustomClientId()

    fun buildGoogleAccountChooserIntent(): Intent {
        @Suppress("DEPRECATION")
        return AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf("com.google"),
            null,
            null,
            null,
            null
        )
    }

    /**
     * Initiates OAuth 2.0 direct-read scopes (`photoslibrary.readonly.appcreateddata`,
     * `photoslibrary.appendonly`, `photoslibrary.sharing`, optional `drive.readonly`, and on-demand
     * `photospicker.mediaitems.readonly`) for zero-picker Cloud Library loading after sign-in.
     */
    suspend fun beginAuthorizationForEmail(
        activity: Activity,
        email: String?
    ): OAuthLaunchStep = withContext(Dispatchers.IO) {
        try {
            val scopes = buildRequestedScopes(
                includeDriveReadOnly = tokenVault.isDriveSyncEnabled()
            ).map { Scope(it) }
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(scopes)
            if (!email.isNullOrBlank()) {
                builder.setAccount(Account(email.trim(), "com.google"))
            }
            val result = awaitAuthorization(activity, builder.build())
                ?: return@withContext OAuthLaunchStep.Error(
                    "Google Play Services authorization was cancelled or unavailable."
                )

            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    val req = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    return@withContext OAuthLaunchStep.NeedResolution(req)
                }
            }

            val token = result.accessToken
            if (token.isNullOrBlank()) {
                return@withContext OAuthLaunchStep.Error(
                    "No OAuth access token granted. Check Cloud API & OAuth Credentials."
                )
            }

            val profile = completeSignInWithAccessToken(token, fallbackEmail = email)
                ?: return@withContext OAuthLaunchStep.Error("Failed to fetch Google profile info.")
            OAuthLaunchStep.Authorized(profile)
        } catch (t: Throwable) {
            OAuthLaunchStep.Error(mapOAuthErrorMessage(t))
        }
    }

    suspend fun finishAuthorizationFromIntent(
        activity: Activity,
        data: Intent?,
        fallbackEmail: String?
    ): OAuthLaunchStep = withContext(Dispatchers.IO) {
        if (data == null) {
            return@withContext OAuthLaunchStep.Error("Google sign-in was cancelled.")
        }
        try {
            val authResult = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                return@withContext OAuthLaunchStep.Error("Authorization declined or empty token.")
            }
            val profile = completeSignInWithAccessToken(token, fallbackEmail)
                ?: return@withContext OAuthLaunchStep.Error("Unable to load Google profile info.")
            OAuthLaunchStep.Authorized(profile)
        } catch (t: Throwable) {
            OAuthLaunchStep.Error(mapOAuthErrorMessage(t))
        }
    }

    private val refreshLocks = ConcurrentHashMap<String, Mutex>()

    private fun refreshLockFor(subId: String): Mutex =
        refreshLocks.getOrPut(subId) { Mutex() }

    suspend fun getValidAccessToken(
        subId: String,
        activity: Activity? = null,
        forceRefresh: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        refreshLockFor(subId).withLock {
            if (!forceRefresh) {
                tokenVault.getFreshAccessToken(subId)?.let { return@withLock it }
            } else {
                val previousToken = tokenVault.getAccessToken(subId)
                tokenVault.invalidateAccessToken(subId)
                if (!previousToken.isNullOrBlank()) {
                    runCatching { GoogleAuthUtil.clearToken(appContext, previousToken) }
                }
            }

            val account = accountDao.getAccount(subId)
                ?: return@withLock if (forceRefresh) null else tokenVault.getAccessToken(subId)

            val scopes = buildRequestedScopes(includeDriveReadOnly = tokenVault.isDriveSyncEnabled())
            // Strategy 1: Silent Play Services Identity AuthorizationClient (works without Activity once consented)
            val silentRequest = AuthorizationRequest.builder()
                .setRequestedScopes(scopes.map { Scope(it) })
                .setAccount(Account(account.email.trim(), "com.google"))
                .build()
            val silentAuth = runCatching { awaitAuthorization(appContext, silentRequest) }.getOrNull()
            val silentToken = if (silentAuth != null && !silentAuth.hasResolution()) {
                silentAuth.accessToken?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            if (!silentToken.isNullOrBlank()) {
                tokenVault.saveAccessToken(subId, silentToken)
                return@withLock silentToken
            }

            // Strategy 2: GoogleAuthUtil silent token exchange for background playback & workers
            val utilToken = try {
                val googleAccount = Account(account.email.trim(), "com.google")
                val scopeString = "oauth2:${scopes.joinToString(" ")}"
                GoogleAuthUtil.getToken(appContext, googleAccount, scopeString).takeIf { it.isNotBlank() }
            } catch (_: UserRecoverableAuthException) {
                null
            } catch (_: Throwable) {
                null
            }
            if (!utilToken.isNullOrBlank()) {
                tokenVault.saveAccessToken(subId, utilToken)
                return@withLock utilToken
            }

            // Strategy 3: Interactive fallback when an Activity is provided
            if (activity != null) {
                val step = beginAuthorizationForEmail(activity, account.email)
                if (step is OAuthLaunchStep.Authorized) {
                    return@withLock tokenVault.getAccessToken(step.account.subId)
                }
            }

            if (forceRefresh) null else tokenVault.getAccessToken(subId)
        }
    }

    suspend fun clearAndRefreshAccessToken(subId: String): String? =
        getValidAccessToken(subId, activity = null, forceRefresh = true)

    suspend fun removeAccount(subId: String) = withContext(Dispatchers.IO) {
        val oldToken = tokenVault.getAccessToken(subId)
        if (!oldToken.isNullOrBlank()) {
            runCatching {
                val req = Request.Builder()
                    .url("https://oauth2.googleapis.com/revoke?token=$oldToken")
                    .post(okhttp3.RequestBody.create(null, ByteArray(0)))
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
        tokenVault.clearAccountTokens(subId)
        cloudMediaDao.deleteAllAccountData(subId)
        accountDao.deleteAccount(subId)
        val avatarDir = File(appContext.filesDir, "cloud_face_avatars/$subId")
        if (avatarDir.exists()) avatarDir.deleteRecursively()
        reloadAccountsFromDb()
    }

    private suspend fun completeSignInWithAccessToken(
        accessToken: String,
        fallbackEmail: String?
    ): ConnectedGoogleAccountEntity? = withContext(Dispatchers.IO) {
        val userInfo = fetchGoogleUserInfo(accessToken)
        val email = userInfo?.optString("email")?.takeIf { it.isNotBlank() }
            ?: fallbackEmail?.takeIf { it.isNotBlank() }
            ?: return@withContext null
        val subId = userInfo?.optString("sub")?.takeIf { it.isNotBlank() }
            ?: "email_${email.lowercase().hashCode()}"
        val displayName = userInfo?.optString("name")?.takeIf { it.isNotBlank() }
            ?: email.substringBefore('@')
        val avatarUrl = userInfo?.optString("picture")?.takeIf { it.isNotBlank() }

        val entity = ConnectedGoogleAccountEntity(
            subId = subId,
            email = email,
            displayName = displayName,
            avatarUrl = avatarUrl,
            addedAt = accountDao.getAccount(subId)?.addedAt ?: System.currentTimeMillis(),
            lastSyncedAt = System.currentTimeMillis()
        )
        tokenVault.saveAccessToken(subId, accessToken)
        accountDao.upsertAccount(entity)
        tokenVault.setActiveAccountSubId(subId)
        reloadAccountsFromDb()
        entity
    }

    private fun fetchGoogleUserInfo(accessToken: String): JSONObject? {
        return try {
            val req = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v3/userinfo")
                .addHeader("Authorization", "Bearer $accessToken")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                JSONObject(body)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun awaitAuthorization(
        context: Context,
        request: AuthorizationRequest
    ): AuthorizationResult? = suspendCancellableCoroutine { cont ->
        Identity.getAuthorizationClient(context)
            .authorize(request)
            .addOnSuccessListener { res ->
                if (cont.isActive) cont.resume(res)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }

    private fun mapOAuthErrorMessage(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("10:") || msg.contains("DEVELOPER_ERROR", ignoreCase = true) ->
                "OAuth Client ID / SHA-1 mismatch. Verify your Android OAuth Client ID & SHA-1 in Cloud API & OAuth Credentials."
            msg.contains("16:") || msg.contains("CANCELED", ignoreCase = true) ->
                "Sign-in cancelled."
            else -> msg.ifBlank { "Google OAuth authorization failed." }
        }
    }

    companion object {
        const val SCOPE_PHOTOS_LIBRARY_APP_DATA = "https://www.googleapis.com/auth/photoslibrary.readonly.appcreateddata"
        const val SCOPE_PHOTOS_LIBRARY_APPEND = "https://www.googleapis.com/auth/photoslibrary.appendonly"
        const val SCOPE_PHOTOS_LIBRARY_SHARING = "https://www.googleapis.com/auth/photoslibrary.sharing"
        const val SCOPE_DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_PHOTOS_PICKER = "https://www.googleapis.com/auth/photospicker.mediaitems.readonly"

        fun buildRequestedScopes(includeDriveReadOnly: Boolean = true): List<String> = buildList {
            add(SCOPE_PHOTOS_LIBRARY_APP_DATA)
            add(SCOPE_PHOTOS_LIBRARY_APPEND)
            add(SCOPE_PHOTOS_LIBRARY_SHARING)
            if (includeDriveReadOnly) {
                add(SCOPE_DRIVE_READONLY)
                add(SCOPE_DRIVE_FILE)
            }
            add(SCOPE_PHOTOS_PICKER)
            add("openid")
            add("email")
            add("profile")
        }
    }
}
