package com.tarif.pathmeter.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.tarif.pathmeter.core.maps.OfflineMapStyleBuilder
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource

/**
 * Offline-first MapLibre Native Android map viewport.
 * Renders local MBTiles/PMTiles packs completely offline and overlays live GPS tracks
 * using GeoJSON sources. Zero network requests; fully decoupled from LocationManager.
 */
@Composable
fun OfflineStreetMapView(
    track: LiveTrackSnapshot,
    activePack: OfflineMapRegionPack?,
    modeAccent: Color,
    onOpenOfflineMaps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors

    var initError by remember { mutableStateOf<String?>(null) }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var followUser by remember { mutableStateOf(true) }
    var initialCameraApplied by remember { mutableStateOf(false) }

    val mapView = remember {
        runCatching {
            MapLibre.getInstance(context.applicationContext)
            MapView(context).apply {
                onCreate(null)
            }
        }.onFailure { err ->
            initError = err.message ?: "MapLibre native renderer unavailable"
        }.getOrNull()
    }

    if (mapView == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.surface)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = stringResource(R.string.maplibre_unavailable_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = initError ?: stringResource(R.string.maplibre_unavailable_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            loadedStyle = null
            mapLibreMap = null
            runCatching { mapView.onDestroy() }
        }
    }

    val routeColorInt = modeAccent.toArgb()
    val startColorInt = tokens.good.toArgb()
    val endColorInt = tokens.danger.toArgb()
    val puckCoreInt = colors.primary.toArgb()

    // Reload offline style whenever the selected map pack changes.
    val styleJson = remember(activePack?.id, activePack?.filePath, activePack?.format) {
        OfflineMapStyleBuilder.buildOfflineStyleJson(activePack)
    }

    LaunchedEffect(mapLibreMap, styleJson, routeColorInt) {
        val map = mapLibreMap ?: return@LaunchedEffect
        loadedStyle = null
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            installOverlayLayers(
                style = style,
                routeColorInt = routeColorInt,
                startColorInt = startColorInt,
                endColorInt = endColorInt,
                puckCoreInt = puckCoreInt,
            )
            loadedStyle = style
            syncOverlayGeoJson(style, track)
            if (!initialCameraApplied) {
                moveInitialCamera(map, track, activePack)
                initialCameraApplied = true
            }
        }
    }

    // Update live route polyline & puck whenever track points or GPS position change.
    LaunchedEffect(loadedStyle, track) {
        val style = loadedStyle ?: return@LaunchedEffect
        syncOverlayGeoJson(style, track)
        val map = mapLibreMap ?: return@LaunchedEffect
        if (followUser && GeoMath.isValidCoordinate(track.currentLatitude, track.currentLongitude)) {
            val target = LatLng(track.currentLatitude!!, track.currentLongitude!!)
            val targetZoom = map.cameraPosition.zoom.coerceAtLeast(15.0)
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(target)
                        .zoom(targetZoom)
                        .build(),
                ),
                350,
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        map.uiSettings.apply {
                            isAttributionEnabled = false
                            isLogoEnabled = false
                            isCompassEnabled = true
                            isRotateGesturesEnabled = true
                            isTiltGesturesEnabled = false
                        }
                        map.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                followUser = false
                            }
                        }
                        mapLibreMap = map
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("maplibre_map_view"),
        )

        // Top-left active pack status chip or import prompt
        Surface(
            onClick = onOpenOfflineMaps,
            shape = RoundedCornerShape(999.dp),
            color = colors.surfaceContainerHigh.copy(alpha = 0.9f),
            border = BorderStroke(
                width = 1.dp,
                color = if (activePack != null) tokens.good.copy(alpha = 0.45f) else colors.primary.copy(alpha = 0.45f),
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .testTag("street_map_pack_chip"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (activePack != null) tokens.good else colors.primary),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = if (activePack != null) tokens.good else colors.primary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = activePack?.name ?: stringResource(R.string.street_map_no_pack_chip),
                    style = TelemetryTextStyles.MicroLabel,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Right-side tactile map controls (all 48.dp minimum touch targets)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapControlButton(
                onClick = {
                    val map = mapLibreMap ?: return@MapControlButton
                    map.animateCamera(CameraUpdateFactory.zoomIn(), 200)
                },
                contentDescription = stringResource(R.string.cd_zoom_in),
                testTag = "map_zoom_in_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
            MapControlButton(
                onClick = {
                    val map = mapLibreMap ?: return@MapControlButton
                    map.animateCamera(CameraUpdateFactory.zoomOut(), 200)
                },
                contentDescription = stringResource(R.string.cd_zoom_out),
                testTag = "map_zoom_out_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
            MapControlButton(
                onClick = {
                    val map = mapLibreMap ?: return@MapControlButton
                    if (GeoMath.isValidCoordinate(track.currentLatitude, track.currentLongitude)) {
                        followUser = true
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(track.currentLatitude!!, track.currentLongitude!!))
                                    .zoom(map.cameraPosition.zoom.coerceAtLeast(15.5))
                                    .build(),
                            ),
                            350,
                        )
                    } else if (activePack != null) {
                        fitPackBounds(map, activePack)
                    }
                },
                contentDescription = stringResource(R.string.cd_recenter_map),
                borderColor = if (followUser) colors.primary.copy(alpha = 0.7f) else tokens.glassBorder,
                testTag = "map_recenter_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    tint = if (followUser) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (activePack != null && activePack.hasValidBounds) {
                MapControlButton(
                    onClick = {
                        val map = mapLibreMap ?: return@MapControlButton
                        followUser = false
                        fitPackBounds(map, activePack)
                    },
                    contentDescription = stringResource(R.string.cd_fit_map_pack),
                    testTag = "map_fit_pack_button",
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Bottom-left OpenStreetMap attribution + offline indicator
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.background.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, tokens.hairline),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            Text(
                text = activePack?.attribution?.takeIf { it.isNotBlank() }?.let { "$it · Offline" }
                    ?: stringResource(R.string.maplibre_attribution_badge),
                style = TelemetryTextStyles.MicroLabel,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MapControlButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    borderColor: Color = PathMeterThemeTokens.colors.glassBorder,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, borderColor),
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

private fun installOverlayLayers(
    style: Style,
    routeColorInt: Int,
    startColorInt: Int,
    endColorInt: Int,
    puckCoreInt: Int,
) {
    if (style.getSource(OfflineMapStyleBuilder.SOURCE_ROUTE_LINE) == null) {
        style.addSource(GeoJsonSource(OfflineMapStyleBuilder.SOURCE_ROUTE_LINE))
    }
    if (style.getSource(OfflineMapStyleBuilder.SOURCE_MARKERS) == null) {
        style.addSource(GeoJsonSource(OfflineMapStyleBuilder.SOURCE_MARKERS))
    }
    if (style.getSource(OfflineMapStyleBuilder.SOURCE_LIVE_PUCK) == null) {
        style.addSource(GeoJsonSource(OfflineMapStyleBuilder.SOURCE_LIVE_PUCK))
    }

    if (style.getLayer("pm-route-halo-layer") == null) {
        style.addLayer(
            LineLayer("pm-route-halo-layer", OfflineMapStyleBuilder.SOURCE_ROUTE_LINE).withProperties(
                PropertyFactory.lineColor(routeColorInt),
                PropertyFactory.lineWidth(9f),
                PropertyFactory.lineOpacity(0.28f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("pm-route-line-layer") == null) {
        style.addLayer(
            LineLayer("pm-route-line-layer", OfflineMapStyleBuilder.SOURCE_ROUTE_LINE).withProperties(
                PropertyFactory.lineColor(routeColorInt),
                PropertyFactory.lineWidth(4f),
                PropertyFactory.lineOpacity(0.95f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("pm-marker-start-layer") == null) {
        style.addLayer(
            CircleLayer("pm-marker-start-layer", OfflineMapStyleBuilder.SOURCE_MARKERS)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("start")))
                .withProperties(
                    PropertyFactory.circleRadius(6.5f),
                    PropertyFactory.circleColor(startColorInt),
                    PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                    PropertyFactory.circleStrokeWidth(2f),
                ),
        )
    }
    if (style.getLayer("pm-marker-end-layer") == null) {
        style.addLayer(
            CircleLayer("pm-marker-end-layer", OfflineMapStyleBuilder.SOURCE_MARKERS)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("end")))
                .withProperties(
                    PropertyFactory.circleRadius(6.5f),
                    PropertyFactory.circleColor(endColorInt),
                    PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                    PropertyFactory.circleStrokeWidth(2f),
                ),
        )
    }
    if (style.getLayer("pm-live-puck-halo") == null) {
        style.addLayer(
            CircleLayer("pm-live-puck-halo", OfflineMapStyleBuilder.SOURCE_LIVE_PUCK).withProperties(
                PropertyFactory.circleRadius(14f),
                PropertyFactory.circleColor(puckCoreInt),
                PropertyFactory.circleOpacity(0.24f),
            ),
        )
    }
    if (style.getLayer("pm-live-puck-dot") == null) {
        style.addLayer(
            CircleLayer("pm-live-puck-dot", OfflineMapStyleBuilder.SOURCE_LIVE_PUCK).withProperties(
                PropertyFactory.circleRadius(6.5f),
                PropertyFactory.circleColor(puckCoreInt),
                PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                PropertyFactory.circleStrokeWidth(2.2f),
            ),
        )
    }
}

private fun syncOverlayGeoJson(
    style: Style,
    track: LiveTrackSnapshot,
) {
    style.getSourceAs<GeoJsonSource>(OfflineMapStyleBuilder.SOURCE_ROUTE_LINE)
        ?.setGeoJson(OfflineMapStyleBuilder.buildRouteGeoJson(track.points))
    style.getSourceAs<GeoJsonSource>(OfflineMapStyleBuilder.SOURCE_MARKERS)
        ?.setGeoJson(
            OfflineMapStyleBuilder.buildEndpointsGeoJson(
                points = track.points,
                isCompleted = track.hasCompletedSession,
            ),
        )
    style.getSourceAs<GeoJsonSource>(OfflineMapStyleBuilder.SOURCE_LIVE_PUCK)
        ?.setGeoJson(
            OfflineMapStyleBuilder.buildLivePuckGeoJson(
                latitude = track.currentLatitude,
                longitude = track.currentLongitude,
            ),
        )
}

private fun moveInitialCamera(
    map: MapLibreMap,
    track: LiveTrackSnapshot,
    pack: OfflineMapRegionPack?,
) {
    when {
        GeoMath.isValidCoordinate(track.currentLatitude, track.currentLongitude) -> {
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(track.currentLatitude!!, track.currentLongitude!!))
                        .zoom(15.0)
                        .build(),
                ),
            )
        }
        pack != null && pack.hasValidBounds -> fitPackBounds(map, pack, animate = false)
        else -> {
            // Neutral global view until first GPS fix or imported map pack bounds exist.
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(23.8103, 90.4125))
                        .zoom(6.0)
                        .build(),
                ),
            )
        }
    }
}

private fun fitPackBounds(
    map: MapLibreMap,
    pack: OfflineMapRegionPack,
    animate: Boolean = true,
) {
    val spanLat = pack.maxLat - pack.minLat
    val spanLon = pack.maxLon - pack.minLon
    if (spanLat >= 120.0 || spanLon >= 240.0) {
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(LatLng(pack.centerLat, pack.centerLon))
                .zoom(pack.minZoom.toDouble().coerceAtLeast(2.0))
                .build(),
        )
        if (animate) map.animateCamera(update, 350) else map.moveCamera(update)
        return
    }
    val bounds = LatLngBounds.Builder()
        .include(LatLng(pack.minLat, pack.minLon))
        .include(LatLng(pack.maxLat, pack.maxLon))
        .build()
    val update = CameraUpdateFactory.newLatLngBounds(bounds, 64)
    if (animate) map.animateCamera(update, 350) else map.moveCamera(update)
}
