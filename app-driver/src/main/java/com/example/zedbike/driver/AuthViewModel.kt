package com.example.zedbike.driver

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class AuthState {
    object LoggedOut : AuthState()
    object Loading : AuthState()
    data class VerifyingOTP(val phoneNumber: String) : AuthState()
    object Applying : AuthState() // Registration step
    object UnderReview : AuthState() // Waiting for admin
    data class Authenticated(val driverName: String) : AuthState()
}

data class DriverApplication(
    val fullName: String,
    val nrcNumber: String,
    val bikeDetails: String,
    val licenseUri: Uri?,
    val insuranceUri: Uri?
)

class AuthViewModel : ViewModel() {
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    fun login(phoneNumber: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            delay(1000)
            // Mock: if number ends in 000, they are a new driver
            if (phoneNumber.endsWith("000")) {
                _authState.value = AuthState.VerifyingOTP(phoneNumber)
            } else {
                _authState.value = AuthState.Authenticated("George K. (Driver)")
            }
        }
    }

    fun verifyOtp(otp: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            delay(1000)
            // Mock: after OTP, go to registration if not approved yet
            _authState.value = AuthState.Applying
        }
    }

    fun submitApplication(application: DriverApplication) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            delay(2000) // Simulate upload
            _authState.value = AuthState.UnderReview
        }
    }

    fun checkStatus() {
        // Mock checking if admin approved
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            delay(1500)
            _authState.value = AuthState.Authenticated("New ZedBike Driver")
        }
    }

    fun logout() {
        _authState.value = AuthState.LoggedOut
    }
}
