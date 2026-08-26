package com.example.zedbike.passenger

import android.location.Geocoder
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.zedbike.core.data.remote.DirectionsApiService
import com.example.zedbike.core.util.PolylineDecoder
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

sealed class BookingUiState {
    object Idle : BookingUiState()
    data class DestinationSelected(
        val pickupAddress: String,
        val destinationAddress: String,
        val destination: LatLng,
        val estimatedFare: Double,
        val distanceText: String,
        val durationText: String,
        val arrivalTime: String,
        val route: List<LatLng>,
        val selectedCategory: BikeCategory = BikeCategory.Economy,
        val selectedPayment: PaymentMethod = PaymentMethod.Cash
    ) : BookingUiState()
    object FindingDriver : BookingUiState()
    data class RideAccepted(
        val driver: Driver,
        val estimatedFare: Double,
        val route: List<LatLng>,
        val etaMinutes: Int,
        val chatMessages: List<ChatMessage> = emptyList()
    ) : BookingUiState()
    data class RideCompleted(val ride: RideHistoryItem) : BookingUiState()
}

enum class BikeCategory(val label: String, val priceMultiplier: Double, val etaMinutes: Int) {
    Economy("Economy", 1.0, 2),
    Premium("Premium", 1.8, 5),
    Delivery("Delivery", 0.8, 3)
}

enum class PaymentMethod(val label: String) {
    Cash("Cash"),
    AirtelMoney("Airtel Money"),
    MTNMoney("MTN Money"),
    Card("Card (.... 4242)")
}

data class ChatMessage(val sender: String, val text: String, val timestamp: Long = System.currentTimeMillis())

data class Driver(
    val id: String,
    val name: String,
    val position: LatLng,
    val bikePlate: String,
    val rating: Float = 4.8f
)

data class LocationSuggestion(
    val name: String,
    val latLng: LatLng
)

data class SavedPlace(val id: String, val label: String, val address: String, val latLng: LatLng)

data class RideHistoryItem(
    val id: String,
    val date: String,
    val destination: String,
    val fare: Double,
    val category: String
)

class BookingViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<BookingUiState>(BookingUiState.Idle)
    val uiState: StateFlow<BookingUiState> = _uiState.asStateFlow()

    private val _availableDrivers = MutableStateFlow<List<Driver>>(emptyList())
    val availableDrivers: StateFlow<List<Driver>> = _availableDrivers.asStateFlow()

    private val _suggestions = MutableStateFlow<List<LocationSuggestion>>(emptyList())
    val suggestions: StateFlow<List<LocationSuggestion>> = _suggestions.asStateFlow()

    private val _savedPlaces = MutableStateFlow(listOf(
        SavedPlace("1", "Home", "Kansenshi, Ndola", LatLng(-12.98, 28.62)),
        SavedPlace("2", "Work", "Town Center, Ndola", LatLng(-12.96, 28.64))
    ))
    val savedPlaces: StateFlow<List<SavedPlace>> = _savedPlaces.asStateFlow()

    private val _rideHistory = MutableStateFlow<List<RideHistoryItem>>(emptyList())
    val rideHistory: StateFlow<List<RideHistoryItem>> = _rideHistory.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var pickupLocation: LatLng? = null
    private var pickupAddressText: String = "Current Location"
    private var searchJob: Job? = null
    
    private val MAPS_API_KEY = "AIzaSyAMN8bfZpYpdfHnAeu0Y3EsiqTEeTR-hNc"

    private val directionsService = Retrofit.Builder()
        .baseUrl("https://maps.googleapis.com/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(DirectionsApiService::class.java)

    init {
        simulateDrivers()
    }

    fun updatePickupLocation(location: LatLng, geocoder: Geocoder) {
        if (pickupLocation == null) {
            pickupLocation = location
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                    if (!addresses.isNullOrEmpty()) {
                        pickupAddressText = addresses[0].getAddressLine(0).split(",")[0]
                    }
                } catch (e: Exception) {}
            }
        }
        
        if (_availableDrivers.value.isEmpty()) {
            _availableDrivers.value = (1..4).map { i ->
                Driver(
                    id = "driver_$i",
                    name = "Driver $i",
                    bikePlate = "ZB-${1000 + i}",
                    position = LatLng(
                        location.latitude + (Random.nextDouble() - 0.5) * 0.005,
                        location.longitude + (Random.nextDouble() - 0.5) * 0.005
                    )
                )
            }
        }
    }

    private fun simulateDrivers() {
        viewModelScope.launch {
            while (true) {
                delay(3000)
                _availableDrivers.value = _availableDrivers.value.map { driver ->
                    driver.copy(
                        position = LatLng(
                            driver.position.latitude + (Random.nextDouble() - 0.5) * 0.0003,
                            driver.position.longitude + (Random.nextDouble() - 0.5) * 0.0003
                        )
                    )
                }
                
                val currentState = _uiState.value
                if (currentState is BookingUiState.RideAccepted && pickupLocation != null) {
                    val assignedDriver = currentState.driver
                    val updatedDriver = moveDriverTowards(assignedDriver, pickupLocation!!)
                    val distance = calculateDistance(updatedDriver.position, pickupLocation!!)
                    val newEta = (distance * 15).toInt().coerceAtLeast(1)
                    _uiState.value = currentState.copy(driver = updatedDriver, etaMinutes = newEta)
                    if (distance < 0.05) completeRide(currentState)
                }
            }
        }
    }

    private fun moveDriverTowards(driver: Driver, target: LatLng): Driver {
        val speed = 0.0008
        val dLat = target.latitude - driver.position.latitude
        val dLng = target.longitude - driver.position.longitude
        val distance = sqrt(dLat * dLat + dLng * dLng)
        if (distance < speed) return driver.copy(position = target)
        return driver.copy(
            position = LatLng(
                driver.position.latitude + (dLat / distance) * speed,
                driver.position.longitude + (dLng / distance) * speed
            )
        )
    }

    fun onSearchQueryChanged(query: String, geocoder: Geocoder) {
        searchJob?.cancel()
        if (query.length < 3) {
            _suggestions.value = emptyList()
            return
        }

        searchJob = viewModelScope.launch {
            _isSearching.value = true
            delay(500)
            try {
                val pickup = pickupLocation
                val biasedQuery = if (!query.lowercase().contains("zambia")) "$query, Zambia" else query
                val addresses = withContext(Dispatchers.IO) {
                    geocoder.getFromLocationName(biasedQuery, 5, 
                        (pickup?.latitude ?: -15.0) - 1.0, (pickup?.longitude ?: 28.0) - 1.0,
                        (pickup?.latitude ?: -15.0) + 1.0, (pickup?.longitude ?: 28.0) + 1.0)
                }
                _suggestions.value = addresses?.map { addr ->
                    LocationSuggestion(
                        name = addr.getAddressLine(0) ?: "Unknown Location",
                        latLng = LatLng(addr.latitude, addr.longitude)
                    )
                } ?: emptyList()
            } catch (e: Exception) {
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun searchLocation(query: String, geocoder: Geocoder) {
        viewModelScope.launch {
            _isSearching.value = true
            try {
                val biasedQuery = if (!query.lowercase().contains("zambia")) "$query, Zambia" else query
                val addresses = withContext(Dispatchers.IO) {
                    geocoder.getFromLocationName(biasedQuery, 1)
                }
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    selectSuggestion(LocationSuggestion(addr.getAddressLine(0), LatLng(addr.latitude, addr.longitude)))
                } else {
                    _searchError.value = "No results found"
                }
            } catch (e: Exception) {
                _searchError.value = "Search failed"
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun selectSuggestion(suggestion: LocationSuggestion) {
        _suggestions.value = emptyList()
        fetchRoute(suggestion.latLng, suggestion.name)
    }

    fun selectCategory(category: BikeCategory) {
        val currentState = _uiState.value
        if (currentState is BookingUiState.DestinationSelected) {
            val distanceKm = calculateDistance(pickupLocation!!, currentState.destination)
            val base = 15.0 + (distanceKm * 5.0)
            val newFare = base * category.priceMultiplier
            _uiState.value = currentState.copy(selectedCategory = category, estimatedFare = newFare)
        }
    }

    fun selectPayment(method: PaymentMethod) {
        val currentState = _uiState.value
        if (currentState is BookingUiState.DestinationSelected) {
            _uiState.value = currentState.copy(selectedPayment = method)
        }
    }

    private fun fetchRoute(destination: LatLng, destinationName: String) {
        val pickup = pickupLocation ?: return
        viewModelScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    directionsService.getDirections("${pickup.latitude},${pickup.longitude}", "${destination.latitude},${destination.longitude}", MAPS_API_KEY)
                }
                if (response.status == "OK" && response.routes.isNotEmpty()) {
                    val route = response.routes[0]
                    val points = PolylineDecoder.decodePolyline(route.overviewPolyline.points)
                    val distanceKm = route.legs[0].distance.value / 1000.0
                    val durationMinutes = route.legs[0].duration.value / 60
                    val fare = (15.0 + (distanceKm * 5.0)) * BikeCategory.Economy.priceMultiplier
                    
                    val calendar = java.util.Calendar.getInstance()
                    calendar.add(java.util.Calendar.MINUTE, durationMinutes)
                    val arrivalTime = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(calendar.time)

                    _uiState.value = BookingUiState.DestinationSelected(
                        pickupAddress = pickupAddressText,
                        destinationAddress = destinationName.split(",")[0],
                        destination = destination,
                        estimatedFare = fare,
                        distanceText = route.legs[0].distance.text,
                        durationText = route.legs[0].duration.text,
                        arrivalTime = arrivalTime,
                        route = points
                    )
                } else {
                    val distance = calculateDistance(pickup, destination)
                    val fare = (15.0 + (distance * 5.0)) * BikeCategory.Economy.priceMultiplier
                    _uiState.value = BookingUiState.DestinationSelected(
                        pickupAddress = pickupAddressText,
                        destinationAddress = destinationName.split(",")[0],
                        destination = destination,
                        estimatedFare = fare,
                        distanceText = "${"%.1f".format(distance)} km",
                        durationText = "${(distance * 2).toInt()} min",
                        arrivalTime = "Soon",
                        route = listOf(pickup, destination)
                    )
                }
            } catch (e: Exception) {
                _searchError.value = "Routing error: ${e.message}"
            }
        }
    }

    fun cancelSelection() {
        _uiState.value = BookingUiState.Idle
        _suggestions.value = emptyList()
    }

    fun requestRide() {
        val currentState = _uiState.value
        if (currentState !is BookingUiState.DestinationSelected) return
        val fare = currentState.estimatedFare
        val route = currentState.route
        _uiState.value = BookingUiState.FindingDriver
        viewModelScope.launch {
            delay(3000)
            if (_availableDrivers.value.isNotEmpty()) {
                val assignedDriver = _availableDrivers.value.first()
                _uiState.value = BookingUiState.RideAccepted(assignedDriver, fare, route, 3)
                delay(2000)
                sendMockMessage(assignedDriver.name, "I'm heading to your pickup point now!")
            }
        }
    }

    private fun sendMockMessage(sender: String, text: String) {
        val currentState = _uiState.value
        if (currentState is BookingUiState.RideAccepted) {
            val newList = currentState.chatMessages + ChatMessage(sender, text)
            _uiState.value = currentState.copy(chatMessages = newList)
        }
    }

    fun sendMessage(text: String) {
        sendMockMessage("Me", text)
        // Mock response
        viewModelScope.launch {
            delay(1500)
            sendMockMessage("Driver", "Copy that! See you soon.")
        }
    }

    private fun completeRide(state: BookingUiState.RideAccepted) {
        val newItem = RideHistoryItem(UUID.randomUUID().toString(), "Today", "Trip to Ndola", state.estimatedFare, "Economy")
        _rideHistory.value = listOf(newItem) + _rideHistory.value
        _uiState.value = BookingUiState.RideCompleted(newItem)
    }

    private fun calculateDistance(start: LatLng, end: LatLng): Double {
        val earthRadius = 6371.0
        val dLat = Math.toRadians(end.latitude - start.latitude)
        val dLng = Math.toRadians(end.longitude - start.longitude)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(start.latitude)) * cos(Math.toRadians(end.latitude)) * sin(dLng / 2) * sin(dLng / 2)
        return earthRadius * (2 * atan2(sqrt(a), sqrt(1 - a)))
    }

    fun clearSearchError() { _searchError.value = null }
    fun resetToIdle() { _uiState.value = BookingUiState.Idle }
}
