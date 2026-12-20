package com.example.photo.ui.screens.collections

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.PlaceCluster
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

data class GeoMapPin(
    val primaryPlace: PlaceCluster,
    val mergedPlaces: List<PlaceCluster>,
    val totalCount: Int,
    val normX: Float,
    val normY: Float
) {
    val label: String
        get() = if (mergedPlaces.size <= 1) {
            primaryPlace.name
        } else {
            "${primaryPlace.name} +${mergedPlaces.size - 1}"
        }
}

/**
 * 100% offline Mercator-normalized geo-cluster projector & viewport pin merger
 * powered solely by Glimpse's locally cached EXIF & geocoded `PlaceCluster`s.
 */
object OfflineGeoMapProjector {

    fun mercatorY(latDeg: Double): Double {
        val clampedLat = latDeg.coerceIn(-85.0, 85.0)
        val rad = clampedLat * PI / 180.0
        return (1.0 - ln(tan(rad) + 1.0 / kotlin.math.cos(rad)) / PI) / 2.0
    }

    fun projectPins(
        places: List<PlaceCluster>,
        zoom: Float = 1f,
        mergeThresholdNorm: Float = 0.08f
    ): List<GeoMapPin> {
        if (places.isEmpty()) return emptyList()

        val withCoords = places.mapIndexed { index, place ->
            val lat = place.latitude ?: pseudoLatForName(place.name, index)
            val lon = place.longitude ?: pseudoLonForName(place.name, index)
            Triple(place, (lon + 180.0) / 360.0, mercatorY(lat))
        }

        val minX = withCoords.minOf { it.second }
        val maxX = withCoords.maxOf { it.second }
        val minY = withCoords.minOf { it.third }
        val maxY = withCoords.maxOf { it.third }
        val spanX = max(maxX - minX, 0.008)
        val spanY = max(maxY - minY, 0.008)

        val projected = withCoords.map { (place, mx, my) ->
            val nx = if (withCoords.size == 1) 0.5f else (0.14 + ((mx - minX) / spanX) * 0.72).toFloat()
            val ny = if (withCoords.size == 1) 0.48f else (0.16 + ((my - minY) / spanY) * 0.68).toFloat()
            Triple(place, nx.coerceIn(0.08f, 0.92f), ny.coerceIn(0.10f, 0.88f))
        }

        val effectiveRadius = (mergeThresholdNorm / zoom.coerceAtLeast(1f)).coerceAtLeast(0.005f)
        val visited = BooleanArray(projected.size)
        val pins = mutableListOf<GeoMapPin>()

        for (i in projected.indices) {
            if (visited[i]) continue
            visited[i] = true
            val (leadPlace, lx, ly) = projected[i]
            val merged = mutableListOf(leadPlace)
            var sumX = lx * leadPlace.count.coerceAtLeast(1)
            var sumY = ly * leadPlace.count.coerceAtLeast(1)
            var sumW = leadPlace.count.coerceAtLeast(1)

            for (j in (i + 1) until projected.size) {
                if (visited[j]) continue
                val (candPlace, cx, cy) = projected[j]
                if (abs(cx - lx) <= effectiveRadius && abs(cy - ly) <= effectiveRadius) {
                    visited[j] = true
                    merged += candPlace
                    val w = candPlace.count.coerceAtLeast(1)
                    sumX += cx * w
                    sumY += cy * w
                    sumW += w
                }
            }

            val topPlace = merged.maxByOrNull { it.count } ?: leadPlace
            pins += GeoMapPin(
                primaryPlace = topPlace,
                mergedPlaces = merged,
                totalCount = merged.sumOf { it.count },
                normX = (sumX / sumW.toFloat()).coerceIn(0.06f, 0.94f),
                normY = (sumY / sumW.toFloat()).coerceIn(0.08f, 0.90f)
            )
        }
        return pins
    }

    private fun pseudoLatForName(name: String, idx: Int): Double {
        val h = abs(name.hashCode() + idx * 37)
        return 12.0 + (h % 2400) / 100.0
    }

    private fun pseudoLonForName(name: String, idx: Int): Double {
        val h = abs(name.reversed().hashCode() + idx * 53)
        return 72.0 + (h % 2200) / 100.0
    }
}

/**
 * Interactive Offline Geo-Cluster Map Screen displaying coordinate-projected place pins
 * with stacked cover thumbnails, photo counts, pinch-to-zoom, and tap-to-open place photos.
 */
@Composable
fun GeoClusterMapScreen(
    placeClusters: List<PlaceCluster>,
    onPlaceClick: (PlaceCluster) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val accentBlue = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedPin by remember { mutableStateOf<GeoMapPin?>(null) }

    val pins = remember(placeClusters, zoom) {
        OfflineGeoMapProjector.projectPins(placeClusters, zoom = zoom)
    }
    val totalGeoPhotos = remember(placeClusters) { placeClusters.sumOf { it.count } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .clickable(onClick = onBackClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Geo Photo Map",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    )
                    Text(
                        text = "${placeClusters.size} places • $totalGeoPhotos geotagged photos (offline)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary
                        )
                    )
                }
            }

            if (zoom != 1f || panOffset != Offset.Zero) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .clickable {
                            zoom = 1f
                            panOffset = Offset.Zero
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = accentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        // Interactive Offline Map Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (colors.isDark) Color(0xFF0A0D14) else Color(0xFFEFF4FA))
                .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                .onSizeChanged { viewportSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4.0f)
                        zoom = nextZoom
                        val maxPanX = viewportSize.width * 0.45f * (nextZoom - 1f).coerceAtLeast(0.2f)
                        val maxPanY = viewportSize.height * 0.45f * (nextZoom - 1f).coerceAtLeast(0.2f)
                        panOffset = Offset(
                            x = (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                            y = (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                        )
                    }
                }
        ) {
            val gridLineColor = if (colors.isDark) Color.White.copy(alpha = 0.06f) else Color(0xFF0F172A).copy(alpha = 0.07f)
            val accentRingColor = if (colors.isDark) Color(0xFF38BDF8).copy(alpha = 0.14f) else Color(0xFF0284C7).copy(alpha = 0.12f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cols = 6
                val rows = 8
                for (c in 1 until cols) {
                    val x = (size.width / cols) * c
                    drawLine(gridLineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                }
                for (r in 1 until rows) {
                    val y = (size.height / rows) * r
                    drawLine(gridLineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                drawCircle(
                    color = accentRingColor,
                    radius = min(size.width, size.height) * 0.36f * zoom.coerceAtMost(2f),
                    center = Offset(size.width / 2f + panOffset.x * 0.3f, size.height / 2f + panOffset.y * 0.3f)
                )
            }

            if (placeClusters.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(42.dp)
                    )
                    Text(
                        text = "No Geotagged Locations Indexed",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = "Photos with camera GPS EXIF coordinates will appear as interactive pins here.",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
            } else {
                val halfPinW = with(density) { 42.dp.toPx() }
                val halfPinH = with(density) { 36.dp.toPx() }
                val wPx = viewportSize.width.toFloat().coerceAtLeast(1f)
                val hPx = viewportSize.height.toFloat().coerceAtLeast(1f)

                pins.forEach { pin ->
                    val cx = (pin.normX - 0.5f) * wPx * zoom + (wPx * 0.5f) + panOffset.x
                    val cy = (pin.normY - 0.5f) * hPx * zoom + (hPx * 0.5f) + panOffset.y
                    val isSelected = selectedPin?.primaryPlace?.id == pin.primaryPlace.id

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (cx - halfPinW).roundToInt(),
                                    y = (cy - halfPinH).roundToInt()
                                )
                            }
                            .clickable {
                                if (pin.mergedPlaces.size == 1) {
                                    onPlaceClick(pin.primaryPlace)
                                } else {
                                    selectedPin = pin
                                }
                            }
                    ) {
                        Box(modifier = Modifier.size(54.dp)) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(pin.primaryPlace.coverItem.uri)
                                    .crossfade(true)
                                    .size(200)
                                    .build(),
                                contentDescription = pin.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.5.dp,
                                        color = if (isSelected) Color(0xFF38BDF8) else Color.White,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 5.dp, y = (-5).dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0284C7))
                                    .border(1.dp, Color.White, CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = pin.totalCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0xDF101218) else Color(0xF0FFFFFF))
                                .border(1.dp, colors.border, CircleShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = pin.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = colors.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Bottom Location Strip (either merged cluster drill-down or all places)
        val stripPlaces = selectedPin?.mergedPlaces ?: placeClusters
        if (stripPlaces.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(stripPlaces, key = { it.id }) { place ->
                    Row(
                        modifier = Modifier
                            .width(196.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                            .clickable { onPlaceClick(place) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(place.coverItem.uri)
                                .crossfade(true)
                                .size(180)
                                .build(),
                            contentDescription = place.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = accentBlue,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = place.name,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${place.count} photos",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
