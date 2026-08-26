package com.example.zedbike.passenger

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
    data class Authenticated(val userName: String) : AuthState()
}

class AuthViewModel : ViewModel() {
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    fun login(phoneNumber: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            delay(1500)
            _authState.value = AuthState.VerifyingOTP(phoneNumber)
        }
    }

    fun verifyOtp(otp: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            delay(1500)
            // Mock success
            _authState.value = AuthState.Authenticated("Tenson M.")
        }
    }

    fun logout() {
        _authState.value = AuthState.LoggedOut
    }
}
