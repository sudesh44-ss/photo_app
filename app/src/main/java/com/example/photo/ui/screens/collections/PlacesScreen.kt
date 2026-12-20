package com.example.photo.ui.screens.collections

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.PlaceCluster
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.PermissionManager

/**
 * Dedicated Frosted Liquid Glass `Places` Screen (`102208.jpg` Fix):
 * - Requests `ACCESS_MEDIA_LOCATION` if missing so Android stops redacting EXIF GPS coordinates.
 * - Shows a clear loading indicator while scanning coordinates.
 * - Renders 2-column Frosted Liquid Glass Place Bento cards (or offline coordinate clusters).
 * - Renders an explicit informative empty state whenever zero geotagged photos exist — never a blank black screen.
 */
@Composable
fun PlacesScreen(
    places: List<PlaceCluster>,
    isIndexing: Boolean,
    onPlaceClick: (PlaceCluster) -> Unit,
    onOpenMapView: () -> Unit,
    onRescanLocations: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val bgColor = if (colors.isAmoled) Color.Black else colors.background
    val cardFill = if (isDark) Color(0xFF14161B) else Color.White

    var hasLocationPermission by remember {
        mutableStateOf(PermissionManager.hasMediaLocationAccess(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPermission = granted || PermissionManager.hasMediaLocationAccess(context)
        if (hasLocationPermission) {
            onRescanLocations()
        }
    }

    LaunchedEffect(Unit) {
        hasLocationPermission = PermissionManager.hasMediaLocationAccess(context)
        if (hasLocationPermission && places.isEmpty()) {
            onRescanLocations()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        GlassTopBar(
            title = "Places",
            onBackClick = onBackClick,
            actions = {
                if (places.isNotEmpty()) {
                    IconButton(onClick = onOpenMapView) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = "Open Map View",
                            tint = colors.textPrimary
                        )
                    }
                }
                IconButton(onClick = onRescanLocations, enabled = !isIndexing) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Rescan Locations",
                        tint = colors.textPrimary
                    )
                }
            }
        )
        Text(
            text = when {
                !hasLocationPermission -> "Media location permission needed"
                isIndexing && places.isEmpty() -> "Scanning GPS tags..."
                else -> "${places.size} location${if (places.size == 1) "" else "s"}"
            },
            fontSize = 12.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 2.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = 110.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            if (!hasLocationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                item(span = { GridItemSpan(2) }, key = "places_permission_banner") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardFill,
                        border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3B82F6).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = Color(0xFF60A5FA),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "Location Permission Needed",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Android hides GPS coordinates inside photo EXIF headers until Media Location access is granted.",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Grant Location Access", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (isIndexing && places.isEmpty()) {
                item(span = { GridItemSpan(2) }, key = "places_loading") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardFill,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = colors.textPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Scanning EXIF GPS coordinates...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            if (places.isNotEmpty()) {
                items(places, key = { it.id }) { place ->
                    PlaceClusterCard(
                        place = place,
                        onClick = { onPlaceClick(place) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else if (hasLocationPermission && !isIndexing) {
                item(span = { GridItemSpan(2) }, key = "places_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cardFill,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardFill),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOff,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = "No Location-Tagged Photos Found",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Photos captured with Camera Location Tags off, or images shared with EXIF GPS stripped (e.g. WhatsApp/downloads), contain no coordinates.",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onRescanLocations,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Rescan Photos", fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}
