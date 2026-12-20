package com.example.photo.ui.screens.viewer

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.engine.viewer.DocumentAndSlidesExportEngine
import com.example.photo.engine.viewer.SafFolderNode
import com.example.photo.engine.viewer.SystemFolderBrowser
import com.example.photo.engine.viewer.SystemFolderNode
import com.example.photo.engine.viewer.ViewerExportFormat
import com.example.photo.engine.viewer.ViewerExportResult
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Spacious Frosted Liquid Glass `Export PDF` Sheet (`~84%` viewport height) allowing:
 * 1. Custom PDF filename editing with 1-tap Clear (`✕`) and strict path sanitization
 * 2. Full-system folder + subfolder navigation with interactive breadcrumbs
 * 3. Instant `+ New Folder` creation inside any writable folder or SAF directory
 * 4. Optional `Browse System Picker` (`OpenDocumentTree`) for SD cards / restricted Android 11+ folders
 */
@Composable
fun PdfExportLocationSheet(
    defaultBaseFileName: String,
    prepareBitmap: suspend () -> Bitmap?,
    onExported: (ViewerExportResult) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
    exportFormat: ViewerExportFormat = ViewerExportFormat.PDF,
    prepareCustomBytes: (suspend () -> ByteArray?)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val formatExt = exportFormat.extension
    val formatUpper = formatExt.uppercase()
    val mimeType = when (exportFormat) {
        ViewerExportFormat.PDF -> "application/pdf"
        ViewerExportFormat.PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    }

    val surfaceFill = if (isDark) Color(0xF0101218) else Color(0xF5F7F8FC)
    val cardFill = if (isDark) Color(0xFF171A23) else Color.White
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD5E1)
    val subtlePillFill = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E8F0)
    val accentBlue = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val accentGreen = Color(0xFF22C55E)

    val initialCleanName = remember(defaultBaseFileName, formatExt) {
        SystemFolderBrowser.sanitizeExportBaseName(defaultBaseFileName, formatExt).ifBlank { "Glimpse_Document" }
    }
    var fileNameDraft by remember(defaultBaseFileName) { mutableStateOf(initialCleanName) }

    var currentRelPath by remember { mutableStateOf("Documents/Glimpse_Exports") }
    var activeSafStack by remember { mutableStateOf<List<SafFolderNode>>(emptyList()) }
    var sessionCreatedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var folderNodes by remember { mutableStateOf<List<SystemFolderNode>>(emptyList()) }
    var refreshToken by remember { mutableIntStateOf(0) }

    var showNewFolderInput by remember { mutableStateOf(false) }
    var newFolderDraft by remember { mutableStateOf("") }
    var folderErrorText by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val rootSaf = SystemFolderBrowser.resolveSafRootNode(context, treeUri)
            if (rootSaf != null) {
                activeSafStack = listOf(rootSaf)
                folderErrorText = null
                refreshToken += 1
            } else {
                Toast.makeText(context, "Unable to open selected folder", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val activeSafNode = activeSafStack.lastOrNull()

    LaunchedEffect(currentRelPath, activeSafNode, refreshToken, sessionCreatedPaths) {
        folderNodes = withContext(Dispatchers.IO) {
            if (activeSafNode != null) {
                SystemFolderBrowser.listSafChildFolders(context, activeSafNode).map { child ->
                    SystemFolderNode(
                        name = child.name,
                        relativePath = child.name,
                        subfolderCount = 0,
                        isDirectlyWritable = true,
                        safNode = child
                    )
                }
            } else {
                SystemFolderBrowser.listChildFolders(
                    context = context,
                    currentRelativePath = currentRelPath,
                    sessionCreatedPaths = sessionCreatedPaths
                )
            }
        }
    }

    val sanitizedBase = SystemFolderBrowser.sanitizeExportBaseName(fileNameDraft, formatExt)
    val previewFileName = if (sanitizedBase.isNotBlank()) "$sanitizedBase.$formatExt" else ""
    val currentLocationLabel = remember(activeSafStack, currentRelPath) {
        if (activeSafStack.isNotEmpty()) {
            activeSafStack.joinToString(" > ") { it.name }
        } else {
            currentRelPath.ifBlank { "Internal Storage" }
        }
    }
    val isCurrentTargetWritable = activeSafNode != null ||
        SystemFolderBrowser.isMediaStorePdfWritableRelativePath(currentRelPath) ||
        (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
            android.os.Environment.isExternalStorageManager())

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.84f)
                    .border(1.dp, borderColor, RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                color = surfaceFill,
                shadowElevation = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = null,
                                    tint = Color(0xFFF87171),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Export $formatUpper",
                                    color = colors.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Choose filename & save folder",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        IconButton(
                            enabled = !isExporting,
                            onClick = onDismiss
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.textSecondary
                            )
                        }
                    }

                    // Filename Input Section
                    OutlinedTextField(
                        value = fileNameDraft,
                        onValueChange = { next ->
                            if (next.length <= 120) fileNameDraft = next
                        },
                        singleLine = true,
                        label = { Text("$formatUpper File Name") },
                        placeholder = { Text("Enter document title") },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(subtlePillFill)
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = ".$formatExt",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (fileNameDraft.isNotEmpty()) {
                                    IconButton(
                                        onClick = { fileNameDraft = "" },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear file name",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        },
                        isError = sanitizedBase.isBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentBlue,
                            unfocusedBorderColor = borderColor,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedLabelColor = accentBlue,
                            unfocusedLabelColor = colors.textSecondary,
                            cursorColor = accentBlue
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (sanitizedBase.isBlank()) {
                        Text(
                            text = "Enter a valid PDF file name",
                            color = Color(0xFFF87171),
                            fontSize = 11.sp
                        )
                    }

                    // Quick Jump Folder Chips
                    val quickPaths = listOf(
                        "Glimpse_Exports" to "Documents/Glimpse_Exports",
                        "Documents" to "Documents",
                        "Download" to "Download",
                        "All Folders" to ""
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(quickPaths) { (label, targetPath) ->
                            val isSelected = activeSafStack.isEmpty() && currentRelPath == targetPath
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSelected) accentBlue.copy(alpha = 0.20f) else subtlePillFill)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentBlue else borderColor,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        activeSafStack = emptyList()
                                        currentRelPath = targetPath
                                        folderErrorText = null
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) accentBlue else colors.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Location Header Actions: + New Folder & System Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (activeSafStack.isNotEmpty() || currentRelPath.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(subtlePillFill)
                                        .clickable {
                                            folderErrorText = null
                                            if (activeSafStack.size > 1) {
                                                activeSafStack = activeSafStack.dropLast(1)
                                            } else if (activeSafStack.size == 1) {
                                                activeSafStack = emptyList()
                                            } else {
                                                currentRelPath = SystemFolderBrowser.parentRelativePath(currentRelPath)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Up one folder",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Folders",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(subtlePillFill)
                                    .border(1.dp, borderColor, CircleShape)
                                    .clickable { safTreeLauncher.launch(null) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "System Picker",
                                    color = colors.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accentBlue.copy(alpha = 0.18f))
                                    .border(1.dp, accentBlue.copy(alpha = 0.5f), CircleShape)
                                    .clickable {
                                        folderErrorText = null
                                        newFolderDraft = ""
                                        showNewFolderInput = !showNewFolderInput
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CreateNewFolder,
                                    contentDescription = null,
                                    tint = accentBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "+ New Folder",
                                    color = accentBlue,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Breadcrumb Path Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(cardFill)
                            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeSafStack.isNotEmpty()) {
                            Text(
                                text = "Internal Storage",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp,
                                modifier = Modifier.clickable {
                                    activeSafStack = emptyList()
                                }
                            )
                            activeSafStack.forEachIndexed { idx, safNode ->
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                val isLast = idx == activeSafStack.lastIndex
                                Text(
                                    text = safNode.name,
                                    color = if (isLast) accentBlue else colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.clickable {
                                        activeSafStack = activeSafStack.take(idx + 1)
                                    }
                                )
                            }
                        } else {
                            val crumbs = SystemFolderBrowser.parseBreadcrumbs(currentRelPath)
                            crumbs.forEachIndexed { idx, (label, crumbPath) ->
                                if (idx > 0) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                val isLast = idx == crumbs.lastIndex
                                Text(
                                    text = label,
                                    color = if (isLast) accentBlue else colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.clickable {
                                        currentRelPath = crumbPath
                                        folderErrorText = null
                                    }
                                )
                            }
                        }
                    }

                    // Inline + New Folder Creation Box
                    AnimatedVisibility(visible = showNewFolderInput) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardFill)
                                .border(1.dp, accentBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newFolderDraft,
                                onValueChange = { if (it.length <= 64) newFolderDraft = it },
                                singleLine = true,
                                label = { Text("New Folder Name") },
                                placeholder = { Text("e.g. MCom_Notes") },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accentBlue,
                                    unfocusedBorderColor = borderColor,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showNewFolderInput = false }) {
                                    Text("Cancel", color = colors.textSecondary)
                                }
                                Spacer(Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val creation = withContext(Dispatchers.IO) {
                                                SystemFolderBrowser.createSubfolder(
                                                    context = context,
                                                    parentRelativePath = currentRelPath,
                                                    parentSafNode = activeSafNode,
                                                    rawFolderName = newFolderDraft
                                                )
                                            }
                                            if (creation.success && creation.createdNode != null) {
                                                val created = creation.createdNode
                                                if (activeSafNode != null && created.safNode != null) {
                                                    activeSafStack = activeSafStack + created.safNode
                                                } else {
                                                    sessionCreatedPaths = sessionCreatedPaths + created.relativePath
                                                    currentRelPath = created.relativePath
                                                }
                                                showNewFolderInput = false
                                                newFolderDraft = ""
                                                folderErrorText = null
                                                refreshToken += 1
                                            } else {
                                                folderErrorText = creation.errorMessage ?: "Unable to create folder"
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentBlue,
                                        contentColor = Color.Black
                                    )
                                ) {
                                    Text("Create Folder", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    folderErrorText?.let { err ->
                        Text(
                            text = err,
                            color = Color(0xFFFBBF24),
                            fontSize = 11.5.sp
                        )
                    }

                    // Folder List
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardFill)
                            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        if (folderNodes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (isCurrentTargetWritable) {
                                            "No subfolders inside this directory.\nTap '+ New Folder' or 'Export PDF Here'."
                                        } else {
                                            "Android Scoped Storage restricts direct PDF writes here.\nNavigate to Documents / Download or tap 'System Picker'."
                                        },
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(folderNodes, key = { it.safNode?.documentId ?: it.relativePath }) { node ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(subtlePillFill.copy(alpha = 0.55f))
                                            .clickable {
                                                folderErrorText = null
                                                val childSaf = node.safNode
                                                if (activeSafNode != null && childSaf != null) {
                                                    activeSafStack = activeSafStack + childSaf
                                                } else {
                                                    currentRelPath = node.relativePath
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = if (node.isDirectlyWritable) accentBlue else colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = node.name,
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when {
                                                    !node.isDirectlyWritable -> "Browse • use System Picker for direct save"
                                                    node.subfolderCount > 0 -> "${node.subfolderCount} subfolders"
                                                    else -> "Ready to save PDFs"
                                                },
                                                color = colors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = "Open folder",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active Save Destination Summary + CTA Row
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(subtlePillFill)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (previewFileName.isNotBlank()) {
                                "Save to: $currentLocationLabel/$previewFileName"
                            } else {
                                "Save to: $currentLocationLabel"
                            },
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !isExporting,
                            onClick = onDismiss
                        ) {
                            Text("Cancel", color = colors.textSecondary)
                        }
                        Button(
                            enabled = sanitizedBase.isNotBlank() && !isExporting,
                            onClick = {
                                if (!isCurrentTargetWritable) {
                                    folderErrorText = "Android requires Documents, Download, or System Picker to save PDFs outside media folders."
                                    return@Button
                                }
                                isExporting = true
                                folderErrorText = null
                                scope.launch {
                                    val customBytes = prepareCustomBytes?.invoke()
                                    val result = if (customBytes != null) {
                                        withContext(Dispatchers.IO) {
                                            SystemFolderBrowser.writeExportBytesToDestination(
                                                context = context,
                                                relativePath = currentRelPath,
                                                safTargetNode = activeSafNode,
                                                fileName = previewFileName,
                                                extension = formatExt,
                                                mimeType = mimeType,
                                                bytes = customBytes
                                            )
                                        }
                                    } else {
                                        val bitmap = prepareBitmap()
                                        if (bitmap == null) {
                                            isExporting = false
                                            onError("Unable to prepare document bitmap")
                                            return@launch
                                        }
                                        withContext(Dispatchers.IO) {
                                            val bytes = when (exportFormat) {
                                                ViewerExportFormat.PDF -> DocumentAndSlidesExportEngine.buildA4PdfBytes(bitmap)
                                                ViewerExportFormat.PPTX -> DocumentAndSlidesExportEngine.buildMinimalPptxBytes(bitmap, sanitizedBase)
                                            }
                                            SystemFolderBrowser.writeExportBytesToDestination(
                                                context = context,
                                                relativePath = currentRelPath,
                                                safTargetNode = activeSafNode,
                                                fileName = previewFileName,
                                                extension = formatExt,
                                                mimeType = mimeType,
                                                bytes = bytes
                                            )
                                        }
                                    }
                                    isExporting = false
                                    if (result != null) {
                                        onExported(result)
                                    } else {
                                        folderErrorText = "Save failed here. Try Documents/Glimpse_Exports or System Picker."
                                        onError("$formatUpper export failed for selected location")
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentGreen,
                                contentColor = Color.Black
                            )
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Exporting...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Save $formatUpper Here", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
