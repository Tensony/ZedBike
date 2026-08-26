package com.example.zedbike.core.domain.model

import com.google.android.gms.maps.model.LatLng

data class Ride(
    val id: String,
    val passengerId: String,
    val riderId: String? = null,
    val pickupLocation: LatLng,
    val destinationLocation: LatLng,
    val state: RideState = RideState.Idle,
    val fare: Double? = null
)

sealed class RideState {
    object Idle : RideState()
    object Searching : RideState()
    data class Accepted(val riderInfo: RiderInfo) : RideState()
    object Arrived : RideState()
    object InTransit : RideState()
    object Completed : RideState()
    data class Cancelled(val reason: String) : RideState()
}

data class RiderInfo(
    val id: String,
    val name: String,
    val bikePlate: String,
    val rating: Float,
    val currentPosition: LatLng? = null
)

data class User(
    val id: String,
    val name: String,
    val email: String,
    val phoneNumber: String
)
