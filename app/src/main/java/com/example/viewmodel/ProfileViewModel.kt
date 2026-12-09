package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirebaseProfileRepository
import com.example.model.CatProfile
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class ProfileViewModel(
    private val repository: FirebaseProfileRepository,
    val currentUserId: String,
    initialDisplayName: String?,
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user profile", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val catsState: StateFlow<UiState<List<CatProfile>>> = repository.observeCatProfiles(currentUserId)
        .map<List<CatProfile>, UiState<List<CatProfile>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cats", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load cats"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun saveCat(cat: CatProfile, activate: Boolean = true) {
        viewModelScope.launch {
            val res = repository.saveCatProfile(currentUserId, cat)
            res.onSuccess { savedId ->
                if (activate) {
                    repository.setActiveCat(currentUserId, savedId)
                }
                _statusBanner.value = "${cat.name} saved to your Cat Studio!"
            }.onFailure { err ->
                _statusBanner.value = "Could not save cat: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun activateCat(catId: String) {
        viewModelScope.launch {
            repository.setActiveCat(currentUserId, catId)
                .onFailure { err ->
                    _statusBanner.value = "Could not equip cat: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun deleteCat(catId: String) {
        viewModelScope.launch {
            repository.deleteCatProfile(currentUserId, catId)
                .onSuccess { _statusBanner.value = "Cat removed from roster." }
                .onFailure { err -> _statusBanner.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun recordMatchOutcome(won: Boolean, coinsEarned: Int, trapKillsEarned: Int) {
        viewModelScope.launch {
            repository.recordMatchOutcome(currentUserId, won, coinsEarned, trapKillsEarned)
        }
    }

    private companion object {
        const val TAG = "ProfileVM"
    }
}
