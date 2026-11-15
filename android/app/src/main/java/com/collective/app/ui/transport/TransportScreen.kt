package com.collective.app.ui.transport

import com.collective.app.ui.components.EmptyState
import com.collective.app.ui.components.SkeletonList
import com.collective.app.ui.components.localizedError
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.TripOrigin
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.collective.app.ui.navigation.WIDE_WINDOW_DP
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.PopupProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.LatLng
import com.collective.app.data.model.LocationSuggestion
import com.collective.app.data.model.RoadRoute
import com.collective.app.data.model.Ride
import com.collective.app.ui.components.CollectiveFilterChip
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.LocationSuggestionItem
import com.collective.app.ui.components.RideCard
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

/**
 * Transport, laid out like Uber: the map fills the screen, the Where from /
 * Where to search floats on top of it, and the rides sit in a bottom sheet
 * that peeks up from below and drags open for the full list. The map draws
 * the real road route (OSRM) with its distance and driving time, and tapping
 * a ride shows that ride's own route.
 *
 * Reference: https://github.com/osmdroid/osmdroid/wiki
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransportScreen(
    onOfferRide: () -> Unit,
    viewModel: TransportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val mapView = remember { mutableStateOf<MapView?>(null) }
    var pendingDeleteRideId by remember { mutableStateOf<String?>(null) }
    val myLocationLabel = stringResource(R.string.transport_my_location)

    // The manifest declares the location permissions; this is what actually
    // asks for them, so `currentLocation` can move from the Newlands/Varsity
    // College fallback to the device's real fix once granted.
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshCurrentLocation() }

    LaunchedEffect(Unit) {
        viewModel.onScreenShown()
        locationPermissionLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            mapView.value?.onDetach()
        }
    }

    val scaffoldState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(
            initialValue = SheetValue.PartiallyExpanded,
            skipHiddenState = true,
        ),
    )

    // Every booking attempt reports back via a snackbar.
    val confirmedText = stringResource(R.string.transport_booking_confirmed)
    val failedTemplate = stringResource(R.string.transport_booking_failed, "")
    val feedback = uiState.bookingFeedback
    val feedbackReason = feedback?.message?.let { localizedError(it) }
    LaunchedEffect(feedback?.id) {
        if (feedback != null) {
            scaffoldState.snackbarHostState.showSnackbar(
                if (feedback.succeeded) confirmedText
                else failedTemplate.trim() + " " + (feedbackReason ?: "")
            )
            viewModel.consumeBookingFeedback()
        }
    }

    // Keep the map framing what matters: a tapped ride's route, else the
    // searched trip (its road route, or both places), else where you are.
    LaunchedEffect(uiState.fromLatLng, uiState.toLatLng, uiState.currentLocation, uiState.route, uiState.selectedRideRoute) {
        val map = mapView.value ?: return@LaunchedEffect
        val focus = uiState.selectedRideRoute?.points ?: uiState.route?.points
            ?: listOfNotNull(uiState.fromLatLng, uiState.toLatLng).takeIf { it.size == 2 }
        val single = uiState.fromLatLng ?: uiState.toLatLng
        when {
            focus != null -> {
                val box = BoundingBox.fromGeoPoints(focus.map { GeoPoint(it.latitude, it.longitude) }).increaseByScale(1.3f)
                map.post { map.zoomToBoundingBox(box, true, 96) }
            }
            single != null -> map.controller.animateTo(GeoPoint(single.latitude, single.longitude), 13.5, 800L)
            else -> map.controller.animateTo(
                GeoPoint(uiState.currentLocation.latitude, uiState.currentLocation.longitude), 13.0, 800L,
            )
        }
    }

    // Worked out once per change of what it depends on, not on every recomposition.
    val rides = remember(
        uiState.rides, uiState.from, uiState.to, uiState.fromLatLng, uiState.toLatLng,
        uiState.currentLocation, uiState.searchRadiusKm,
    ) { uiState.visibleRides }
    val isFiltering = uiState.from.isNotBlank() || uiState.to.isNotBlank()
    val isCarpoolTab = uiState.tab == TransportTab.CARPOOL

    // Deleting a ride offer removes it for everyone, including anyone who's
    // already booked a seat - it always asks first.
    pendingDeleteRideId?.let { rideId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRideId = null },
            title = { Text(stringResource(R.string.transport_delete_confirm_title)) },
            text = { Text(stringResource(R.string.transport_delete_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteRideId = null
                        viewModel.deleteRide(rideId)
                    },
                ) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRideId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    // The rides panel and the map as pieces: a bottom sheet over the map on a
    // phone held upright, side by side on wide screens and in landscape -
    // where a sheet would cover most of a short map.
    val ridesPanel: @Composable (Modifier) -> Unit = { panelModifier ->
        Column(modifier = panelModifier) {
            // Route vs Carpool, and Offer ride, at the top of the sheet.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CollectiveFilterChip(
                    label = stringResource(R.string.transport_tab_route),
                    selected = !isCarpoolTab,
                    onClick = { viewModel.onTabSelected(TransportTab.ROUTE) },
                )
                CollectiveFilterChip(
                    label = stringResource(R.string.transport_tab_carpool),
                    selected = isCarpoolTab,
                    onClick = { viewModel.onTabSelected(TransportTab.CARPOOL) },
                )
                Spacer(modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onOfferRide, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_offer_ride), maxLines = 1)
                }
            }
            Text(
                text = (if (isCarpoolTab) {
                    stringResource(R.string.transport_carpool_count, rides.size)
                } else {
                    stringResource(R.string.transport_trip_count, rides.size)
                }) + if (uiState.fromLatLng != null || uiState.toLatLng != null) {
                    " · " + stringResource(R.string.transport_within_km, uiState.searchRadiusKm)
                } else {
                    ""
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
            )
            Text(
                text = stringResource(if (isCarpoolTab) R.string.transport_carpool_hint else R.string.transport_route_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            when {
                uiState.isLoading && uiState.rides.isEmpty() -> SkeletonList(rows = 3, rowHeight = 110.dp)
                uiState.errorMessage != null && uiState.rides.isEmpty() ->
                    ErrorState(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::loadRides)
                // Say what to try next, and offer the one thing that always helps: offering the ride.
                rides.isEmpty() -> EmptyState(
                    icon = Icons.Filled.DirectionsCar,
                    title = stringResource(if (isFiltering) R.string.transport_empty_filtered_title else R.string.transport_empty_title),
                    message = stringResource(if (isFiltering) R.string.transport_empty_filtered_body else R.string.transport_empty_body),
                    actionLabel = stringResource(R.string.action_offer_ride),
                    onAction = onOfferRide,
                )
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(rides, key = { it.rideId }) { ride ->
                        val isOwnRide = ride.driverId == viewModel.currentUserId
                        val selected = uiState.selectedRideId == ride.rideId
                        Column(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { viewModel.selectRide(ride) },
                        ) {
                            RideCard(
                                ride = ride,
                                actionLabel = stringResource(if (ride.isCarpool) R.string.action_join else R.string.action_book),
                                onAction = { viewModel.bookRide(ride) },
                                isBusy = if (isOwnRide) uiState.deletingRideId == ride.rideId else uiState.bookingRideId == ride.rideId,
                                enabled = uiState.bookingRideId == null,
                                isOwnRide = isOwnRide,
                                onDelete = { pendingDeleteRideId = ride.rideId },
                            )
                            if (selected) {
                                RouteSummary(
                                    route = uiState.selectedRideRoute,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    val mapArea: @Composable (Modifier) -> Unit = { areaModifier ->
        Box(modifier = areaModifier) {
            TransportMap(
                modifier = Modifier.fillMaxSize(),
                fromLatLng = uiState.fromLatLng,
                toLatLng = uiState.toLatLng,
                fromAddress = uiState.from,
                toAddress = uiState.to,
                currentLocation = uiState.currentLocation,
                radiusKm = uiState.searchRadiusKm,
                rides = rides,
                route = uiState.route,
                selectedRide = rides.firstOrNull { it.rideId == uiState.selectedRideId },
                selectedRideRoute = uiState.selectedRideRoute,
                onMapInitialized = { view -> mapView.value = view },
            )

            // Where from / where to, floating over the map like Uber's search card.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlaceSearchField(
                            value = uiState.from,
                            label = stringResource(R.string.transport_from),
                            icon = Icons.Outlined.TripOrigin,
                            suggestions = uiState.fromSuggestions,
                            onValueChange = viewModel::onFromChange,
                            onSuggestionSelected = viewModel::onFromSuggestionSelected,
                            onDismissSuggestions = viewModel::dismissFromSuggestions,
                            onClear = viewModel::clearFrom,
                            extraAction = {
                                IconButton(onClick = { viewModel.useCurrentLocationAsFrom(myLocationLabel) }) {
                                    Icon(Icons.Filled.MyLocation, contentDescription = myLocationLabel)
                                }
                            },
                        )
                        PlaceSearchField(
                            value = uiState.to,
                            label = stringResource(R.string.transport_to),
                            icon = Icons.Outlined.Flag,
                            suggestions = uiState.toSuggestions,
                            onValueChange = viewModel::onToChange,
                            onSuggestionSelected = viewModel::onToSuggestionSelected,
                            onDismissSuggestions = viewModel::dismissToSuggestions,
                            onClear = viewModel::clearTo,
                        )
                    }
                }
                // "12.4 km · 18 min" once both ends are picked.
                if (uiState.fromLatLng != null && uiState.toLatLng != null) {
                    RouteSummary(route = uiState.route)
                }
            }
        }
    }

    val configuration = LocalConfiguration.current
    val sideBySide = configuration.screenWidthDp >= WIDE_WINDOW_DP ||
        configuration.screenWidthDp > configuration.screenHeightDp
    if (sideBySide) {
        Scaffold(snackbarHost = { SnackbarHost(scaffoldState.snackbarHostState) }) { padding ->
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .width(360.dp)
                        .fillMaxHeight(),
                ) {
                    ridesPanel(Modifier.fillMaxSize().padding(top = 12.dp))
                }
                mapArea(Modifier.weight(1f).fillMaxHeight())
            }
        }
    } else {
        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = 280.dp,
            sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            sheetContainerColor = MaterialTheme.colorScheme.surface,
            sheetShadowElevation = 12.dp,
            sheetContent = { ridesPanel(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) },
        ) { padding ->
            mapArea(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()))
        }
    }
}

/** Distance and driving
 time of a route, or a small spinner while it's being worked out. */
@Composable
private fun RouteSummary(route: RoadRoute?, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.DirectionsCar,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (route == null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(
                    text = route.summary + if (route.isEstimate) " " + stringResource(R.string.transport_route_estimate) else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One address box with its suggestion dropdown. Picking a suggestion is what gives it map coordinates. */
@Composable
private fun PlaceSearchField(
    value: String,
    label: String,
    icon: ImageVector,
    suggestions: List<LocationSuggestion>,
    onValueChange: (String) -> Unit,
    onSuggestionSelected: (LocationSuggestion) -> Unit,
    onDismissSuggestions: () -> Unit,
    onClear: () -> Unit,
    extraAction: @Composable () -> Unit = {},
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(label, maxLines = 1) },
            leadingIcon = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                Row {
                    if (value.isNotEmpty()) {
                        IconButton(onClick = onClear) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_cancel))
                        }
                    }
                    extraAction()
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(
            expanded = suggestions.isNotEmpty(),
            onDismissRequest = onDismissSuggestions,
            properties = PopupProperties(focusable = false),
            modifier = Modifier.fillMaxWidth(0.92f),
        ) {
            suggestions.forEach { suggestion ->
                LocationSuggestionItem(suggestion = suggestion, onClick = { onSuggestionSelected(suggestion) })
            }
        }
    }
}

@Composable
private fun TransportMap(
    modifier: Modifier = Modifier,
    fromLatLng: LatLng?,
    toLatLng: LatLng?,
    fromAddress: String,
    toAddress: String,
    currentLocation: LatLng,
    radiusKm: Int,
    rides: List<Ride>,
    route: RoadRoute?,
    selectedRide: Ride?,
    selectedRideRoute: RoadRoute?,
    onMapInitialized: (MapView) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val secondary = MaterialTheme.colorScheme.secondary.toArgb()
    val radiusFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f).toArgb()
    // What the overlays were last drawn from. Typing in From or To recomposes this
    // screen on every keystroke; the markers and circles are only rebuilt when
    // something they show has actually changed.
    val drawnFrom = remember { arrayOfNulls<Any>(1) }
    val overlayKey = listOf(
        fromLatLng, toLatLng, radiusKm, currentLocation, route, selectedRide?.rideId, selectedRideRoute,
        rides.map { it.rideId }, fromAddress, toAddress, primary, secondary,
    )
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                MapView(context).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    controller.setZoom(13.0)
                    controller.setCenter(GeoPoint(currentLocation.latitude, currentLocation.longitude))
                    onMapInitialized(this)
                }
            },
            update = { view ->
                if (drawnFrom[0] == overlayKey) return@AndroidView
                drawnFrom[0] = overlayKey
                view.overlays.clear()

                // The search radius around each picked place: rides are matched inside these circles.
                listOfNotNull(fromLatLng, toLatLng).forEach { centre ->
                    val circle = Polygon(view)
                    circle.points = Polygon.pointsAsCircle(GeoPoint(centre.latitude, centre.longitude), radiusKm * 1000.0)
                    circle.fillPaint.color = radiusFill
                    circle.outlinePaint.color = primary
                    circle.outlinePaint.strokeWidth = 2f
                    view.overlays.add(circle)
                }

                // The searched trip along the real roads (or a straight line until OSRM answers).
                if (fromLatLng != null && toLatLng != null) {
                    val line = Polyline(view)
                    val points = route?.points ?: listOf(fromLatLng, toLatLng)
                    line.setPoints(points.map { GeoPoint(it.latitude, it.longitude) })
                    line.outlinePaint.color = primary
                    line.outlinePaint.strokeWidth = 10f
                    view.overlays.add(line)
                }

                // A tapped ride's own route, in the accent colour.
                if (selectedRide != null && selectedRideRoute != null) {
                    val line = Polyline(view)
                    line.setPoints(selectedRideRoute.points.map { GeoPoint(it.latitude, it.longitude) })
                    line.outlinePaint.color = secondary
                    line.outlinePaint.strokeWidth = 10f
                    view.overlays.add(line)
                    selectedRide.destinationLat?.let { lat ->
                        selectedRide.destinationLng?.let { lng ->
                            val marker = Marker(view)
                            marker.position = GeoPoint(lat, lng)
                            marker.title = selectedRide.destination
                            view.overlays.add(marker)
                        }
                    }
                }

                // Current-location marker, shown while neither From nor To is set.
                if (fromLatLng == null && toLatLng == null) {
                    val currentMarker = Marker(view)
                    currentMarker.position = GeoPoint(currentLocation.latitude, currentLocation.longitude)
                    currentMarker.title = "You"
                    view.overlays.add(currentMarker)
                }

                fromLatLng?.let {
                    val marker = Marker(view)
                    marker.position = GeoPoint(it.latitude, it.longitude)
                    marker.title = "From"
                    marker.snippet = fromAddress
                    view.overlays.add(marker)
                }

                toLatLng?.let {
                    val marker = Marker(view)
                    marker.position = GeoPoint(it.latitude, it.longitude)
                    marker.title = "To"
                    marker.snippet = toAddress
                    view.overlays.add(marker)
                }

                // Pickup points of the rides in the sheet.
                rides.forEach { ride ->
                    if (ride.pickupLat != null && ride.pickupLng != null) {
                        val marker = Marker(view)
                        marker.position = GeoPoint(ride.pickupLat, ride.pickupLng)
                        marker.title = "Ride from ${ride.driverName ?: "Student"}"
                        marker.snippet = "${ride.pickupLocation} → ${ride.destination}"
                        marker.alpha = if (selectedRide == null || selectedRide.rideId == ride.rideId) 0.9f else 0.4f
                        view.overlays.add(marker)
                    }
                }

                view.invalidate()
            },
        )
    }
}
