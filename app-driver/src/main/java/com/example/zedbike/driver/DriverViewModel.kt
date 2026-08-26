package com.example.zedbike.driver

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.zedbike.core.data.remote.DirectionsApiService
import com.example.zedbike.core.util.PolylineDecoder
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

sealed class DriverUiState {
    object Offline : DriverUiState()
    object Online : DriverUiState()
    data class IncomingRequest(val request: RideRequest) : DriverUiState()
    data class OnTrip(val request: RideRequest, val route: List<LatLng> = emptyList()) : DriverUiState()
}

data class RideRequest(
    val id: String,
    val passengerName: String,
    val pickupAddress: String,
    val destinationAddress: String,
    val fare: Double,
    val distance: String,
    val pickupLatLng: LatLng,
    val destinationLatLng: LatLng
)

data class DriverEarnings(
    val dailyTotal: Double = 0.0,
    val weeklyTotal: Double = 0.0,
    val tripCount: Int = 0
)

class DriverViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<DriverUiState>(DriverUiState.Offline)
    val uiState: StateFlow<DriverUiState> = _uiState.asStateFlow()

    private val _currentLocation = MutableStateFlow<LatLng?>(null)
    val currentLocation: StateFlow<LatLng?> = _currentLocation.asStateFlow()

    private val _earnings = MutableStateFlow(DriverEarnings())
    val earnings: StateFlow<DriverEarnings> = _earnings.asStateFlow()
    
    private val MAPS_API_KEY = "AIzaSyAMN8bfZpYpdfHnAeu0Y3EsiqTEeTR-hNc"
    
    private val directionsService = Retrofit.Builder()
        .baseUrl("https://maps.googleapis.com/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(DirectionsApiService::class.java)

    fun updateLocation(location: LatLng) {
        _currentLocation.value = location
    }

    fun toggleOnline() {
        if (_uiState.value is DriverUiState.Offline) {
            goOnline()
        } else {
            goOffline()
        }
    }

    private fun goOnline() {
        _uiState.value = DriverUiState.Online
        viewModelScope.launch {
            delay(5000)
            if (_uiState.value is DriverUiState.Online) {
                _uiState.value = DriverUiState.IncomingRequest(
                    RideRequest(
                        id = "req_${System.currentTimeMillis()}",
                        passengerName = "Tenson M.",
                        pickupAddress = "Kansenshi, Ndola",
                        destinationAddress = "Jacaranda Mall",
                        fare = 35.50,
                        distance = "4.2 km",
                        pickupLatLng = LatLng(-12.98, 28.62),
                        destinationLatLng = LatLng(-12.96, 28.64)
                    )
                )
            }
        }
    }

    private fun goOffline() {
        _uiState.value = DriverUiState.Offline
    }

    fun acceptRequest(request: RideRequest) {
        viewModelScope.launch {
            try {
                // Fetch route from current location to pickup
                val current = _currentLocation.value ?: request.pickupLatLng
                val response = withContext(Dispatchers.IO) {
                    directionsService.getDirections(
                        "${current.latitude},${current.longitude}",
                        "${request.pickupLatLng.latitude},${request.pickupLatLng.longitude}",
                        MAPS_API_KEY
                    )
                }
                
                val points = if (response.status == "OK" && response.routes.isNotEmpty()) {
                    PolylineDecoder.decodePolyline(response.routes[0].overviewPolyline.points)
                } else {
                    listOf(current, request.pickupLatLng)
                }
                
                _uiState.value = DriverUiState.OnTrip(request, points)
            } catch (e: Exception) {
                _uiState.value = DriverUiState.OnTrip(request, listOf(request.pickupLatLng, request.destinationLatLng))
            }
        }
    }

    fun rejectRequest() {
        _uiState.value = DriverUiState.Online
        // Try finding another request soon
        goOnline()
    }

    fun completeTrip() {
        val state = _uiState.value
        if (state is DriverUiState.OnTrip) {
            val currentEarnings = _earnings.value
            _earnings.value = currentEarnings.copy(
                dailyTotal = currentEarnings.dailyTotal + state.request.fare,
                tripCount = currentEarnings.tripCount + 1
            )
        }
        _uiState.value = DriverUiState.Online
        goOnline()
    }
}
