package com.example.zedbike.passenger

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.zedbike.core.location.LocationProvider
import com.example.zedbike.passenger.ui.theme.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.*
import com.google.maps.android.compose.*
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun BookingScreen(
    bookingViewModel: BookingViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val geocoder = remember { Geocoder(context, Locale.getDefault()) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    
    val lusaka = LatLng(-15.4167, 28.2833)
    val cameraPositionState = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(lusaka, 12f) }

    val uiState by bookingViewModel.uiState.collectAsState()
    val drivers by bookingViewModel.availableDrivers.collectAsState()
    val suggestions by bookingViewModel.suggestions.collectAsState()
    val savedPlaces by bookingViewModel.savedPlaces.collectAsState()
    val rideHistory by bookingViewModel.rideHistory.collectAsState()
    val isSearching by bookingViewModel.isSearching.collectAsState()
    val authState by authViewModel.authState.collectAsState()

    var locationPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    
    var showChat by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showPaymentPicker by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { locationPermissionGranted = it }
    val locationProvider = remember { LocationProvider(context) }
    var userLocation by remember { mutableStateOf<LatLng?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(locationPermissionGranted) {
        if (locationPermissionGranted) {
            locationProvider.getLocationUpdates(5000L).collect { location ->
                val newLatLng = LatLng(location.latitude, location.longitude)
                userLocation = newLatLng
                bookingViewModel.updatePickupLocation(newLatLng, geocoder)
                if (uiState is BookingUiState.Idle) {
                    cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(newLatLng, 15f))
                }
            }
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    LaunchedEffect(uiState) {
        val state = uiState
        if (state is BookingUiState.RideAccepted && userLocation != null) {
            val bounds = LatLngBounds.builder().include(userLocation!!).include(state.driver.position).build()
            cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(bounds, 300))
        } else if (state is BookingUiState.DestinationSelected) {
            val boundsBuilder = LatLngBounds.builder()
            state.route.forEach { boundsBuilder.include(it) }
            cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 300))
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(modifier = Modifier.height(20.dp))
                Column(modifier = Modifier.padding(16.dp)) {
                    Box(modifier = Modifier.size(64.dp).clip(CircleShape).background(ZedGreen.copy(0.1f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, null, tint = ZedGreen, modifier = Modifier.size(40.dp))
                    }
                    val name = if (authState is AuthState.Authenticated) (authState as AuthState.Authenticated).userName else "Guest User"
                    Text(name, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 12.dp))
                    Text("tenson@example.com", color = Color.Gray, fontSize = 14.sp)
                }
                HorizontalDivider()
                NavigationDrawerItem(label = { Text("Ride History") }, selected = false, onClick = { showHistory = true; scope.launch { drawerState.close() } }, icon = { Icon(Icons.Default.History, null) })
                NavigationDrawerItem(label = { Text("Settings") }, selected = false, onClick = { scope.launch { drawerState.close() } }, icon = { Icon(Icons.Default.Settings, null) })
                Spacer(modifier = Modifier.weight(1f))
                NavigationDrawerItem(
                    label = { Text("Logout", color = Color.Red) }, 
                    selected = false, 
                    onClick = { 
                        authViewModel.logout()
                        scope.launch { drawerState.close() }
                    }, 
                    icon = { Icon(Icons.Default.Logout, null, tint = Color.Red) }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = locationPermissionGranted),
                uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false)
            ) {
                val currentState = uiState
                if (currentState is BookingUiState.DestinationSelected || currentState is BookingUiState.RideAccepted) {
                    val route = if (currentState is BookingUiState.DestinationSelected) currentState.route else (currentState as BookingUiState.RideAccepted).route
                    Polyline(points = route, color = ZedGreen, width = 14f, jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap())
                }
                if (currentState is BookingUiState.RideAccepted) {
                    Marker(state = MarkerState(position = currentState.driver.position), icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE))
                } else {
                    drivers.forEach { driver -> Marker(state = MarkerState(position = driver.position), icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)) }
                }
            }

            // TOP NAVIGATION & SEARCH
            Column(modifier = Modifier.align(Alignment.TopCenter).padding(16.dp).fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    FloatingActionButton(onClick = { if (uiState is BookingUiState.Idle) scope.launch { drawerState.open() } else bookingViewModel.cancelSelection() }, shape = CircleShape, containerColor = Color.White, modifier = Modifier.size(44.dp)) {
                        Icon(if (uiState is BookingUiState.Idle) Icons.Default.Menu else Icons.AutoMirrored.Filled.ArrowBack, null, tint = ZedGreen)
                    }
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(4.dp)) {
                        Text("ZedBike", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontWeight = FontWeight.Bold, color = ZedGreen)
                    }
                    Spacer(modifier = Modifier.width(44.dp))
                }
                
                Spacer(modifier = Modifier.height(12.dp))

                if (uiState is BookingUiState.Idle || suggestions.isNotEmpty()) {
                    SearchContainer(searchQuery, { searchQuery = it; bookingViewModel.onSearchQueryChanged(it, geocoder) }, isSearching, suggestions, { searchQuery = it.name.split(",")[0]; bookingViewModel.selectSuggestion(it); focusManager.clearFocus() }, { bookingViewModel.searchLocation(searchQuery, geocoder); focusManager.clearFocus() })
                }
                
                // Saved Places Shortcut
                if (uiState is BookingUiState.Idle && searchQuery.isEmpty()) {
                    Row(modifier = Modifier.padding(top = 12.dp)) {
                        savedPlaces.forEach { place ->
                            SuggestionChip(place.label, if (place.label == "Home") Icons.Default.Home else Icons.Default.Work) {
                                searchQuery = place.address
                                bookingViewModel.selectSuggestion(LocationSuggestion(place.address, place.latLng))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }
            }

            // BOTTOM PANEL
            Box(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth()) {
                when (val state = uiState) {
                    is BookingUiState.DestinationSelected -> RideOptionsCard(state, { bookingViewModel.selectCategory(it) }, { showPaymentPicker = true }, { bookingViewModel.requestRide() })
                    is BookingUiState.FindingDriver -> StatusCard("Connecting with your rider...", true)
                    is BookingUiState.RideAccepted -> DriverDetailsCard(state, { showChat = true })
                    is BookingUiState.RideCompleted -> CompletionCard(state.ride.fare) { bookingViewModel.resetToIdle() }
                    else -> {}
                }
            }
        }
    }

    // OVERLAYS
    if (showChat && uiState is BookingUiState.RideAccepted) {
        ChatDialog(messages = (uiState as BookingUiState.RideAccepted).chatMessages, onDismiss = { showChat = false }, onSend = { bookingViewModel.sendMessage(it) })
    }
    
    if (showHistory) {
        HistoryOverlay(rideHistory, onDismiss = { showHistory = false })
    }

    if (showPaymentPicker && uiState is BookingUiState.DestinationSelected) {
        PaymentPicker(onDismiss = { showPaymentPicker = false }, onSelect = { bookingViewModel.selectPayment(it); showPaymentPicker = false })
    }
}

@Composable
fun SuggestionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(4.dp)) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, modifier = Modifier.size(16.dp), tint = ZedGreen)
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun SearchContainer(query: String, onQueryChange: (String) -> Unit, isSearching: Boolean, suggestions: List<LocationSuggestion>, onSuggestionSelect: (LocationSuggestion) -> Unit, onSearchSubmit: () -> Unit) {
    Column {
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.shadow(8.dp, RoundedCornerShape(16.dp))) {
            TextField(
                value = query, onValueChange = onQueryChange, placeholder = { Text("Where are we going?") },
                modifier = Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Default.Search, null, tint = ZedGreen) },
                trailingIcon = { if (isSearching) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = ZedGreen) },
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() })
            )
        }
        AnimatedVisibility(visible = suggestions.isNotEmpty()) {
            Card(modifier = Modifier.padding(top = 8.dp), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                    items(suggestions) { suggestion ->
                        Row(modifier = Modifier.fillMaxWidth().clickable { onSuggestionSelect(suggestion) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, null, tint = Color.LightGray, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(suggestion.name, fontSize = 14.sp, maxLines = 1)
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun RideOptionsCard(state: BookingUiState.DestinationSelected, onCategorySelect: (BikeCategory) -> Unit, onPaymentClick: () -> Unit, onConfirm: () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(12.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("Select your Ride", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(modifier = Modifier.height(16.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(BikeCategory.values()) { category ->
                    CategoryItem(category, state.selectedCategory == category) { onCategorySelect(category) }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth().clickable { onPaymentClick() }.background(SurfaceGray, RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Payments, null, tint = ZedCopper)
                Spacer(modifier = Modifier.width(12.dp))
                Text(state.selectedPayment.label, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Estimated Fare", color = Color.Gray, fontSize = 12.sp)
                    Text("K ${"%.2f".format(state.estimatedFare)}", fontWeight = FontWeight.Black, fontSize = 24.sp, color = ZedGreen)
                }
                Button(onClick = onConfirm, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = ZedGreen), modifier = Modifier.height(48.dp).width(140.dp)) {
                    Text("Confirm Ride", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CategoryItem(category: BikeCategory, isSelected: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.size(width = 100.dp, height = 90.dp).clip(RoundedCornerShape(16.dp)).background(if (isSelected) ZedGreen.copy(alpha = 0.1f) else Color(0xFFF8F8F8)).border(if (isSelected) 2.dp else 0.dp, if (isSelected) ZedGreen else Color.Transparent, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(12.dp)) {
        Column {
            Icon(if (category == BikeCategory.Delivery) Icons.Default.Inventory else Icons.Default.TwoWheeler, null, tint = if (isSelected) ZedGreen else Color.Gray, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.weight(1f))
            Text(category.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("${category.etaMinutes} min", fontSize = 11.sp, color = Color.Gray)
        }
    }
}

@Composable
fun DriverDetailsCard(state: BookingUiState.RideAccepted, onChatClick: () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(12.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(54.dp).clip(CircleShape).background(ZedGreen.copy(0.1f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Person, null, tint = ZedGreen, modifier = Modifier.size(32.dp)) }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(state.driver.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(state.driver.bikePlate, color = Color.Gray, fontSize = 14.sp)
                }
                IconButton(onClick = onChatClick) { Icon(Icons.Default.Chat, null, tint = ZedCopper) }
            }
            Spacer(modifier = Modifier.height(20.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = ZedGreen, trackColor = Color(0xFFEEEEEE))
            Text("Driver arriving in ${state.etaMinutes} mins", modifier = Modifier.padding(top = 8.dp), color = ZedGreen, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ChatDialog(messages: List<ChatMessage>, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        title = { Text("Chat with Driver") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(messages) { msg ->
                        Text("${msg.sender}: ${msg.text}", modifier = Modifier.padding(vertical = 4.dp).background(if (msg.sender == "Me") ZedGreen.copy(0.1f) else Color.LightGray.copy(0.3f), RoundedCornerShape(8.dp)).padding(8.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(value = text, onValueChange = { text = it }, modifier = Modifier.weight(1f), placeholder = { Text("Message...") })
                    IconButton(onClick = { if (text.isNotBlank()) { onSend(text); text = "" } }) { Icon(Icons.AutoMirrored.Filled.Send, null, tint = ZedGreen) }
                }
            }
        }
    )
}

@Composable
fun HistoryOverlay(history: List<RideHistoryItem>, onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        Column {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                Text("Ride History", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            LazyColumn {
                items(history) { item ->
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(item.destination, fontWeight = FontWeight.Bold)
                            Text("K ${item.fare}", color = ZedGreen, fontWeight = FontWeight.Bold)
                        }
                        Text(item.date, color = Color.Gray, fontSize = 12.sp)
                        HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun PaymentPicker(onDismiss: () -> Unit, onSelect: (PaymentMethod) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = {}, title = { Text("Payment Method") }, text = {
        Column {
            PaymentMethod.values().forEach { method ->
                Row(modifier = Modifier.fillMaxWidth().clickable { onSelect(method) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (method == PaymentMethod.Cash) Icons.Default.Money else Icons.Default.Smartphone, null, tint = ZedCopper)
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(method.label)
                }
            }
        }
    })
}

@Composable
fun StatusCard(text: String, showProgress: Boolean) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showProgress) CircularProgressIndicator(modifier = Modifier.size(24.dp), color = ZedGreen, strokeWidth = 3.dp)
            Spacer(modifier = Modifier.width(16.dp))
            Text(text, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CompletionCard(fare: Double, onDone: () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(12.dp)) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.CheckCircle, null, tint = ZedGreen, modifier = Modifier.size(60.dp))
            Text("Trip Completed", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 16.dp))
            Spacer(modifier = Modifier.height(20.dp))
            Text("K ${"%.2f".format(fare)}", fontSize = 32.sp, fontWeight = FontWeight.Black, color = ZedGreen)
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = ZedGreen)) { Text("Back to Home", fontWeight = FontWeight.Bold) }
        }
    }
}
