package com.example.photo.ui.screens.cloud

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors

internal data class B2GuideStep(
    val number: Int,
    val title: String,
    val summary: String,
    val details: List<String>,
    val caution: String? = null,
    val exampleValue: String? = null
)

internal object B2SetupGuideCatalog {
    const val BACKBLAZE_CONSOLE_URL = "https://secure.backblazeb2.com/user_signin.htm"

    val steps: List<B2GuideStep> = listOf(
        B2GuideStep(
            number = 1,
            title = "Create a Free Backblaze B2 Account",
            summary = "10 GB free private storage with zero credit card required.",
            details = listOf(
                "Sign up or sign in at backblaze.com/b2.",
                "Open B2 Cloud Storage in your Backblaze dashboard."
            )
        ),
        B2GuideStep(
            number = 2,
            title = "Create a Private Bucket (Exact Case Matters!)",
            summary = "Copy the bucket name character-for-character into Glimpse.",
            details = listOf(
                "In Buckets -> Create a Bucket, choose a globally unique lowercase name.",
                "Set Files in Bucket Are to Private so only your Application Key can access photos."
            ),
            caution = "Bucket names are 100% case-sensitive: 'glimpse-vault' != 'Glimpse-Vault'. Copying the wrong letter case causes a 403/404 error.",
            exampleValue = "my-glimpse-vault"
        ),
        B2GuideStep(
            number = 3,
            title = "Copy Your Bucket's S3 Endpoint",
            summary = "Match the exact region host shown on your Bucket card.",
            details = listOf(
                "Look at the Endpoint field on your newly created bucket in the Backblaze dashboard.",
                "Paste only the hostname without https:// or trailing slashes (Glimpse strips prefixes automatically too)."
            ),
            caution = "A mismatched region cluster (e.g., us-west-004 vs eu-central-003) causes S3 signature errors.",
            exampleValue = "s3.us-west-004.backblazeb2.com"
        ),
        B2GuideStep(
            number = 4,
            title = "Generate an Application Key (Read and Write)",
            summary = "Use App Keys -> Add a New Application Key for your bucket.",
            details = listOf(
                "Go to Account -> Application Keys -> Add a New Application Key.",
                "Restrict Allow access to Bucket(s) to your private vault bucket (recommended).",
                "Set Type of Access to Read and Write (Read-only or Write-only will fail!).",
                "Leave File Name Prefix blank unless you intentionally want subfolder restriction."
            ),
            caution = "Wait ~30–60 seconds after creating a brand-new key if you immediately test and see 403 Unauthorized."
        ),
        B2GuideStep(
            number = 5,
            title = "Copy keyID & applicationKey Immediately",
            summary = "Backblaze only shows the secret applicationKey once at creation time.",
            details = listOf(
                "Paste keyID (short alphanumeric ID like 004a1b2c3d4e5f0000000002) into Application Key ID.",
                "Paste applicationKey (longer secret token like K004...) into Application Key (Secret)."
            ),
            caution = "Never swap keyID and applicationKey — swapping them returns an immediate 403 Forbidden.",
            exampleValue = "keyID: 004... | applicationKey: K004..."
        ),
        B2GuideStep(
            number = 6,
            title = "Test & Optional Client-Side Encryption",
            summary = "Optionally enable local XChaCha20-Poly1305 zero-knowledge encryption.",
            details = listOf(
                "Toggle Client-Side Vault Encryption ON if you want photos encrypted on-device before leaving your phone.",
                "Tap Test & Connect Bucket to verify read/write access and save the vault."
            ),
            caution = "Save your encryption passphrase safely in your password manager — lost passphrases cannot be recovered by Glimpse or Backblaze."
        )
    )

    /**
     * Maps common Backblaze S3 / HTTP connection failure messages to the most relevant step number (1..6).
     */
    fun resolveHighlightStep(errorMessage: String?): Int {
        if (errorMessage.isNullOrBlank()) return 2
        val lower = errorMessage.lowercase()
        return when {
            "endpoint" in lower || "host" in lower || "unknownhost" in lower || "region" in lower -> 3
            "bucket" in lower || "nosuchbucket" in lower || "404" in lower || "case" in lower -> 2
            "keyid" in lower || "application key" in lower || "signature" in lower || "swap" in lower -> 5
            "403" in lower || "forbidden" in lower || "accessdenied" in lower || "permission" in lower -> 4
            "passphrase" in lower || "encrypt" in lower -> 6
            else -> 4
        }
    }
}

/**
 * Interactive 6-step Backblaze B2 setup guide bottom sheet matching Glimpse's Frosted Liquid Glass palette.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun B2SetupGuideSheet(
    initialHighlightStep: Int = 1,
    diagnosticMessage: String? = null,
    onBackToForm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetContainer = if (colors.isDark) Color(0xFF0A0B0E) else Color(0xFFF6F7FA)
    val cardBg = if (colors.isDark) Color(0xFF14161B) else Color.White
    val highlightBg = Color(0xFF0EA5E9).copy(alpha = if (colors.isDark) 0.14f else 0.09f)
    val scrollState = rememberScrollState()

    var expandedStep by rememberSaveable(initialHighlightStep) {
        mutableIntStateOf(initialHighlightStep.coerceIn(1, 6))
    }

    LaunchedEffect(initialHighlightStep) {
        if (initialHighlightStep > 2) {
            scrollState.animateScrollTo(((initialHighlightStep - 1) * 160).coerceAtLeast(0))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Backblaze B2 Setup Guide",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "6 quick steps • Free 10 GB private cloud vault",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            if (!diagnosticMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Likely Fix Highlighted (Step $expandedStep)",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = diagnosticMessage,
                                fontSize = 11.5.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(B2SetupGuideCatalog.BACKBLAZE_CONSOLE_URL))
                    runCatching { context.startActivity(intent) }
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = Color(0xFF0EA5E9),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Open Backblaze Console",
                    color = Color(0xFF0EA5E9),
                    fontWeight = FontWeight.SemiBold
                )
            }

            B2SetupGuideCatalog.steps.forEach { step ->
                val isExpanded = expandedStep == step.number
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isExpanded) highlightBg else cardBg,
                    border = BorderStroke(
                        width = if (isExpanded) 1.25.dp else 1.dp,
                        color = if (isExpanded) Color(0xFF0EA5E9).copy(alpha = 0.65f) else colors.borderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { expandedStep = if (isExpanded) 0 else step.number }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isExpanded) Color(0xFF0EA5E9)
                                        else Color(0xFF0EA5E9).copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = step.number.toString(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isExpanded) Color.White else Color(0xFF0EA5E9)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = step.summary,
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.textSecondary
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                step.details.forEach { bullet ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(14.dp)
                                        )
                                        Text(
                                            text = bullet,
                                            fontSize = 12.sp,
                                            color = colors.textPrimary,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }

                                if (!step.exampleValue.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (colors.isDark) Color(0xFF0A0B0E) else Color(0xFFEDF2F7)
                                            )
                                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Example: ${step.exampleValue}",
                                            fontSize = 11.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFF38BDF8)
                                        )
                                    }
                                }

                                if (!step.caution.isNullOrBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.12f))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = step.caution,
                                            fontSize = 11.5.sp,
                                            color = colors.textPrimary,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF10B981).copy(alpha = 0.10f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "All keys stay stored exclusively on your device in EncryptedSharedPreferences.",
                    fontSize = 11.5.sp,
                    color = colors.textSecondary
                )
            }

            Button(
                onClick = onBackToForm,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0EA5E9),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Back to Credentials Form", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
