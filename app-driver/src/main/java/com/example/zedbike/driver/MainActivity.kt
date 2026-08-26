package com.example.zedbike.driver

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.zedbike.core.location.LocationProvider
import com.example.zedbike.core.ui.theme.ZedGreen
import com.example.zedbike.core.ui.theme.ZedCopper
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.*
import com.google.maps.android.compose.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val authViewModel: AuthViewModel = viewModel()
                val authState by authViewModel.authState.collectAsState()

                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Crossfade(targetState = authState, label = "auth_flow") { state ->
                        when (state) {
                            is AuthState.Authenticated -> {
                                DriverMainScreen(state.driverName)
                            }
                            is AuthState.Applying -> {
                                RegistrationScreen(authViewModel)
                            }
                            is AuthState.UnderReview -> {
                                ReviewPendingScreen(onCheckStatus = { authViewModel.checkStatus() })
                            }
                            else -> {
                                LoginScreen(authViewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DriverMainScreen(driverName: String, viewModel: DriverViewModel = viewModel()) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val earnings by viewModel.earnings.collectAsState()
    val currentLocation by viewModel.currentLocation.collectAsState()
    
    val lusaka = LatLng(-15.4167, 28.2833)
    val cameraPositionState = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(lusaka, 14f) }

    var locationPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { locationPermissionGranted = it }
    val locationProvider = remember { LocationProvider(context) }

    LaunchedEffect(locationPermissionGranted) {
        if (locationPermissionGranted) {
            locationProvider.getLocationUpdates(5000L).collect { location ->
                val newLatLng = LatLng(location.latitude, location.longitude)
                viewModel.updateLocation(newLatLng)
                if (uiState is DriverUiState.Offline || uiState is DriverUiState.Online) {
                    cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(newLatLng, 15f))
                }
            }
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    // Auto-frame map for trips
    LaunchedEffect(uiState) {
        val state = uiState
        if (state is DriverUiState.OnTrip && state.route.isNotEmpty()) {
            val boundsBuilder = LatLngBounds.builder()
            state.route.forEach { boundsBuilder.include(it) }
            cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 200))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(isMyLocationEnabled = locationPermissionGranted),
            uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = true)
        ) {
            if (uiState is DriverUiState.OnTrip) {
                val state = uiState as DriverUiState.OnTrip
                Polyline(points = state.route, color = ZedGreen, width = 12f, jointType = JointType.ROUND)
                Marker(state = MarkerState(position = state.request.pickupLatLng), title = "Pickup", icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
                Marker(state = MarkerState(position = state.request.destinationLatLng), title = "Destination")
            }
        }

        // Top Header with Earnings
        Column(modifier = Modifier.align(Alignment.TopCenter).padding(16.dp).fillMaxWidth()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(ZedGreen.copy(0.1f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, null, tint = ZedGreen)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(driverName, fontWeight = FontWeight.Bold)
                        Text(if (uiState is DriverUiState.Offline) "You are Offline" else "Online & Ready", fontSize = 12.sp, color = if (uiState is DriverUiState.Offline) Color.Gray else ZedGreen)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Today's Pay", fontSize = 10.sp, color = Color.Gray)
                        Text("K ${"%.2f".format(earnings.dailyTotal)}", fontWeight = FontWeight.Black, color = ZedGreen)
                    }
                }
            }
        }

        // Bottom Toggle / Request Overlay
        Box(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth()) {
            when (val state = uiState) {
                is DriverUiState.Offline, is DriverUiState.Online -> {
                    Button(
                        onClick = { viewModel.toggleOnline() },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (state is DriverUiState.Offline) ZedGreen else Color(0xFFF44336))
                    ) {
                        Text(if (state is DriverUiState.Offline) "GO ONLINE" else "GO OFFLINE", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
                is DriverUiState.IncomingRequest -> {
                    IncomingRequestCard(state.request, onAccept = { viewModel.acceptRequest(it) }, onReject = { viewModel.rejectRequest() })
                }
                is DriverUiState.OnTrip -> {
                    OnTripCard(state.request, onComplete = { viewModel.completeTrip() })
                }
            }
        }
    }
}

@Composable
fun IncomingRequestCard(request: RideRequest, onAccept: (RideRequest) -> Unit, onReject: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(16.dp)
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text("NEW RIDE REQUEST", fontWeight = FontWeight.Black, color = ZedGreen, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, tint = Color.Red)
                Spacer(modifier = Modifier.width(12.dp))
                Text(request.pickupAddress, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Navigation, null, tint = Color.Blue, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("to ${request.destinationAddress}", color = Color.Gray)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Distance: ${request.distance}", fontSize = 14.sp)
                Text("K ${request.fare}", fontWeight = FontWeight.Bold, color = ZedGreen, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.height(24.dp))
            Row {
                OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Ignore") }
                Spacer(modifier = Modifier.width(16.dp))
                Button(onClick = { onAccept(request) }, modifier = Modifier.weight(2f), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = ZedGreen)) { Text("ACCEPT", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun OnTripCard(request: RideRequest, onComplete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(16.dp)
    ) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ON TRIP WITH ${request.passengerName.uppercase()}", fontWeight = FontWeight.Bold, color = ZedGreen)
            Spacer(modifier = Modifier.height(16.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = ZedGreen)
            Spacer(modifier = Modifier.height(12.dp))
            Text("Heading to ${request.destinationAddress}", color = Color.Gray, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onComplete, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.Black)) {
                Text("COMPLETE TRIP", fontWeight = FontWeight.Bold)
            }
        }
    }
}
